// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.charte.Couleurs
import fr.coprofirst.app.charte.Mise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** #787 : une rangée de pastilles s'efface au bord où il en reste, et ramène la retenue à l'écran. */
@RunWith(AndroidJUnit4::class)
class RangeeDefilanteInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private lateinit var couleurs: Couleurs
    private var retenue by mutableStateOf(0)
    private var largeur by mutableStateOf(300.dp)
    private var ailleurs by mutableStateOf(false)
    private var type by mutableStateOf<String?>(null)

    /** Des pastilles sans interstice au bord : ce que montre le bord est une pastille, ou son effacement. */
    private fun ouvrir(nombre: Int) {
        ecran.setContent {
            ThemeCoproFirst {
                couleurs = LocalCouleurs.current
                val pages = rememberSaveableStateHolder()
                if (!ailleurs) {
                    pages.SaveableStateProvider("liste") {
                        Box(Modifier.width(largeur).background(couleurs.bg)) {
                            RangeeDefilante(Modifier.testTag(RANGEE)) {
                                type?.let { Pastille(it, true, Modifier.testTag("type")) {} }
                                repeat(nombre) { i -> Pastille(LONG, i == retenue, Modifier.testTag("p$i")) { retenue = i } }
                            }
                        }
                    }
                }
            }
        }
        ecran.waitForIdle()
    }

    private fun bords(): Pair<Color, Color> {
        val image = ecran.onNodeWithTag(RANGEE).captureToImage().toPixelMap()
        return image[0, image.height / 2] to image[image.width - 1, image.height / 2]
    }

    @Test
    fun leBordSEffaceLaOuIlResteDesPastilles() {
        ouvrir(4)
        val (gauche, droite) = bords()
        assertNotEquals("au début, rien avant", couleurs.bg, gauche)
        assertEquals("il en reste à droite : le bord est au fond de la page", couleurs.bg, droite)

        ecran.onNodeWithTag(RANGEE).performTouchInput { repeat(3) { swipeLeft() } }
        ecran.waitForIdle()
        val (avant, bout) = bords()
        assertEquals("il en reste à gauche", couleurs.bg, avant)
        assertNotEquals("au bout, plus rien après", couleurs.bg, bout)
        ecran.onNodeWithTag(RANGEE).assertHeightIsEqualTo(Mise.cible)
    }

    @Test
    fun toutTientRienNeSEfface() {
        largeur = 1200.dp
        ouvrir(1)
        assertNotEquals(couleurs.bg, bords().first)
    }

    @Test
    fun laRetenueRevientALEcranEtSyLaisseDefiler() {
        ouvrir(6)
        ecran.onNodeWithTag("p5").assertIsNotDisplayed()
        ecran.runOnIdle { retenue = 5 }
        ecran.onNodeWithTag("p5").assertIsDisplayed()

        // Qui fait défiler la rangée la laisse où il veut.
        ecran.onNodeWithTag(RANGEE).performTouchInput { repeat(5) { swipeRight() } }
        ecran.onNodeWithTag("p5").assertIsNotDisplayed()
        ecran.onNodeWithTag("p0").assertIsDisplayed()

        // Au retour sur la page, elle revient.
        ecran.runOnIdle { ailleurs = true }
        ecran.waitForIdle()
        ecran.runOnIdle { ailleurs = false }
        ecran.onNodeWithTag("p5").assertIsDisplayed()

        // Et quand la rangée rétrécit (la colonne de fiche d'une tablette).
        ecran.runOnIdle { retenue = 1 }
        ecran.runOnIdle { largeur = 220.dp }
        ecran.onNodeWithTag("p1").assertIsDisplayed()
    }

    /** Le type et l'état d'un compte se retiennent dans la même rangée : choisir l'un ne la ramène pas à l'autre. */
    @Test
    fun deDeuxRetenuesLaDerniereChoisieSeMontre() {
        type = "Tous"
        retenue = 5
        ouvrir(6)
        ecran.onNodeWithTag("p5").assertIsDisplayed()

        ecran.onNodeWithTag(RANGEE).performTouchInput { repeat(6) { swipeRight() } }
        ecran.runOnIdle { type = "Copropriétaire" }
        ecran.onNodeWithTag("type").assertIsDisplayed()
        ecran.onNodeWithTag("p5").assertIsNotDisplayed()

        ecran.runOnIdle { retenue = 4 }
        ecran.onNodeWithTag("p4").assertIsDisplayed()
    }

    private companion object {
        const val RANGEE = "rangee"
        const val LONG = "Une pastille au libellé long"
    }
}
