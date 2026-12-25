// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.PersonneLiee
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.espacecs.enFiche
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Ma fiche » et son PDF (coprofirst#4026, #696), par le client GÉNÉRÉ contre la résidence simulée. */
class MaFicheTest {
    private val residence = ResidenceSimulee()
    private val serveur = MockWebServer().apply {
        dispatcher = repartiteur(repondre = residence::repondre)
        start()
    }

    private fun session(contrat: String?) = SessionOuverte(
        Installation("https://residence.test", "Les Glycines", versionContrat = contrat),
        SessionsParHote(OkHttpClient()),
        Dispatchers.Unconfined,
    ) { _: AdresseInstallation -> serveur.url("/api").toString() }

    private suspend fun onglets(session: SessionOuverte) =
        DonneesMonLot.lire(ServiceMonLotApi(session), DroitsOnglet()) { ServiceCompteApi(session).moiOuRien() }.onglets.map { it.id }

    @After
    fun arreter() = serveur.close()

    /** Une installation plus ancienne ne sert pas la route : pas d'onglet, et rien ne lui est demandé. */
    @Test
    fun lOngletNEstLaQueSiLInstallationLeSert() = runTest {
        listOf(null, "4.13.0").forEach { contrat ->
            val session = session(contrat)
            assertNull(ServiceMonLotApi(session).maFiche)
            assertTrue("$contrat", "fiche" !in onglets(session))
        }
        assertTrue("fiche" in onglets(session(VersionContrat.MA_FICHE.toString())))
        assertTrue("la fiche ne se demande qu'à l'ouverture de son onglet", residence.recues.none { "ma-fiche" in it })
    }

    /**
     * Un serveur qui servirait trop : d'un autre, il ne reste qu'un nom — ni courriel, ni téléphone, ni compte, ni lien vers sa
     * fiche ou celle d'un lot ; du badge, la note adressée à l'occupant, jamais le commentaire du conseil.
     */
    @Test
    fun dUnAutreIlNeResteQuUnNom() = runTest {
        val lue = checkNotNull(ServiceMonLotApi(session(VersionContrat.MA_FICHE.toString())).maFiche).lire()
        assertEquals("GET /api/ma-fiche", residence.recues.last())
        val fiche = lue.enFiche()
        val nommees = fiche.lots.flatMap { it.occupants + it.coproprietaires } + fiche.baux.flatMap { listOf(it.locataire, it.bailleur) } +
            fiche.delegations.flatMap { listOf(it.mandant, it.aidant) } + fiche.acces.flatMap { it.porteurs } + fiche.dossiers.mapNotNull { it.auteur }
        assertTrue("la fixture nomme des personnes", nommees.any { it.nom == "Céleste MODÈLE" } && nommees.any { it.nom == "Claude FICTIF" })
        nommees.forEach { assertEquals("un nom, et rien d'autre", PersonneLiee(it.nom), it) }
        assertEquals("deux homonymes restent deux", 2, fiche.lots.first().coproprietaires.count { it.nom == "Sacha EXEMPLE" })
        assertTrue((fiche.lots.map { it.id } + fiche.baux.map { it.lotId } + fiche.acces.map { it.lotId }).all { it == null })
        assertEquals(listOf("Appartement T3", "Bât. A, escalier 2", "3ème étage").joinToString(Separateur.point), fiche.lots.first().situation)
        assertEquals(listOf(FixturesMaFiche.NOTE, null), fiche.acces.map { it.acces.noteOccupant })
        assertTrue(fiche.acces.all { it.acces.commentaire == null })
        assertEquals("Sacha EXEMPLE", fiche.compte.nomAffiche)
        FixturesMaFiche.AU_CONSEIL.forEach { assertTrue("la fixture porte « $it »", it in FixturesMaFiche.FICHE); assertTrue(it, it !in lue.toString()) }
    }

    /** Le PDF se lit tel que servi, à la route du contrat ; au-delà de la borne du serveur (429), l'attente se dit. */
    @Test
    fun lePdfSeLitEtSaBorneSeDit() = runTest {
        val session = session(VersionContrat.MA_FICHE.toString())
        val service = checkNotNull(ServiceMonLotApi(session).maFiche)
        val fichier = session.appeler { b, c -> service.pdf(b, c, 0) }
        assertEquals("%PDF-1.7 ma fiche", fichier.readText())
        fichier.delete()
        assertEquals("GET /api/ma-fiche/pdf", residence.recues.last())
        residence.pdfDeMaFiche = 429 to """{"detail": "Trop de requêtes"}"""
        val lectures = residence.recues.size
        assertEquals("gardé, il ne se redemande pas", "%PDF-1.7 ma fiche", session.appeler { b, c -> service.pdf(b, c, 0) }.readText())
        assertEquals(lectures, residence.recues.size)
        assertEquals("relu après « tirer pour actualiser »", ErreurService.TropDEssais, runCatching { session.appeler { b, c -> service.pdf(b, c, 1) } }.exceptionOrNull())
    }
}
