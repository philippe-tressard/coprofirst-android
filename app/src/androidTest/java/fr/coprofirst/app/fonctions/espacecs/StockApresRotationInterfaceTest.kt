// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.acces.DemandesSimulees
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.demandes.ReperesDemandes
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Des codes saisis, puis l'activité recréée, la vraie : une feuille a sa propre fenêtre, que `Reconstruction` ne sauve pas (#812). */
@RunWith(AndroidJUnit4::class)
class StockApresRotationInterfaceTest {
    @get:Rule
    val ecran = createEmptyComposeRule()
    private val demandes = DemandesSimulees()
    private val conseil = ResidenceSimuleeCS().also { it.demandes = demandes }
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = conseil::repondre) }
    private val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = VersionContrat.DEMANDES_DE_BADGE.toString()))

    @After
    fun fermer() = serveur.close()

    private fun montrer(activite: ComponentActivity) = activite.setContent {
        ThemeCoproFirst { EcranEspaceCS(contexteEspaceCS(session).copy(ongletVise = OngletVise("badges", null))) }
    }

    private fun lecturesDuStock() = conseil.recues.count { it.startsWith("GET /api/acces/stock") }

    @Test
    fun lesCodesSaisisRestentQuandLeStockNeSeRelitPas() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity(::montrer)
            ecran.toucherTag(ReperesDemandes.STOCK_AJOUTER)
            val case = ReperesDemandes.stockCase("telecommande-tous")
            ecran.amenerTag(case).performTextReplacement("417D5927")
            demandes.enPanne = "GET /acces/stock"
            val avant = lecturesDuStock()
            scenario.recreate()
            scenario.onActivity(::montrer)
            ecran.attendreQue("le stock est redemandé") { lecturesDuStock() > avant }
            ecran.waitForIdle()
            ecran.amenerTag(case).assertTextContains("417D5927")
        }
    }
}
