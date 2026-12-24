// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.AccesOut
import fr.coprofirst.api.modeles.AccesPorteur
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.constats.ConstatServi
import fr.coprofirst.app.commun.validations.AccueilArrivant
import fr.coprofirst.app.commun.validations.EtatValidations
import fr.coprofirst.app.commun.validations.ServiceValidationsApi
import fr.coprofirst.app.commun.validations.codesSaisis
import fr.coprofirst.app.commun.validations.file
import fr.coprofirst.app.session.ErreurService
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
        assertEquals("Place 104", file.commandes[1].lot)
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
        // Le rang servi seul (nom puis prénom), Vigik et télécommandes mêlés : le badge du lot sans compte
        // à son nom, le stock en dernier (coprofirst#3607, #593).
        assertEquals(listOf("vigik-2", "vigik-1", "telecommande-3", "vigik-6", "vigik-4", "telecommande-5"), parc.filtrer(null, "").map { it.id })
        assertEquals(listOf("telecommande-3", "telecommande-5"), parc.filtrer(TypeAcces.Telecommande, "").map { it.id })
        // La recherche : tous les mots, sans accents ni casse, sur ce que la ligne affiche.
        assertEquals(listOf("vigik-4"), parc.filtrer(null, "celeste").map { it.id })
        assertEquals(listOf("vigik-1"), parc.filtrer(null, "alix logement").map { it.id })
        assertEquals(listOf("telecommande-3"), parc.filtrer(null, "alix place").map { it.id })
        // #640 (coprofirst#3784) : le lot se dit tel que servi, nommé par le serveur dans la langue de la requête.
        assertEquals(listOf("Logement 12", "Place 104"), listOf("vigik-1", "telecommande-3").map { id -> parc.first { it.id == id }.lotLibelle })
        val sansLieu = parc.first { it.id == "vigik-4" }
        assertNull(sansLieu.lieu)
        assertEquals("Bât. A", parc.first { it.id == "vigik-1" }.lieu)
    }

    /**
     * #692 : avant le contrat 4.4.0, « Place 104 » porte le numéro de l'acte — le parc et les demandes le savent, et l'écran le
     * dit (`nomDeLot`) ; le nom servi reste lisible et cherchable. À partir de 4.4.0, il se lit tel quel.
     */
    @Test
    fun leNumeroDeLActeNePasseJamaisPourLaPlace() = runTest {
        listOf("4.4.0" to true, "4.3.0" to false, "3.16.0" to false, null to false).forEach { (contrat, parLaPorte) ->
            ServeurCS(contrat).use { serveur ->
                val parc = ServiceBadgesApi(serveur.session).parc()
                assertEquals("$contrat", setOf(parLaPorte), parc.map { it.lotParLaPorte }.toSet())
                assertEquals("$contrat", listOf("telecommande-3"), parc.filtrer(null, "place 104").map { it.id })
                val demandes = ServiceValidationsApi(serveur.session).commandesEnAttente()
                assertEquals("$contrat", listOf("Logement 12" to parLaPorte, "Place 104" to parLaPorte), demandes.map { it.lot to it.lotParLaPorte })
            }
        }
    }

    /** #593 (coprofirst#3607) : le porteur sans compte se dit (`porteur_sans_compte`), au plancher depuis v3.155.0. */
    @Test
    fun lePorteurSansCompteSeDit() = runTest {
        assertEquals(listOf("vigik-6"), badges.parc().filter { it.porteurSansCompte }.map { it.id })
    }

    /**
     * coprofirst#3702, #607 (contrat 3.14.0) : l'exception du conseil, son commentaire (blanc : rien) et
     * le prestataire se lisent ; une installation plus ancienne ne les sert pas, ils valent leur défaut.
     */
    @Test
    fun lExceptionLeCommentaireEtLePrestataireSeLisent() = runTest {
        val parc = badges.parc().associateBy { it.id }
        assertEquals(listOf("vigik-1"), parc.values.filter { it.exceptionCs }.map { it.id })
        assertEquals(mapOf("vigik-2" to "Camille EXEMPLE"), parc.values.filter { it.locataireNom != null }.associate { it.id to it.locataireNom })
        assertEquals("Ouvre aussi le bât. B : décision du conseil du 12 mars.", parc.getValue("vigik-1").commentaire)
        assertNull("un commentaire blanc ne se montre pas", parc.getValue("telecommande-3").commentaire)
        assertEquals(listOf("vigik-4"), parc.values.filter { it.prestataire }.map { it.id })
        val ancien = parc.getValue("vigik-2")
        assertEquals(Triple(false, null, false), Triple(ancien.exceptionCs, ancien.commentaire, ancien.prestataire))
    }

    /** #632 (coprofirst#3777, contrat 3.18.0) : la personne extérieure se lit ; un badge sans elle, ou d'une installation plus ancienne, n'en a pas. */
    @Test
    fun laPersonneExterieureSeLit() = runTest {
        val parc = badges.parc().associateBy { it.id }
        assertEquals(
            PersonneExterieure("Aide à domicile", "Firmin FICTIF", null, "firmin@exemple.test"),
            parc.getValue("telecommande-5").personneExterieure,
        )
        assertEquals(listOf("telecommande-5"), parc.values.filter { it.personneExterieure != null }.map { it.id })
    }

    /** Les constats des badges et des télécommandes (au plancher depuis v3.158.1, #603). */
    @Test
    fun lesConstatsDuParcSeLisent() = runTest {
        assertEquals(listOf("badge_exception", "badge_exces"), badges.constatsBadges().map { it.code })
        assertEquals(14, badges.constatsBadges().last().lots.size)
        assertTrue("sans objets servis, aucun (#609)", badges.constatsBadges().all { it.objets.isEmpty() })
        val constats = badges.constatsTelecommandes()
        val attendus = listOf(
            ConstatServi("tc_sans_acces_fixe", "avertissement", constats[0].message, listOf("105"), listOf("télécommande TC-0003")),
            ConstatServi("tc_prestataire_archive", "avertissement", constats[1].message, objets = listOf("télécommande TC-0011")),
        )
        assertEquals(attendus, constats)
    }

    /** Une lecture de constats refusée remonte : l'écran tait l'encart, le parc reste (`OngletBadges`). */
    @Test
    fun unConstatRefuseRemonte() = runTest {
        residence.constatsEnEchec = 500
        try {
            badges.constatsBadges()
            fail("le serveur refuse")
        } catch (_: ErreurService) {
        }
        assertEquals(6, badges.parc().size)
    }

    /**
     * 🔒 Le commentaire et l'exception du conseil ne se servent qu'au conseil : ni la vue du porteur
     * (`AccesOut`) ni sa liste (`AccesPorteur`) ne les portent — la greffe (`CHAMPS`) ne les y met pas.
     */
    @Test
    fun lePorteurNeVoitNiLExceptionNiLeCommentaire() {
        listOf(AccesOut::class.java, AccesPorteur::class.java).forEach { schema ->
            val champs = schema.declaredFields.map { it.name }
            assertTrue("${schema.simpleName} se lit", "code" in champs)
            assertTrue("${schema.simpleName} : $champs", champs.none { it == "exceptionCs" || it == "commentaire" })
        }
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
