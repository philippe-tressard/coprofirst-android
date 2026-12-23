// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.fonctions.monlot.ResidenceSimulee
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Espace CS › Baux (coprofirst#3918, #656), né des arrivants de #636 (coprofirst#3778, contrat 3.19.0) : le
 * conseil lit tous les baux de la résidence et enregistre le locataire qui emménage. Le service réel, par le
 * client GÉNÉRÉ et greffé, contre la résidence simulée : la porte de version, la liste du conseil (un bail sans
 * bailleur s'y lit), les lots de la résidence, et chaque geste sur sa route, au corps que le serveur attend.
 */
class ServiceBauxCSTest {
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

    private val ouverte = session(VersionContrat.ARRIVANTS.toString())
    private val service = ServiceBauxCSApi(ouverte)

    @After
    fun arreter() = serveur.close()

    @Test
    fun laPorteNeSOuvreQuAuContratQuiLeSert() = runTest {
        assertTrue(service.arrivantsServis)
        assertFalse(ServiceBauxCSApi(session("3.18.0")).arrivantsServis)
        assertFalse(ServiceBauxCSApi(session(null)).arrivantsServis)
        // Fermée : le conseil lit toujours `tous-les-baux`, qui ne sert jamais un bail sans bailleur.
        val ferme = ServiceBauxCSApi(session("3.18.0")).baux()
        assertEquals(3, ferme.size)
        assertTrue(ferme.none { it.sansBailleur })
        assertTrue(residence.recues.any { it.startsWith("GET /api/bailleur/tous-les-baux") })
        assertTrue(residence.recues.none { it.contains("baux-du-conseil") })
    }

    @Test
    fun laListeDuConseilLitUnBailSansBailleur() = runTest {
        val baux = service.baux()
        assertEquals(4, baux.size)
        val arrivant = baux.single { it.sansBailleur }
        assertEquals("Camille EXEMPLE", arrivant.nomLocataire)
        assertEquals(417, arrivant.lotId)
        assertTrue(arrivant.enCours)
        assertTrue(residence.recues.none { it.contains("tous-les-baux") || it.contains("mes-baux") })
    }

    /** L'onglet lit les baux et les lots de la résidence ; des lots illisibles ne taisent que le nom d'un lot. */
    @Test
    fun lesDonneesDeLOngletPortentLesLotsDeLaResidence() = runTest {
        val donnees = DonneesBauxCS.lire(service)
        assertEquals(4, donnees.baux.size)
        assertEquals(listOf(15, 417, 450), donnees.lots.map { it.id })
        val sansLots = DonneesBauxCS.lire(
            object : ServiceBauxCS by service {
                override suspend fun tousLesLots() = throw ErreurService.Injoignable
            },
        )
        assertEquals(4, sansLots.baux.size)
        assertTrue(sansLots.lots.isEmpty())
    }

    @Test
    fun enregistrerCorrigerPuisTerminerUnArrivant() = runTest {
        assertEquals(listOf(15, 417, 450), service.tousLesLots().map { it.id })
        service.enregistrerArrivant(
            SaisieArrivant(
                lotIds = setOf(450, 15), locataire = IdentiteLocataire(" Nina ", "Essai", " "), dateEntree = LocalDate.of(2026, 12, 21),
                dateSortiePrevue = LocalDate.of(2027, 6, 30),
            ),
        )
        val crees = service.baux().filter { it.locataireNom == "Essai" }
        assertEquals(listOf(15, 450), crees.map { it.lotId })
        assertTrue(crees.all { it.sansBailleur && it.enCours })
        service.corrigerBail(crees[0].id, CorrectionBail(IdentiteLocataire("Nina", "Essai", "", "01 99 00 00 99"), null, "Une note"))
        service.terminerBail(crees[1].id, LocalDate.of(2026, 12, 31))
        val gestes = residence.recues.filterNot { it.startsWith("GET") }
        assertEquals(
            "POST /api/bailleur/arrivants {\"lot_ids\":[15,450],\"date_entree\":\"2026-12-21\",\"locataire_nom\":\"Essai\"," +
                "\"locataire_prenom\":\"Nina\",\"date_sortie_prevue\":\"2027-06-30\"}",
            gestes[0],
        )
        assertEquals(
            "PATCH /api/bailleur/arrivants/${crees[0].id} {\"locataire_nom\":\"Essai\",\"locataire_prenom\":\"Nina\"," +
                "\"locataire_telephone\":\"01 99 00 00 99\",\"notes\":\"Une note\"}",
            gestes[1],
        )
        assertEquals("POST /api/bailleur/arrivants/${crees[1].id}/terminer {\"date_sortie_reelle\":\"2026-12-31\"}", gestes[2])
        val relus = service.baux().associateBy { it.id }
        assertEquals("termine", relus.getValue(crees[1].id).statut)
        assertEquals("Une note", relus.getValue(crees[0].id).notes)
    }

    @Test
    fun unNomAbsentSeDitParLaPhraseDuServeur() = runTest {
        val refus = runCatching { service.enregistrerArrivant(SaisieArrivant(lotIds = setOf(15), dateEntree = LocalDate.of(2026, 12, 21))) }
            .exceptionOrNull()
        assertEquals(ErreurService.Refus("Le nom du locataire est requis", 422), refus)
    }

    @Test
    fun laSaisieExigeUnLotEtUnNom() {
        val entree = LocalDate.of(2026, 12, 21)
        assertFalse(SaisieArrivant(dateEntree = entree).complete)
        assertFalse(SaisieArrivant(lotIds = setOf(1), dateEntree = entree).complete)
        assertFalse(SaisieArrivant(lotIds = setOf(1), locataire = IdentiteLocataire(nom = "  "), dateEntree = entree).complete)
        val saisie = SaisieArrivant(locataire = IdentiteLocataire(nom = "Essai"), dateEntree = entree).avecLot(2, true).avecLot(3, true).avecLot(2, false)
        assertEquals(setOf(3), saisie.lotIds)
        assertTrue(saisie.complete)
    }
}
