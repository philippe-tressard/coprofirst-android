// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.texte

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** #633 : le gras d'une phrase se pose par l'outil commun, jamais par un assemblage de ressources. */
class PhraseEnGrasTest {
    @Test
    fun laValeurInsereeSeMontreEnGrasEtLeResteNon() {
        val texte = phraseEnGras("Les réponses sont un avis indicatif : seuls les actes font foi.", "avis indicatif")
        assertEquals("Les réponses sont un avis indicatif : seuls les actes font foi.", texte.text)
        val gras = texte.spanStyles.single()
        assertEquals(FontWeight.Bold, gras.item.fontWeight)
        assertEquals("avis indicatif", texte.text.substring(gras.start, gras.end))
    }

    @Test
    fun uneValeurVideOuAbsenteLaissePhraseTelleQuelle() {
        assertTrue(phraseEnGras("Une phrase.", "").spanStyles.isEmpty())
        assertTrue(phraseEnGras("Une phrase.", "absente").spanStyles.isEmpty())
    }

    @Test
    fun leLibelleEstEnGrasEtLaValeurServieNon() {
        val texte = libelleEnGras("Ce qui a manqué —\u00A0", "le parking")
        assertEquals("Ce qui a manqué —\u00A0le parking", texte.text)
        val gras = texte.spanStyles.single()
        assertEquals(0 to "Ce qui a manqué —\u00A0".length, gras.start to gras.end)
        assertEquals(FontWeight.Bold, gras.item.fontWeight)
    }
}
