// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import fr.coprofirst.app.charte.Palettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** #685 : l'avis d'un geste se lit dans chaque palette, clair et sombre, quel que soit son ton. */
class TeintesDeLAvisTest {
    @Test
    fun chaqueTonSeLitDansChaqueThemeDeChaquePalette() {
        Palettes.parCode.forEach { (code, palette) ->
            listOf("clair" to palette.clair, "sombre" to palette.sombre).forEach { (theme, couleurs) ->
                TonAvis.entries.forEach { ton ->
                    val teintes = teintesDeLAvis(ton, couleurs)
                    val mesure = contraste(teintes.texte, teintes.fond)
                    assertTrue("$code $theme $ton : $mesure", mesure >= CONTRASTE_DU_TEXTE)
                    assertEquals("$code $theme $ton : la page transparaîtrait", 1f, teintes.fond.alpha)
                }
            }
        }
    }

    /** La mesure elle-même : elle refuse la paire d'avant, claire sur clair en sombre. */
    @Test
    fun laMesureRefuseLaPaireDAvant() {
        val sombre = Palettes.pour(null).sombre
        assertTrue(contraste(sombre.textInverse, sombre.text) < 1.5f)
    }
}
