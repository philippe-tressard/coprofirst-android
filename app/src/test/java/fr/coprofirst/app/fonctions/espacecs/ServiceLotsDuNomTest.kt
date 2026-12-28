// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.arrivee.LotsAuNom
import fr.coprofirst.app.commun.arrivee.LotsDuNomDuCompte
import fr.coprofirst.app.commun.arrivee.LotsDuNomSimules
import fr.coprofirst.app.commun.arrivee.ServiceLotsDuNomApi
import fr.coprofirst.app.commun.validations.ServiceValidationsApi
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Les lots que le nom ne suffit pas à attribuer (#771), par le client GÉNÉRÉ : ce que le conseil lit, et ce qui part au serveur. */
class ServiceLotsDuNomTest {
    private val banc = ServeurCS(VersionContrat.LOTS_DU_NOM.toString())
    private val residence = banc.residence
    private val service = checkNotNull(ServiceLotsDuNomApi.pour(banc.session))
    private val chargeur = Chargeur<LotsAuNom>()
    private val lots = LotsDuNomDuCompte(service, 31, chargeur)

    private fun gestes() = residence.recues.filterNot { it.startsWith("GET") }

    @After
    fun arreter() = banc.close()

    @Test
    fun uneInstallationPlusAncienneNeLesSertPas() {
        ServeurCS("4.32.0").use { assertNull(ServiceLotsDuNomApi.pour(it.session)) }
        ServeurCS().use { assertNull(ServiceLotsDuNomApi.pour(it.session)) }
    }

    /** Pas lus : rien ne part, et l'annonce le dira. Lus et aucun coché : une liste vide, qui dit « aucun n'est à elle ». */
    @Test
    fun laValidationDitCeQueLeConseilAVu() = runTest {
        val validations = ServiceValidationsApi(banc.session)
        validations.comptesEnAttente().map { it.id }.take(2).let { (premier, second) ->
            validations.traiterCompte(premier, valider = true, lots = null)
            validations.traiterCompte(second, valider = true, lots = emptySet())
            assertEquals(
                listOf("POST /api/admin/comptes/$premier/traiter {\"action\":\"valider\"}", "POST /api/admin/comptes/$second/traiter {\"action\":\"valider\",\"import_ids\":[]}"),
                gestes(),
            )
        }
    }

    @Test
    fun seulsLesLotsCochesEtVisiblesSeRattachent() = runTest {
        residence.lotsDuNom.poser(31, LotsDuNomSimules.FAMILLE)
        assertNull("rien n'est lu", lots.retenus)
        chargeur.etat = EtatChargement.Pret(service.lire(31))
        assertEquals("aucun d'avance", emptySet<Int>(), lots.retenus)
        assertEquals(listOf("Dominique FICTIF" to 2, "Alix FICTIF" to 0), lots.lus?.porteurs?.map { it.nom to it.lots.size })
        assertEquals(false, lots.lus?.homonyme)
        lots.retenir(72, true)
        lots.retenir(71, true)
        lots.retenir(99, true)
        lots.retenir(71, false)
        lots.rattacher()
        assertEquals("POST /api/admin/utilisateurs/31/lots-du-nom/confirmer {\"import_ids\":[72]}", gestes().single())
        assertEquals(listOf(71), lots.lus?.lots?.map { it.ligne })
        assertEquals(emptySet<Int>(), lots.retenus)
    }

    /** « Relisez-les » : le refus se dit, et la liste se relit. */
    @Test
    fun unRefusFaitRelireLaListe() = runTest {
        residence.lotsDuNom.poser(31, LotsDuNomSimules.HOMONYME)
        chargeur.etat = EtatChargement.Pret(service.lire(31))
        assertEquals(true, lots.lus?.homonyme)
        lots.retenir(73, true)
        residence.lotsDuNom.remplacante = LotsDuNomSimules.FAMILLE
        val refus = runCatching { lots.rattacher() }.exceptionOrNull()
        assertEquals(LotsDuNomSimules.REFUS, (refus as? ErreurService.Refus)?.phraseServie)
        assertEquals("la liste ne se relit pas", listOf(72, 71), lots.lus?.lots?.map { it.ligne })

        // La relecture échoue : le refus se dit, et la liste d'avant reste.
        residence.lotsDuNom.lectureEnEchec = 500
        assertEquals(LotsDuNomSimules.REFUS, (runCatching { lots.rattacher() }.exceptionOrNull() as? ErreurService.Refus)?.phraseServie)
        assertEquals(listOf(72, 71), lots.lus?.lots?.map { it.ligne })
    }
}
