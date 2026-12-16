// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.validations.AccueilArrivant
import fr.coprofirst.app.commun.validations.EtatValidations
import fr.coprofirst.app.commun.validations.ServiceValidationsApi
import fr.coprofirst.app.commun.validations.codesSaisis
import fr.coprofirst.app.commun.validations.file
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Les services réels de l'Espace CS, par le client GÉNÉRÉ, contre la résidence simulée :
 * chaque réponse de `FixturesEspaceCS` se lit comme une vraie, chaque geste part sur la
 * bonne route avec le bon corps, et l'état de la file suit le serveur.
 */
class ServiceEspaceCSTest {
    private val banc = ServeurCS()
    private val residence = banc.residence
    private val session = banc.session
    private val validations = ServiceValidationsApi(session)
    private val badges = ServiceBadgesApi(session)

    @After
    fun arreter() = banc.close()

    @Test
    fun laFileSeLitParLesTypesGeneres() = runTest {
        val file = validations.file()
        assertEquals(listOf(501, 502, 503), file.comptes.map { it.id })
        assertEquals("Camille EXEMPLE", file.comptes[0].nomAffiche)
        assertEquals("Bâtiment A", file.comptes[0].batimentNom)
        assertNull(file.comptes[0].nomAideAffiche)
        assertEquals("Claude FICTIF", file.comptes[2].nomAideAffiche)
        assertEquals(listOf(71, 72), file.commandes.map { it.id })
        assertEquals("Lot 104 — parking", file.commandes[1].lot)
        assertNull(file.commandes[1].batiment)
    }

    /** L'annonce du serveur passe telle quelle, avec son ton : l'avertissement reste un avertissement. */
    @Test
    fun validerRendLAnnonceDuServeur() = runTest {
        val etat = EtatValidations(validations, validations.file())
        val annonce = etat.valider(etat.comptes.first { it.id == 502 }, null, "accueil envoyé")
        assertEquals(TonAvis.Avertissement, annonce?.ton)
        assertEquals("Compte activé. ⚠️ Aucun lot trouvé dans l'import.", annonce?.texte)
        assertEquals(listOf(501, 503), etat.comptes.map { it.id })
        assertNull(etat.enCours)
        assertTrue(residence.recues.any { it.startsWith("POST /api/admin/comptes/502/traiter") && it.contains("\"action\":\"valider\"") })
    }

    /** « Nouvel Arrivant » : l'accueil part après la validation, et l'avis le dit à la suite de l'annonce. */
    @Test
    fun unNouvelArrivantEstAccueilli() = runTest {
        val etat = EtatValidations(validations, validations.file())
        val annonce = etat.valider(etat.comptes.first(), AccueilArrivant(" Bât. A ", ""), "Actions d'accueil envoyées.")
        assertEquals("Compte activé — 1 lot rattaché. Actions d'accueil envoyées.", annonce?.texte)
        assertEquals(TonAvis.Succes, annonce?.ton)
        val accueil = residence.recues.single { it.startsWith("POST /api/admin/utilisateurs/501/accueil-arrivant") }
        assertTrue(accueil, accueil.contains("\"batiment\":\"Bât. A\""))
        assertTrue("un champ vide ne part pas", !accueil.contains("ancien_resident\":\""))
    }

    @Test
    fun rejeterEtTraiterRetirentDeLaFile() = runTest {
        val etat = EtatValidations(validations, validations.file())
        etat.rejeter(etat.comptes.first { it.id == 503 })
        assertTrue(residence.recues.any { it.startsWith("POST /api/admin/comptes/503/traiter") && it.contains("\"refuser\"") })
        etat.traiter(etat.commandes.first { it.id == 71 }, codesSaisis("4521, 417D5927"))
        assertTrue(residence.recues.any { it.contains("/admin/commandes-acces/71/traiter") && it.contains("\"codes\":[\"4521\",\"417D5927\"]") && it.contains("\"accepter\"") })
        etat.traiter(etat.commandes.first { it.id == 72 }, null)
        assertTrue(residence.recues.any { it.contains("/admin/commandes-acces/72/traiter") && it.contains("\"refuser\"") })
        assertEquals(listOf(501, 502), etat.comptes.map { it.id })
        assertTrue(etat.commandes.isEmpty())
    }

    /** Un refus du serveur garde la file et rend sa phrase. */
    @Test
    fun unRefusGardeLaFile() = runTest {
        val etat = EtatValidations(validations, validations.file())
        val compte = etat.comptes.first()
        validations.traiterCompte(compte.id, valider = false)
        try {
            etat.rejeter(compte)
            fail("le serveur refuse un compte déjà traité")
        } catch (e: ErreurService.Refus) {
            assertEquals("Compte déjà traité", e.phraseServie)
        }
        assertEquals(3, etat.comptes.size)
        assertNull(etat.enCours)
    }

    @Test
    fun lesCodesSeDecoupentCommeLeSite() {
        assertEquals(listOf("4521", "417D5927", "TC-1"), codesSaisis(" 4521,417D5927 ; TC-1 "))
        assertEquals(emptyList<String>(), codesSaisis("  "))
    }

    @Test
    fun leParcSeLitEtSeRangeParPorteur() = runTest {
        val parc = badges.parc()
        assertEquals(6, parc.size)
        // Au plancher : le rang servi (nom puis prénom), Vigik et télécommandes mêlés ; sans porteur, en dernier.
        assertEquals(listOf("vigik-2", "vigik-1", "telecommande-3", "vigik-4", "vigik-6", "telecommande-5"), parc.filtrer(null, "").map { it.id })
        assertEquals(listOf("telecommande-3", "telecommande-5"), parc.filtrer(TypeAcces.Telecommande, "").map { it.id })
        // La recherche : tous les mots, sans accents ni casse, sur ce que la ligne affiche.
        assertEquals(listOf("vigik-4"), parc.filtrer(null, "celeste").map { it.id })
        assertEquals(listOf("vigik-1", "telecommande-3"), parc.filtrer(null, "alix lot").map { it.id })
        val sansLieu = parc.first { it.id == "vigik-4" }
        assertNull(sansLieu.lieu)
        assertEquals("Bât. A", parc.first { it.id == "vigik-1" }.lieu)
    }

    /**
     * #593 (coprofirst#3607) : au contrat 3.10.0, le rang servi se lit parmi toutes les personnes
     * connues et range seul — le badge du lot sans compte à son nom, le stock en dernier ; le
     * porteur sans compte se dit (`porteur_sans_compte`).
     */
    @Test
    fun auContratDesRangsLeRangServiRangeSeul() = runTest {
        ServeurCS(VersionContrat.PORTEURS_CLASSES.toString()).use { recent ->
            val parc = ServiceBadgesApi(recent.session).parc()
            assertEquals(listOf("vigik-2", "vigik-1", "telecommande-3", "vigik-6", "vigik-4", "telecommande-5"), parc.filtrer(null, "").map { it.id })
            assertEquals(listOf("vigik-6"), parc.filter { it.porteurSansCompte }.map { it.id })
        }
    }

    /**
     * #593 : sous le contrat 3.10.0, le stock est servi au rang 0 — le rang seul le mettrait en tête.
     * Les lignes sans porteur restent en fin, et « sans compte » s'ignore.
     */
    @Test
    fun auPlancherLesLignesSansPorteurRestentEnFin() = runTest {
        residence.telecommandes = FixturesEspaceCS.TELECOMMANDES.replace("\"porteur_rang\": 5", "\"porteur_rang\": 0")
        val parc = badges.parc()
        assertEquals(listOf("vigik-2", "vigik-1", "telecommande-3", "vigik-4", "telecommande-5", "vigik-6"), parc.filtrer(null, "").map { it.id })
        assertEquals(emptyList<String>(), parc.filter { it.porteurSansCompte }.map { it.id })
    }

    @Test
    fun unParcRefuseDitLaPhraseDuServeur() = runTest {
        residence.parcEnEchec = 403
        try {
            badges.parc()
            fail("le serveur refuse")
        } catch (e: ErreurService.Refus) {
            assertEquals("Accès réservé au conseil syndical", e.phraseServie)
        }
    }
}
