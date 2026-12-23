// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** L'avis éphémère paraît au geste, reste le temps du site, puis s'en va ; le suivant le remplace. */
@RunWith(AndroidJUnit4::class)
class AvisEphemereInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @Test
    fun lAvisParaitPuisSEnVa() {
        val avis = AvisDuGeste()
        ecran.setContent { ThemeCoproFirst { AvisEphemere(avis) { Text("La page") } } }
        ecran.onNodeWithTag(REPERE_AVIS).assertDoesNotExist()

        ecran.runOnIdle { avis.dire("Accès enregistré") }
        ecran.onNodeWithText("Accès enregistré").assertIsDisplayed()

        // Remplacé avant la fin : le suivant reste, seul.
        ecran.mainClock.advanceTimeBy(AvisDuSite.DUREE_MS / 2)
        ecran.runOnIdle { avis.dire("Demande envoyée", TonAvis.Info) }
        ecran.mainClock.advanceTimeBy(AvisDuSite.DUREE_MS / 2 + 500)
        ecran.onNodeWithText("Demande envoyée").assertIsDisplayed()
        ecran.onNodeWithText("Accès enregistré").assertDoesNotExist()

        ecran.mainClock.advanceTimeBy(AvisDuSite.DUREE_MS)
        ecran.waitUntil(timeoutMillis = AvisDuSite.DUREE_MS + 5_000) {
            ecran.onAllNodesWithTag(REPERE_AVIS).fetchSemanticsNodes().isEmpty()
        }
        ecran.onNodeWithText("La page").assertIsDisplayed()
    }

    /** #685 : mesuré sur ce qui s'AFFICHE, le texte se détache du fond de la bulle, en clair et en sombre, erreur comprise. */
    @Test
    fun lAvisSeLitEnClairEtEnSombre() {
        val avis = AvisDuGeste()
        var sombre by mutableStateOf(false)
        ecran.setContent { ThemeCoproFirst(sombre = sombre) { AvisEphemere(avis, Modifier.fillMaxSize()) {} } }
        listOf(false, true).forEach { theme ->
            TonAvis.entries.forEach { ton ->
                val phrase = "Avis $ton, sombre : $theme"
                ecran.runOnIdle {
                    sombre = theme
                    avis.dire(phrase, ton)
                }
                ecran.mainClock.advanceTimeBy(600)
                val image = ecran.onNodeWithText(phrase, useUnmergedTree = true).captureToImage().toPixelMap()
                val pixels = (0 until image.height).flatMap { y -> (0 until image.width).map { x -> image[x, y] } }
                val mesure = contraste(pixels.maxBy { it.luminance() }, pixels.minBy { it.luminance() })
                assertTrue("$phrase : $mesure", mesure >= CONTRASTE_DU_TEXTE)
            }
        }
    }
}
