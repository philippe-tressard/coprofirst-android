// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Deux locataires sur un même lot (coprofirst#4323, #788), par le client GÉNÉRÉ : ce que le conseil lit, ce qu'il peut faire, et ce qui part au serveur. */
class ServiceLocatairesDuLotTest {
    private val banc = ServeurCS(VersionContrat.LOCATAIRES_DU_LOT.toString())
    private val servis = banc.residence.locataires
    private val service = requireNotNull(ServiceLocatairesDuLotApi.de(banc.session))
    private val chargeur = Chargeur<List<SecondLocataire>>()
    private val liste = SecondsLocataires(service, chargeur)

    private fun lectures() = banc.residence.recues.count { it == "GET /api/admin/seconds-locataires" }

    private suspend fun lire(cas: String): SecondLocataire {
        servis.poser(cas)
        chargeur.etat = EtatChargement.Pret(service.seconds())
        return liste.cas.single()
    }

    @After
    fun arreter() = banc.close()

    @Test
    fun uneInstallationPlusAncienneNeLesOffrePas() {
        val porte = VersionContrat.LOCATAIRES_DU_LOT
        listOf(null, VersionContrat(porte.majeure, porte.mineure - 1, 99).toString()).forEach { contrat ->
            ServeurCS(contrat).use { assertNull("$contrat", ServiceLocatairesDuLotApi.de(it.session)) }
        }
        ServeurCS(VersionContrat(porte.majeure, porte.mineure + 1, 0).toString()).use { assertNotNull(ServiceLocatairesDuLotApi.de(it.session)) }
    }

    @Test
    fun lAncienEstRetenuDAbordEtJamaisAutrui() = runTest {
        val cas = lire(LocatairesSimules.REMPLACEMENT)
        assertEquals(HypotheseLocataire.Remplacement, cas.hypothese)
        assertEquals(LocalDate.of(2022, 3, 1) to null, cas.ancien.arriveLe to cas.ancien.inscritLe)
        assertTrue(cas.foyerAConfirmer)
        assertEquals("bail:41", cas.parti(null)?.ref)
        assertEquals(listOf("Logement 32 (lot 13)"), cas.parti("compte:62")?.lots)

        val sansLot = cas.copy(ancien = cas.ancien.copy(lots = emptyList()))
        assertEquals(listOf("compte:62"), sansLot.partants.map { it.ref })
        assertNull("le nouveau ne se retient pas à la place de l'ancien", sansLot.parti(null))
        assertNull(sansLot.parti("bail:41"))
        assertEquals("compte:62", sansLot.parti("compte:62")?.ref)
    }

    /** Le compte du NOUVEAU seul ferme les gestes (#806), comme le site et le serveur : celui de l'ancien n'empêche rien. */
    @Test
    fun aucunGesteTantQueLeCompteDuNouveauEstAValider() = runTest {
        val cas = lire(LocatairesSimules.A_VALIDER)
        assertTrue(cas.compteAValider)
        assertFalse(cas.foyerAConfirmer)
        assertEquals(emptyList<LocataireDuLot>(), cas.partants)
        val lesDeux = cas.copy(ancien = cas.ancien.copy(aValider = true))
        assertTrue(lesDeux.compteAValider)
        assertFalse("les deux en attente", lesDeux.foyerAConfirmer || lesDeux.partants.isNotEmpty())
        val lAncien = lesDeux.copy(nouveau = cas.nouveau.copy(aValider = false))
        assertFalse("l'ancien en attente ne ferme rien", lAncien.compteAValider)
        assertTrue(lAncien.foyerAConfirmer)
        assertEquals(listOf("bail:41"), lAncien.partants.map { it.ref })
        val valide = cas.copy(nouveau = cas.nouveau.copy(aValider = false))
        assertTrue(valide.foyerAConfirmer)
        assertEquals("celui qui ne quitterait rien n'est pas proposé", listOf("bail:41"), valide.partants.map { it.ref })
    }

    /** Chaque geste rend la liste à jour : rien ne se relit derrière lui. */
    @Test
    fun lesGestesRendentLaListe() = runTest {
        liste.memeFoyer(lire(LocatairesSimules.REMPLACEMENT))
        assertEquals("POST /api/admin/seconds-locataires/meme-foyer {\"ancien\":\"bail:41\",\"nouveau\":\"compte:62\"}", banc.residence.recues.last())
        assertEquals(0 to 1, liste.aDecider.size to liste.foyers.size)
        val foyer = liste.foyers.single()
        assertFalse(foyer.foyerAConfirmer)
        assertEquals("un départ reste possible", 2, foyer.partants.size)

        liste.partir(foyer, foyer.nouveau, LocalDate.of(2026, 12, 15))
        assertEquals(
            "POST /api/admin/seconds-locataires/depart {\"ancien\":\"bail:41\",\"nouveau\":\"compte:62\",\"parti\":\"compte:62\",\"date_sortie\":\"2026-12-15\"}",
            banc.residence.recues.last(),
        )
        assertEquals(emptyList<SecondLocataire>(), liste.cas)
        assertEquals(1, lectures())
    }

    /** « Relisez la liste » : le refus se dit, et la liste se relit ; si la relecture échoue, celle d'avant reste. */
    @Test
    fun unRefusFaitRelireLaListe() = runTest {
        val cas = lire(LocatairesSimules.REMPLACEMENT)
        servis.remplacante = LocatairesSimules.FOYER
        assertEquals(LocatairesSimules.REFUS, (runCatching { liste.memeFoyer(cas) }.exceptionOrNull() as? ErreurService.Refus)?.phraseServie)
        assertNull("il n'y est plus", liste.actuel(cas))
        assertEquals(listOf("bail:43"), liste.cas.map { it.ancien.ref })

        servis.lectureEnEchec = 500
        val foyer = liste.cas.single()
        assertEquals(
            LocatairesSimules.REFUS,
            (runCatching { liste.partir(foyer, foyer.ancien, LocalDate.of(2026, 12, 1)) }.exceptionOrNull() as? ErreurService.Refus)?.phraseServie,
        )
        assertEquals(foyer, liste.actuel(foyer))
    }

    /** Une hypothèse qu'une installation plus récente ajoute : la liste se lit, et ses gestes restent. */
    @Test
    fun uneHypotheseInconnueNeFaitRienTomber() = runTest {
        val cas = lire(LocatairesSimules.REMPLACEMENT.replace("\"remplacement\"", "\"colocation\""))
        assertEquals(HypotheseLocataire.Inconnue, cas.hypothese)
        assertTrue(cas.foyerAConfirmer)
    }

    @Test
    fun lesLocatairesSuccessifsGardentLOrdreServi() = runTest {
        servis.successifs = LocatairesSimules.SUCCESSIFS
        val (premier, second) = service.successifs()
        assertEquals("Logement 32 (lot 13)", premier.lot)
        assertEquals(listOf("Alix EXEMPLE", "Dominique FICTIF", "Sacha FICTIF", "Morgan FICTIF"), premier.locataires.map { it.nom })
        assertEquals(LocataireSuivi("Lucie ESSAI", null, null, enPlace = true), second.locataires.single())
    }
}
