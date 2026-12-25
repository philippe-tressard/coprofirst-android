// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.api.modeles.MotifRetour
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rendre un lot, retirer un locataire, commenter un bail (coprofirst#4055, #716) : les routes, les corps, et la porte. */
class ServiceRetoursTest {
    private var residence = RetoursSimules.locataire()
    private val serveur = MockWebServer().apply {
        dispatcher = repartiteur { methode, chemin, corps -> residence.repondre(methode, chemin, corps) }
        start()
    }

    @After
    fun arreter() = serveur.close()

    private fun session(contrat: String = VersionContrat.LOTS_RENDUS.toString()) = SessionOuverte(
        Installation("https://residence.test", "Les Glycines", versionContrat = contrat), SessionsParHote(OkHttpClient()), Dispatchers.Unconfined,
    ) { _: AdresseInstallation -> serveur.url("/api").toString() }

    private suspend fun lire(session: SessionOuverte) =
        DonneesMonLot.lire(ServiceMonLotApi(session), DroitsOnglet()) { ServiceCompteApi(session).moiOuRien() }

    private fun ecrites() = residence.recues.filter { it.startsWith("POST") }

    @Test
    fun leServeurDitCeQuiSeRend() = runTest {
        val retours = requireNotNull(lire(session()).retours)
        assertEquals(listOf(false, true, true), listOf(15, 417, 450).map(retours::peutRendre))
        assertTrue(retours.refusDe(15).orEmpty().startsWith("C'est votre seul logement"))
        assertNull("un lot qui se rend n'a pas de refus", retours.refusDe(417))
        residence.retours.aRendre = FixturesRetours.SEUL_LOT
        val seul = requireNotNull(lire(session()).retours)
        assertNull("le seul lot loué : la question ne se pose pas", seul.refusDe(15))
        assertFalse(seul.peutRendre(15))
    }

    /** Le motif part par son code, un commentaire vide ne part pas ; le lot rendu n'est plus des siens. */
    @Test
    fun rendreEtRetirerPartentSurLeursRoutes() = runTest {
        val session = session()
        ServiceRetours(session).rendre(450, MotifRetour.RENDU, "")
        assertTrue(ecrites().single().startsWith("POST /api/bailleur/mes-lots-loues/450/rendre") && "\"motif\":\"rendu\"" in ecrites().single())
        assertFalse("un commentaire vide", "\"\"" in ecrites().single())
        assertTrue(lire(session).lots.none { it.id == 450 })
        residence = ResidenceSimulee(moi = FixturesMonLot.moiBailleur)
        val rattache = requireNotNull(lire(session).retours).rattaches.single()
        assertEquals(LocataireRattache(417, 83, "Alix FICTIF"), rattache)
        ServiceRetours(session).retirer(rattache, "Parti en juin")
        assertEquals(listOf("POST /api/bailleur/lots/417/locataires/83/retirer {\"commentaire\":\"Parti en juin\"}"), ecrites())
        assertTrue(requireNotNull(lire(session).retours).rattaches.isEmpty())
    }

    @Test
    fun unRefusTardifGardeSaPhrase() = runTest {
        residence.retours.refusDeRendre = "Ce lot vous a été réattribué"
        val refus = runCatching { ServiceRetours(session()).rendre(417, MotifRetour.JAMAIS_REMIS, "") }.exceptionOrNull()
        assertEquals("Ce lot vous a été réattribué", (refus as ErreurService.Refus).phraseServie)
    }

    /** « Pas pu lire » n'est jamais « rien à rendre ». */
    @Test
    fun uneLectureEnEchecSeDit() = runTest {
        residence.retours.aRendre = null
        assertNotNull(lire(session()).retours?.erreur)
    }

    /** Chaque lecteur a ses routes ; le locataire n'est nommé qu'aux deux autres ; le mot laissé se lit dans l'historique. */
    @Test
    fun chaqueLecteurCommenteEtLitSesLotsRendus() = runTest {
        residence.retours.rendus = FixturesRetours.RENDUS
        LecteurDeBaux.entries.forEach { lecteur ->
            val historique = HistoriqueDesBaux(session(), lecteur)
            val rendu = historique.lotsRendus().single()
            assertEquals("Place 50 (lot 490)" to "Alix FICTIF", rendu.lot to rendu.locataire)
            assertEquals("Je n'ai jamais eu la télécommande.", rendu.historique.single().commentaire)
            historique.commenter(3, "Vu avec ${lecteur.name}")
            assertEquals("Vu avec ${lecteur.name}", historique.duBail(3).first().commentaire)
        }
        assertEquals(
            listOf("lots-rendus", "lots-rendus-du-conseil", "mes-lots-rendus"),
            residence.recues.filter { it.contains("rendus") }.map { it.substringAfterLast('/') },
        )
        assertEquals(
            listOf("baux/3/commentaires", "arrivants/3/commentaires", "mes-locations/3/commentaires"),
            ecrites().map { it.substringAfter("/bailleur/").substringBefore(" ") },
        )
    }

    /** Une installation au plancher : aucune des routes neuves ne part. */
    @Test
    fun sousLaPorteRienNePart() = runTest {
        val ancienne = session(VERSION_CONTRAT_PLANCHER)
        assertNull(lire(ancienne).retours)
        val historique = HistoriqueDesBaux(ancienne, LecteurDeBaux.Locataire)
        assertFalse(historique.sertLesCommentaires)
        assertTrue(historique.lotsRendus().isEmpty())
        assertTrue(residence.recues.none { it.contains("rendre") || it.contains("rendus") || it.contains("sans-bail") })
    }
}
