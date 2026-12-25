// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.retourDuSysteme
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Espace CS › Plan des lots (coprofirst#3931, #660) à l'écran, sur une résidence inventée (`FixturesPlan`), par le vrai client. */
@RunWith(AndroidJUnit4::class)
class PlanDesLotsInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre)
    }

    private fun ouvrir(onglet: String = "plan-lots", contrat: String = VersionContrat.PLAN_DES_LOTS.toString()) {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat)))
        ecran.setContent { ThemeCoproFirst { EcranEspaceCS(contexte) } }
        ecran.toucherTag(ReperesOnglets.onglet(onglet))
    }

    @After
    fun fermer() = serveur.close()

    /** Le doigt posé sur la pièce, pas sur son repère : c'est la forme dessinée qui répond. */
    private fun toucherLeDessin(niveau: Int, x: Float, y: Float) {
        ecran.amenerTag(ReperesPlan.dessin(niveau)).performTouchInput { click(Offset(width * x, height * y)) }
    }

    @Test
    fun toucherUnLotOuvreSaFicheEtLeRetourRameneAuPlan() {
        ouvrir()
        // Le rez-de-chaussée du premier bâtiment, puis le troisième étage.
        ecran.attendreTag(ReperesPlan.dessin(1))
        ecran.toucherTag(ReperesPlan.niveau(3))
        ecran.attendreTag(ReperesPlan.dessin(3))
        ecran.amener(hasText("Touchez un lot pour le nommer et ouvrir sa fiche."))
        toucherLeDessin(3, 0.5f, 0.9f)
        ecran.amener(hasText("Touchez un lot pour le nommer et ouvrir sa fiche."))
        toucherLeDessin(3, 0.1f, 0.5f)
        ecran.attendre(hasTestTag(ReperesPlan.zone(31)) and isSelected())
        ecran.toucherTag(ReperesPlan.fiche(12))
        ecran.attendreTag(ReperesFiches.RETOUR)
        ecran.amenerTag(ReperesFiches.section("personnes"))
        ecran.retourDuSysteme()
        ecran.attendre(hasTestTag(ReperesPlan.niveau(3)) and isSelected())
        ecran.amenerTag(ReperesPlan.fiche(12))
    }

    @Test
    fun lePlanSAgranditEtSeRemet() {
        ouvrir()
        ecran.amenerTag(ReperesPlan.TOUT).assertIsNotEnabled()
        ecran.toucherTag(ReperesPlan.AGRANDIR)
        ecran.amenerTag(ReperesPlan.TOUT).assertIsEnabled()
        ecran.toucherTag(ReperesPlan.TOUT)
        ecran.waitForIdle()
        ecran.amenerTag(ReperesPlan.REDUIRE).assertIsNotEnabled()
        ecran.amenerTag(ReperesPlan.dessin(1)).performTouchInput {
            pinch(center - Offset(20f, 0f), center - Offset(200f, 0f), center + Offset(20f, 0f), center + Offset(200f, 0f))
        }
        ecran.amenerTag(ReperesPlan.TOUT).assertIsEnabled()
    }

    @Test
    fun chercherOuvreLEtageDuLotEtDitCeQuiNEstQueDansLaCoupe() {
        ouvrir()
        ecran.toucherTag(ReperesPlan.RECHERCHE)
        ecran.onNodeWithTag(ReperesPlan.RECHERCHE).performTextInput("31")
        ecran.attendreTag(ReperesPlan.dessin(3))
        ecran.attendreTexte("1 lot trouvé")
        ecran.toucherTag(ReperesPlan.vue(coupe = true))
        ecran.amener(hasTestTag(ReperesPlan.case(12)) and isSelected()).assertIsDisplayed()
        ecran.amener(hasContentDescription("La grande place (lot 52), n° 7")).assertIsDisplayed()
        ecran.amener(hasText("Non situés")).assertIsDisplayed()
        ecran.toucherTag(ReperesPlan.case(12))
        ecran.attendreTag(ReperesFiches.RETOUR)
    }

    @Test
    fun laResidenceVueDEnHaut() {
        ouvrir()
        ecran.toucherTag(ReperesPlan.RESIDENCE)
        ecran.attendreTag(ReperesPlan.DESSIN_RESIDENCE)
        ecran.attendreDisparitionTag(ReperesPlan.niveau(1))
        ecran.toucherTag(ReperesPlan.batiment("Bât. B"))
        ecran.attendreTag(ReperesPlan.dessin(4))
    }

    @Test
    fun sansEtageDessineLaCoupeSeule() {
        residence.aucunEtageDessine = true
        ouvrir()
        ecran.attendreTag(ReperesPlan.DESSIN_RESIDENCE)
        ecran.amenerTag(ReperesPlan.case(11))
        ecran.attendreDisparitionTag(ReperesPlan.vue(coupe = false))
    }

    /** La fiche d'une personne : l'étage de son lot dessiné, et le lien vers la coupe pour celui qui ne l'est pas. */
    @Test
    fun laFicheMontreOuSontSesLots() {
        ouvrir("fiches")
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.attendreTag(ReperesFiches.RETOUR)
        ecran.amener(hasText("Pas encore dessiné sur le plan :")).assertIsDisplayed()
        ecran.amenerTag(ReperesPlan.dessin(3))
        ecran.toucherTag(ReperesPlan.voir(45))
        ecran.attendre(hasTestTag(ReperesPlan.case(45)) and isSelected())
        ecran.onNodeWithTag(ReperesPlan.case(45)).assertIsDisplayed()
        ecran.retourDuSysteme()
        // La fiche se retrouve où on l'a quittée, sans la faire défiler.
        ecran.attendreTag(ReperesPlan.voir(45))
    }

    @Test
    fun laFicheDUnLotMeneAuPlan() {
        ouvrir("fiches")
        ecran.toucherTag(ReperesFiches.LOTS)
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.toucherTag(ReperesPlan.voir(12))
        ecran.attendre(hasTestTag(ReperesPlan.niveau(3)) and isSelected())
        ecran.amenerTag(ReperesPlan.fiche(12))
    }

    /** Sous le contrat qui dit `partagee`, l'onglet n'est pas dans la barre, et les fiches ne disent rien du plan. */
    @Test
    fun uneInstallationPlusAncienneNEnMontreRien() {
        ouvrir("fiches", contrat = "4.11.0")
        ecran.attendreDisparitionTag(ReperesOnglets.onglet("plan-lots"))
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.amenerTag(ReperesFiches.section("baux"))
        assertTrue(residence.recues.none { it.contains("/plan") || it.contains("schema-coupe") })
    }
}
