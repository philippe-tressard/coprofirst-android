// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.view.View
import android.view.WindowInsets
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Le geste commun lui-même (#119) : il amène l'élément à l'écran, où qu'il soit, avant de le toucher. */
@RunWith(AndroidJUnit4::class)
class GestesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    /**
     * Une pastille au bout d'une rangée horizontale, elle-même sous le pli d'une page verticale
     * (le A5 de la nouvelle annonce du hall, #112) : la page défile jusqu'à la rangée, puis la
     * rangée jusqu'à la pastille — `performScrollTo` seul ne faisait que la rangée.
     */
    @Test
    fun unePastilleDUneRangeeSousLePliSeTouche() {
        var touchee = -1
        ecran.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(3000.dp))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    repeat(30) { i ->
                        Text("Pastille $i", Modifier.padding(16.dp).testTag("pastille.$i").clickable { touchee = i })
                    }
                }
            }
        }
        ecran.toucherTag("pastille.29")
        ecran.waitForIdle()
        assertEquals(29, touchee)
    }

    /**
     * #255 : juste après une frappe, le bouton du pied de page est sous le clavier, et la page
     * rétrécie par lui (`imePadding`). Le geste ferme le clavier tel que L'APP le voit (son encart
     * `ime`), et pas seulement quand l'accessibilité liste sa fenêtre : au moment du toucher,
     * l'encart est nul.
     */
    @Test
    fun leBoutonSousLeClavierSeToucheClavierFerme() {
        var encartAuToucher = -1
        lateinit var vue: View
        ecran.setContent {
            vue = LocalView.current
            var texte by remember { mutableStateOf("") }
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
                TextField(texte, { texte = it }, Modifier.testTag("champ"))
                Spacer(Modifier.height(900.dp))
                Text(
                    "Envoyer",
                    Modifier.padding(16.dp).testTag("envoyer").clickable {
                        encartAuToucher = vue.rootWindowInsets.getInsets(WindowInsets.Type.ime()).bottom
                    },
                )
            }
        }
        ecran.onNodeWithTag("champ").performTextInput("Interphone muet")
        // Le clavier est ouvert pour l'app (son encart), comme à la CI au moment de l'échec. Il se
        // redemande tant qu'il ne l'est pas : une demande faite avant que la fenêtre ait le focus
        // est ignorée, et le clavier ne venait jamais (#403, deux fois à la CI le 26/11/2026).
        ecran.attendreQue("le clavier ouvert pour l'app", contexte = { "focus de la fenêtre : ${vue.hasWindowFocus()}" }) {
            val ouvert = vue.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
            if (!ouvert) vue.post { vue.windowInsetsController?.show(WindowInsets.Type.ime()) }
            ouvert
        }
        ecran.toucherTag("envoyer")
        ecran.waitForIdle()
        assertEquals("touché clavier fermé", 0, encartAuToucher)
    }

    /**
     * #426 : un champ qui garde le focus ROUVRE le clavier après que le geste l'a fermé, et le
     * clavier arrive alors que le geste attend le bouton immobile. La page rétrécit (`imePadding`)
     * et le bouton repasse sous lui : à la CI tablette, « non affiché », clavier ouvert (736 px),
     * sans que le geste l'ait revu (trois fois le 28/11/2026). Le geste fermait le clavier deux
     * fois (avant de chercher, avant de toucher) et ne le relisait plus ensuite.
     *
     * Ici, sans dépendre de la vitesse du poste : après chacune de ses deux premières fermetures,
     * le clavier se rouvre 600 ms plus tard (au-delà des trois lectures « fermé » du geste), et le
     * bouton bouge de la fermeture jusqu'au clavier rouvert — le geste, qui attend un bouton
     * immobile, ne peut pas toucher avant. Il doit relire le clavier, le refermer, et toucher.
     */
    @Test
    fun leClavierRouvertApresLaFermetureSeRefermeAvantLeToucher() {
        var touche = false
        var encartAuToucher = -1
        var reouvertures = 0
        lateinit var vue: View
        ecran.setContent {
            vue = LocalView.current
            var texte by remember { mutableStateOf("") }
            var bouge by remember { mutableIntStateOf(0) }
            DisposableEffect(Unit) {
                // En temps réel, sur le fil de la vue (pas l'horloge des tests), toutes les 25 ms.
                val debut = System.nanoTime()
                var etaitOuvert = false
                var rouvrirA = -1L
                var demande = false
                val sonde = object : Runnable {
                    override fun run() {
                        val maintenant = System.nanoTime()
                        val ouvert = vue.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
                        if (etaitOuvert && !ouvert && reouvertures < 2) {
                            reouvertures++
                            rouvrirA = maintenant + 600_000_000
                        }
                        if (rouvrirA > 0) {
                            bouge = (bouge + 1) % 40
                            if (!demande && maintenant >= rouvrirA) {
                                demande = true
                                vue.windowInsetsController?.show(WindowInsets.Type.ime())
                            }
                            if (demande && ouvert) {
                                rouvrirA = -1L
                                demande = false
                            }
                        }
                        etaitOuvert = ouvert
                        if (maintenant - debut < 30_000_000_000) vue.postDelayed(this, 25)
                    }
                }
                vue.post(sonde)
                onDispose { vue.removeCallbacks(sonde) }
            }
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
                TextField(texte, { texte = it }, Modifier.testTag("champ"))
                Spacer(Modifier.height(900.dp + bouge.dp))
                Text(
                    "Envoyer",
                    Modifier.padding(16.dp).testTag("envoyer").clickable {
                        touche = true
                        encartAuToucher = vue.rootWindowInsets.getInsets(WindowInsets.Type.ime()).bottom
                    },
                )
            }
        }
        ecran.onNodeWithTag("champ").performTextInput("Interphone muet")
        ecran.attendreQue("le clavier ouvert pour l'app") {
            val ouvert = vue.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
            if (!ouvert) vue.post { vue.windowInsetsController?.show(WindowInsets.Type.ime()) }
            ouvert
        }
        ecran.toucherTag("envoyer")
        ecran.waitForIdle()
        // Sans ce constat, le test passerait sans avoir rien éprouvé.
        assertEquals("le clavier s'est rouvert après chacune des deux fermetures", 2, reouvertures)
        assertTrue("le bouton n'a pas été touché", touche)
        assertEquals("touché clavier fermé", 0, encartAuToucher)
    }
}
