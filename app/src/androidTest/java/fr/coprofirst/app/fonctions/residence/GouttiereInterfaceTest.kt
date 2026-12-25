// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.residence

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.lignesDuTexteEntier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La date d'une gouttière tient sur une ligne, l'année sur deux chiffres (coprofirst#4088, #719). Jugée sur un seul mois,
 * une taille passe en octobre et déborde en septembre : les douze mois, au jour à deux chiffres, dans les deux langues —
 * comme `e2e/gouttiere-nature` du site — et jusqu'au plus grand texte d'Android.
 */
@RunWith(AndroidJUnit4::class)
class GouttiereInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private val dates = (1..12).map { requireNotNull(FormatsDuSite.lire("2026-%02d-28".format(it))) }

    @After
    fun remettreLeFrancais() {
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
    }

    @Test
    fun lesDouzeMoisTiennentSurUneLigneEnFrancais() {
        assertEquals("28 sept. 26", FormatsDuSite.dateCompacte(dates[8]))
        jugerLesDouzeMois()
        ecran.onNode(hasContentDescription("28 sept. 2026")).assertExists("la date entière, au lecteur d'écran")
    }

    @Test
    fun lesDouzeMoisTiennentSurUneLigneEnAnglais() {
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        jugerLesDouzeMois()
        ecran.onNode(hasContentDescription("28 Dec 2026")).assertExists("la date entière, au lecteur d'écran")
    }

    private fun jugerLesDouzeMois() {
        var echelle by mutableFloatStateOf(1f)
        var largeurs = emptyMap<String, Int>()
        ecran.setContent {
            val densite = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(densite.density, fontScale = echelle)) {
                ThemeCoproFirst {
                    val mesure = rememberTextMeasurer()
                    val style = MaterialTheme.typography.labelSmall
                    largeurs = dates.map(FormatsDuSite::dateCompacte).associateWith { mesure.measure(it, style).size.width }
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        dates.forEachIndexed { mois, date -> Box(Modifier.testTag("mois.$mois")) { Gouttiere(Nature.Contrat, date) } }
                    }
                }
            }
        }
        for (taille in listOf(1f, 1.3f, 2f)) {
            ecran.runOnIdle { echelle = taille }
            ecran.waitForIdle()
            dates.forEachIndexed { mois, date ->
                val texte = FormatsDuSite.dateCompacte(date)
                assertEquals("« $texte », texte ×$taille", 1, ecran.onNode(hasText(texte), useUnmergedTree = true).lignesDuTexteEntier(texte, "texte ×$taille"))
                // Jusqu'à ×1,3, la date garde sa taille : la colonne la contient sans la réduire.
                val colonne = ecran.onNodeWithTag("mois.$mois").fetchSemanticsNode().size.width
                if (taille <= 1.3f) assertTrue("« $texte », ×$taille : ${largeurs[texte]} px pour $colonne", largeurs.getValue(texte) <= colonne)
            }
        }
    }
}
