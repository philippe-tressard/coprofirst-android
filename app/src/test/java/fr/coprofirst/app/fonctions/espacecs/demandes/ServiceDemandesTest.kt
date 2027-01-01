// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import fr.coprofirst.api.modeles.CodeEcarteOut
import fr.coprofirst.api.modeles.CommandeAccesCreate
import fr.coprofirst.api.modeles.DemandeDetail
import fr.coprofirst.api.modeles.EntreeIn
import fr.coprofirst.api.modeles.RemiseIn
import fr.coprofirst.api.modeles.StatutCommande
import fr.coprofirst.app.commun.acces.DemandesSimulees
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.validations.ServiceValidationsApi
import fr.coprofirst.app.commun.validations.file
import fr.coprofirst.app.fonctions.espacecs.ServeurCS
import fr.coprofirst.app.fonctions.espacecs.ServiceBadgesApi
import fr.coprofirst.app.fonctions.espacecs.filtrer
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

/** Traiter une demande et tenir le stock (coprofirst#4370, #812), par le client GÉNÉRÉ : ce qui se lit et ce qui part. */
class ServiceDemandesTest {
    private val banc = ServeurCS(VersionContrat.DEMANDES_DE_BADGE.toString())
    private val demandes = banc.residence.demandes
    private val service = ServiceDemandesApi(banc.session)

    private fun recue() = banc.residence.recues.last()

    @After
    fun arreter() = banc.close()

    /** De la demande à « Terminée » : chaque geste rend l'étape suivante, celle du serveur. */
    @Test
    fun chaqueGesteRendLaDemandeAvancee() = runTest {
        val id = demandes.demander(raison = "perte")
        assertTrue(service.offertes)
        assertEquals("ancien", service.lire(id).etape?.value)
        assertEquals("stock", service.desactiver(id, listOf(7)).etape?.value)
        assertEquals("POST /api/acces/demandes/$id/ancien {\"desactive\":true,\"objet_ids\":[7]}", recue())
        assertEquals("affectation", service.prendre(id, listOf("V-2101")).etape?.value)
        assertEquals("POST /api/acces/demandes/$id/codes {\"codes\":[\"V-2101\"]}", recue())
        assertEquals("site", service.affecter(id).etape?.value)
        assertEquals("remise", service.programmer(id).etape?.value)
        val remise = RemiseIn(LocalDate.of(2026, 12, 20), RemiseIn.Lieu.MAIN_PROPRE, remisParId = 2)
        assertEquals("facturation", service.remettre(id, remise).etape?.value)
        assertEquals("rien n'est parti avant la facturation", emptyList<String>(), demandes.envois)
        val terminee = service.facturer(id, 2500, sansEnvoi = false)
        assertEquals(StatutCommande.ACCEPTEE to null, terminee.statut to terminee.etape)
        assertEquals("POST /api/acces/demandes/$id/facturation {\"montant_centimes\":2500,\"sans_envoi\":false}", recue())
        assertEquals(emptyList<Int>(), service.lignes().map { it.id })
        assertEquals(listOf(id), service.lignes(closes = true).map { it.id })
    }

    @Test
    fun leCommentaireDuConseilSEffaceEnEnvoyantNull() = runTest {
        val id = demandes.demander()
        assertEquals("Syndic relancé", service.commenter(id, "Syndic relancé").commentaireCs)
        assertNull(service.commenter(id, null).commentaireCs)
        assertEquals("PUT /api/acces/demandes/$id/commentaire {\"commentaire\":null}", recue())
    }

    @Test
    fun uneEtapeFaiteParUnAutreEstRefusee() = runTest {
        val id = demandes.demander()
        demandes.faiteAilleurs = true
        try {
            service.prendre(id, listOf("V-2101"))
            fail("l'étape était faite")
        } catch (refus: ErreurService.Refus) {
            assertEquals("Cette étape est déjà faite", refus.phraseServie)
        }
        assertEquals("la demande relue dit où elle en est", "affectation", service.lire(id).etape?.value)
    }

    @Test
    fun lEntreeEnStockSeVerifieSansRienEnregistrer() = runTest {
        val entree = listOf(EntreeIn(EntreeIn.Type.VIGIK, null, "V-2101\nV-3001"))
        val lue = service.verifier(entree)
        assertNull(lue.stock)
        assertEquals(CodeEcarteOut.Motif.EN_STOCK, lue.entrees.single().ecartes.single().motif)
        assertEquals(3, service.stock().totalVigik)
        assertEquals(4, service.ajouter(entree).stock?.totalVigik)
        assertEquals("Badges Vigik", service.stock().lignes.first().libelle)
        assertEquals(emptyList<String>(), demandes.envois)
        service.envoyerStock()
        assertEquals(listOf("État du stock"), demandes.envois)
    }

    @Test
    fun leChoixDesCodesPartDesPlusAnciensDuStock() = runTest {
        val id = demandes.demander(quantite = 2)
        assertEquals(listOf("V-2101", "V-2102"), ChoixDeCodes.de(service.lire(id)).choisis)
        val pris: DemandeDetail = service.prendre(id, listOf("V-2101", "V-2103"))
        assertEquals("un code pris n'est plus libre", listOf("V-2102"), pris.disponibles)
    }

    /** « Où : En stock » : les badges que rien ni personne n'a, en service. */
    @Test
    fun leStockEstDansLaListeDesBadges() = runTest {
        banc.residence.stockDansLeParc = true
        val parc = ServiceBadgesApi(banc.session).parc()
        val libres = parc.filtrer(TypeAcces.Vigik, "", enStock = true)
        assertEquals("ni un prestataire, ni un badge sans porteur nommé mais au lot", listOf("V-2101", "V-2102", "V-2103"), libres.map { it.code })
        assertEquals(parc.size, parc.filtrer(null, "").size)
    }

    @Test
    fun laFileOuvreLesDemandesAuLieuDeLesAccepter() = runTest {
        demandes.demander()
        val file = ServiceValidationsApi(banc.session).file()
        assertEquals(1, file.demandes?.size)
        assertEquals("les deux gestes d'avant ne se proposent plus", 0, file.commandes.size)
    }

    /** Pour un compte ouvert, ou pour quelqu'un sans compte qui n'attend pas son entrée : jamais un compte qui n'a pas été ouvert (#826). */
    @Test
    fun leConseilSaisitPourUnCompteOuPourUneFiche() = runTest {
        val (sacha, celeste) = service.demandeurs().also { assertEquals(listOf("Sacha EXEMPLE", "Céleste MODÈLE"), it.map { qui -> qui.titre }) }
        assertEquals(listOf(12, 45), service.demandeur(sacha).lots.map { it.id })
        assertEquals("GET /api/acces/demandes/demandeurs/31", recue().trim())
        val lot = service.demandeur(celeste).lots.single()
        assertEquals("GET /api/acces/demandes/demandeurs-sans-compte/bail-5", recue().trim())
        val raison = CommandeAccesCreate.Raison.PERTE
        val sienne = demandeSaisie(sacha, lot, TypeAcces.Vigik, 2, raison, "  ")
        assertEquals(listOf(31, null, null), listOf(sienne.userId, sienne.ficheSansCompte, sienne.commentaireCs))
        val saisie = service.saisir(demandeSaisie(celeste, lot, TypeAcces.Vigik, 1, raison, " Vu "))
        assertEquals(listOf(true, "Céleste MODÈLE", "Vu", true), listOf(saisie.sansCompte, saisie.demandeurNom, saisie.commentaireCs, saisie.peutEffacer))
        assertEquals(listOf(true), service.lignes().map { it.sansCompte })
        service.supprimer(saisie.id)
        assertEquals(emptyList<Int>(), service.lignes().map { it.id })
    }

    @Test
    fun laSaisieAttendSaPorte() {
        assertFalse("4.48.0 traite, mais ne saisit pas", service.saisissables)
        ServeurCS(VersionContrat.SAISIE_DE_DEMANDE.toString()).use { assertTrue(ServiceDemandesApi(it.session).saisissables) }
    }

    /** Sous la porte : ni demande pas à pas ni stock, et la file garde ses deux gestes. Aucune route neuve n'est appelée. */
    @Test
    fun uneInstallationPlusAncienneGardeLaFileDAvant() = runTest {
        ServeurCS("4.44.0").use { ancien ->
            assertFalse(ServiceDemandesApi(ancien.session).offertes)
            val file = ServiceValidationsApi(ancien.session).file()
            assertNull(file.demandes)
            assertTrue(file.commandes.isNotEmpty())
            assertFalse(ancien.residence.recues.any { "/acces/demandes" in it })
        }
    }
}
