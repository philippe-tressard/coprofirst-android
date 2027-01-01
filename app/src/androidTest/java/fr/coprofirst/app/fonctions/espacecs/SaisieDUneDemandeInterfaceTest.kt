// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTextReplacement
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Reconstruction
import fr.coprofirst.app.commun.acces.DemandesSimulees
import fr.coprofirst.app.commun.acces.ReperesDemandeAcces
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.demandes.ReperesDemandes
import fr.coprofirst.app.fonctions.profil.AccesSimules
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Le conseil saisit une demande de badge au nom de quelqu'un, avec ou sans compte (coprofirst#4370, #826). */
class SaisieDUneDemandeInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val demandes = DemandesSimulees()
    private val conseil = ResidenceSimuleeCS().also { it.demandes = demandes }
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = conseil::repondre) }
    private val reconstruction = Reconstruction(ecran)

    @After
    fun fermer() = serveur.close()

    private fun ouvrir(contrat: String = VersionContrat.SAISIE_DE_DEMANDE.toString(), administrateur: Boolean = false, sous: String? = null) {
        val conseiller = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat)))
        val droits = if (administrateur) {
            DroitsOnglet.depuis(listOf("conseil_syndical", "admin"), null, "copropriétaire_résident", estModerateur = true, accesMenu = AccesSimules.CONSEIL)
        } else {
            conseiller.droits
        }
        ecran.setContent { ThemeCoproFirst { reconstruction.Contenu { EcranEspaceCS(conseiller.copy(droits = droits, ongletVise = OngletVise("badges", sous))) } } }
    }

    private fun geste(nom: String) = ReperesDemandes.geste(nom)
    private fun compter(repere: String) = ecran.onAllNodesWithTag(repere).fetchSemanticsNodes().size
    private fun compterTexte(texte: String) = ecran.onAllNodes(hasText(texte, substring = true)).fetchSemanticsNodes().size

    /** Le demandeur, par son rang dans la liste. */
    private fun choisir(rang: Int) {
        ecran.toucherTag(ReperesDemandes.SAISIR_DEMANDEUR)
        ecran.toucherTag(ReperesDemandes.saisirPour(rang))
    }

    /** Une demande sans compte, saisie par le serveur simulé ; elle attend son code. */
    private fun demandeSansCompte(): Int {
        demandes.repondre("POST", "/acces/demandes", "", """{"lot_id": 12, "type": "vigik", "quantite": 1, "raison": "supplementaire", "fiche_sans_compte": "bail-5"}""")
        return PREMIERE
    }

    /** « Fait quand » : pour quelqu'un sans compte, et jusqu'à « Terminée » ; l'écran dit à chaque étape que le site ne le prévient pas. */
    @Test
    fun uneDemandeSansCompteSeSaisitPuisSeTraiteJusquAuBout() {
        ouvrir()
        ecran.toucherTag(ReperesDemandes.SAISIR)
        ecran.attendreTexte("Avec ou sans compte")
        ecran.amenerTag(ReperesDemandes.SAISIR_ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTag(ReperesDemandes.SAISIR_DEMANDEUR)
        ecran.attendreTexte("Sacha EXEMPLE")
        assertEquals("un compte jamais ouvert ne se choisit pas", 0, compterTexte("Morgan FICTIF"))
        ecran.toucherTag(ReperesDemandes.saisirPour(1))
        ecran.attendreTexte(PREVENEZ)
        ecran.attendreTexte("Sans compte${Separateur.point}Logement 31 (lot 12)")
        // Son seul lot est choisi d'avance.
        ecran.attendreTexte("Le demandeur sera facturé")
        ecran.amenerTag(ReperesDemandes.SAISIR_ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTag(ReperesDemandeAcces.raison("supplementaire"))
        ecran.amenerTag(ReperesDemandeAcces.COMMENTAIRE).performTextReplacement("Vu à la permanence.")
        ecran.toucherTag(ReperesDemandes.SAISIR_ENREGISTRER)
        ecran.attendreTexte("Demande enregistrée")
        val attendu = """POST /api/acces/demandes {"lot_id":12,"type":"vigik","raison":"supplementaire","quantite":1,"fiche_sans_compte":"bail-5","commentaire_cs":"Vu à la permanence."}"""
        assertEquals(attendu, conseil.recues.single { it.startsWith("POST /api/acces/demandes ") })

        // Elle s'ouvre d'elle-même : la traiter est ce qui suit.
        ecran.attendreTag(geste("codes.valider"))
        ecran.amenerTag(ReperesDemandes.carte(PREMIERE)).assertIsDisplayed().assertTextContains("Sans compte")
        ecran.attendreTexte("Saisie par Alix DEMO le")
        assertEquals("sa liste n'irait nulle part", 0, compter(geste("liste")))
        ecran.toucherTag(geste("refuser"))
        ecran.attendreTexte(PREVENEZ)
        ecran.toucherTexte("Annuler")
        ecran.toucherTag(geste("codes.valider"))
        ecran.toucherTag(geste("affectation.valider"))
        ecran.toucherTag(geste("site.valider"))
        ecran.attendreTag(geste("remise.par"))
        ecran.attendreTexte(PREVENEZ)
        ecran.toucherTag(geste("remise.par"))
        ecran.toucherTag(ReperesDemandes.remettant(2))
        ecran.toucherTag(geste("remise.valider"))
        ecran.attendreTag(geste("facturation.relire"))
        ecran.attendreTexte(PREVENEZ)
        ecran.toucherTag(geste("facturation.relire"))
        ecran.toucherTag(ReperesDemandes.APERCU)
        ecran.attendreTexte("Demande terminée")
    }

    /** Pour un compte : son lot se choisit parmi les siens, et la demande part à son nom. Changer de personne rend le choix du lot. */
    @Test
    fun uneDemandePourUnCompteDemandeSonLot() {
        demandes.locataire = true
        ouvrir()
        ecran.toucherTag(ReperesDemandes.SAISIR)
        choisir(1)
        ecran.attendreTexte("Son bailleur sera facturé")
        choisir(0)
        ecran.attendreTexte("Le demandeur sera prévenu.")
        ecran.toucherTag(ReperesDemandeAcces.raison("perte"))
        ecran.amenerTag(ReperesDemandes.SAISIR_ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTexte("Bâtiment A / Cave (lot 45)")
        ecran.amenerTag(ReperesDemandes.SAISIR_ENREGISTRER).assertIsEnabled()
        ecran.toucherTag(ReperesDemandes.SAISIR_ENREGISTRER)
        ecran.attendreTexte("Demande enregistrée")
        val partie = conseil.recues.single { it.startsWith("POST /api/acces/demandes ") }
        assertTrue(partie, "\"user_id\":31" in partie && "fiche_sans_compte" !in partie && "\"lot_id\":45" in partie)
    }

    @Test
    fun unCompteSansLotNePeutPasDemander() {
        demandes.sansLot = true
        ouvrir()
        ecran.toucherTag(ReperesDemandes.SAISIR)
        choisir(0)
        ecran.attendreTexte("Ce compte n’est rattaché à aucun lot")
        ecran.amenerTag(ReperesDemandes.SAISIR_ENREGISTRER).assertIsNotEnabled()
    }

    /** L'écran recréé garde qui, quoi et le commentaire ; fermer une saisie entamée se confirme. */
    @Test
    fun laSaisieSurvitALaRotationEtNeSePerdPasDUnGeste() {
        ouvrir()
        ecran.toucherTag(ReperesDemandes.SAISIR)
        choisir(1)
        ecran.amenerTag(ReperesDemandeAcces.COMMENTAIRE).performTextReplacement("À rappeler.")
        reconstruction.reconstruire()
        ecran.amenerTag(ReperesDemandeAcces.COMMENTAIRE).assertTextContains("À rappeler.")
        ecran.attendreTexte("Céleste MODÈLE")
        ecran.toucherTexte("Annuler")
        ecran.toucherTag(ReperesDemandes.SAISIR_ABANDONNER)
        ecran.attendreDisparitionTag(ReperesDemandes.SAISIR_ENREGISTRER)
        assertTrue(conseil.recues.none { it.startsWith("POST /api/acces/demandes ") })
    }

    /** Effacer la demande d'une personne sans compte : l'administrateur, après confirmation. */
    @Test
    fun lAdministrateurEffaceUneDemandeSansCompte() {
        val id = demandeSansCompte()
        ouvrir(administrateur = true, sous = "demande-acces-$id")
        ecran.toucherTag(geste("supprimer"))
        ecran.attendreTexte("La demande de Céleste MODÈLE sera effacée")
        ecran.toucherTag(geste("supprimer.confirmer"))
        ecran.attendreTexte("Demande supprimée")
        ecran.attendreDisparitionTag(ReperesDemandes.carte(id))
        assertEquals(1, conseil.recues.count { it.startsWith("DELETE /api/acces/demandes/$id") })
    }

    /** Le conseil ne l'efface pas, et la demande d'un compte ne s'efface pas. */
    @Test
    fun leConseilNEffacePasUneDemande() {
        val id = demandeSansCompte()
        ouvrir(sous = "demande-acces-$id")
        ecran.amenerTag(geste("refuser")).assertIsDisplayed()
        assertEquals(0, compter(geste("supprimer")))
    }

    /** Le refus du serveur se dit, et la demande reste. */
    @Test
    fun uneSuppressionRefuseeGardeLaDemande() {
        val id = demandeSansCompte()
        ouvrir(administrateur = true, sous = "demande-acces-$id")
        ecran.attendreTag(geste("codes.valider"))
        demandes.repondre("POST", "/acces/demandes/$id/codes", "", """{"codes": ["V-2101"]}""")
        ecran.toucherTag(geste("supprimer"))
        ecran.toucherTag(geste("supprimer.confirmer"))
        ecran.attendreTexte("Un badge est posé")
        ecran.attendreTag(geste("affectation.valider"))
    }

    @Test
    fun uneInstallationPlusAncienneNeProposePasLaSaisie() {
        ouvrir(contrat = "4.51.0")
        ecran.attendreTag(ReperesDemandes.CLOSES)
        assertEquals(0, compter(ReperesDemandes.SAISIR))
    }

    private companion object {
        const val PREMIERE = 40
        const val PREVENEZ = "le site ne lui envoie rien, prévenez-le vous-même"
    }
}
