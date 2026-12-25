// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** « Où se trouve mon lot » (coprofirst#3931, #660), sous chaque lot de « Mes lots », tel que l'API sert ses étages. */
@RunWith(AndroidJUnit4::class)
class PlanDeMesLotsInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private lateinit var serveur: ServeurDeTest

    private fun ouvrir(residence: ResidenceSimulee, contrat: VersionContrat = VersionContrat.PLAN_DES_LOTS) {
        serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(repondre = residence::repondre) }
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat.toString()))
        ecran.setContent {
            ThemeCoproFirst { EcranMonLot(ServiceMonLotApi(session), session, BarreDuHaut(), DroitsOnglet(), { false }) { ServiceCompteApi(session).moiOuRien() } }
        }
        ecran.attendreTag(ReperesMonLot.onglet("lots"))
    }

    @After
    fun fermer() = serveur.close()

    @Test
    fun chaqueLotDitOuIlEst() {
        ouvrir(ResidenceSimulee())
        ecran.amener(hasText("Où se trouve mon lot", substring = true)).assertIsDisplayed()
        ecran.amenerTag(ReperesPlan.dessin(2))
        // Toucher son lot le nomme, sans fiche à ouvrir.
        ecran.toucherTag(ReperesPlan.zone(21))
        ecran.amener(hasTestTag(ReperesPlan.NOM) and hasText("Logement 21 (lot 15)")).assertIsDisplayed()
        ecran.attendreDisparitionTag(ReperesPlan.zone(22))

        // Une cave dans une pièce qui en réunit plusieurs : l'écran le dit, sur la portion de son bâtiment.
        ecran.toucherTag(ReperesMonLot.lot(417))
        ecran.amenerTag(ReperesPlan.dessin(9))
        ecran.amener(hasText("la pièce dessinée réunit plusieurs lots", substring = true)).assertIsDisplayed()
        ecran.attendreTexte("Sous-sol 1")
    }

    @Test
    fun leBailleurChoisitLeLotASituer() {
        ouvrir(ResidenceSimulee(moi = FixturesMonLot.moiBailleur))
        ecran.toucherTag(ReperesPlan.lot(417))
        ecran.amenerTag(ReperesPlan.dessin(9))
    }

    /** Un plan illisible se dit, et les lots restent. */
    @Test
    fun unPlanIllisibleNeRetientPasLesLots() {
        ouvrir(ResidenceSimulee().apply { mesNiveaux = null })
        ecran.attendreTexte("Le plan de votre étage n’a pas pu être chargé")
        ecran.attendreTexte("Porte ou place")
    }

    @Test
    fun uneInstallationPlusAncienneNEnDitRien() {
        val residence = ResidenceSimulee()
        ouvrir(residence, VersionContrat.HISTORIQUE_DU_BAIL)
        ecran.attendreTexte("Porte ou place")
        ecran.attendreDisparition(hasText("Où se trouve mon lot", substring = true))
        assertTrue(residence.recues.none { it.contains("/plan/") })
    }
}
