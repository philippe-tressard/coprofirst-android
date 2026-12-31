// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.faq

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherDescription
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Des questions inventées, et le droit de rédiger SERVI (ou illisible). */
private class FaqSimulee(private val redige: Boolean?) : ServiceFaq {
    override suspend fun questions(): List<QuestionFaq> {
        delay(100)
        return listOf(
            QuestionFaq(1, "🏠 Vie en résidence", "Comment signaler une panne dans les parties communes ?", "<p>Créez un dossier.</p>"),
            QuestionFaq(2, "🏠 Vie en résidence", "Où déposer les encombrants ?", "<p>Au local du bâtiment B.</p><ul><li>Pas de gravats</li></ul>"),
        )
    }

    override suspend fun peutRediger() = redige ?: throw ErreurService.Introuvable
}

/** La FAQ, comme les tests d'interface de l'iOS (`testLaFAQEtLeProfilSOuvrent`). */
@RunWith(AndroidJUnit4::class)
class FaqInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    /** Les adresses que l'écran ouvre, au lieu du navigateur. */
    private val ouvertes = mutableListOf<String>()
    private val navigateur = object : UriHandler {
        override fun openUri(uri: String) {
            ouvertes += uri
        }
    }

    private fun liens(langue: String) = LiensFaq.depuis("/faq", residenceSimulee("https://residence.test"), langue)

    private fun ouvrir(redige: Boolean?, liens: () -> LiensFaq = { liens(LangueDeLInterface.FRANCAIS) }) = ecran.setContent {
        CompositionLocalProvider(LocalUriHandler provides navigateur) {
            ThemeCoproFirst { EcranFaq(FaqSimulee(redige), liens()) }
        }
    }

    private fun compte(tag: String) = ecran.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size

    @Test
    fun uneQuestionSeDeplieEtLaRedactionSeDitAQuiLePeut() {
        ouvrir(redige = true)
        ecran.attendreTag(ReperesFaq.question(2))
        ecran.toucherTag(ReperesFaq.question(2))
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasText("Pas de gravats", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        ecran.amenerTag(ReperesFaq.REDACTION).assertIsDisplayed()
    }

    /** #833 : la liste suit la frappe, dit combien elle en retient, et la croix la rend entière. */
    @Test
    fun laRechercheRetientLesQuestionsQuiPortentTousLesMots() {
        ouvrir(redige = false)
        ecran.attendreTag(ReperesFaq.question(1))
        ecran.amenerTag(ReperesFaq.RECHERCHE).performTextInput("batiment gravats")
        ecran.attendreTexte("1 question trouvée")
        ecran.attendreDisparitionTag(ReperesFaq.question(1))
        ecran.amenerTag(ReperesFaq.question(2)).assertIsDisplayed()
        ecran.amenerTag(ReperesFaq.RECHERCHE).performTextReplacement("girafe")
        ecran.attendreTexte("Aucune question ne correspond.")
        ecran.attendreDisparitionTag(ReperesFaq.question(2))
        ecran.toucherDescription("Effacer la recherche")
        ecran.amenerTag(ReperesFaq.question(1))
    }

    /** Un droit illisible vaut « non » : la FAQ se lit, sans l'indication de rédaction (#37). */
    @Test
    fun sansDroitServiLaRedactionNeSeDitPas() {
        ouvrir(redige = null)
        ecran.attendreTag(ReperesFaq.question(1))
        ecran.attendreTag(ReperesFaq.MANUEL)
        assertEquals(0, compte(ReperesFaq.REDACTION))
    }

    /**
     * #485, #471 : « Ouvrir le manuel » ouvre celui de la langue de l'interface, sans porte — le
     * plancher sert le manuel anglais ; une résidence qui ne dit pas son logiciel l'ouvre aussi.
     */
    @Test
    fun leManuelSOuvreDansLaLangueDeLInterface() {
        val cas = listOf(
            LangueDeLInterface.ANGLAIS to "https://residence.test/manuel-utilisateur.en.html",
            LangueDeLInterface.FRANCAIS to "https://residence.test/manuel-utilisateur.html",
        )
        var langue by mutableStateOf(cas.first().first)
        ouvrir(redige = false) { liens(langue) }
        ecran.attendreTag(ReperesFaq.MANUEL)
        cas.forEach { (l, attendue) ->
            langue = l
            ecran.waitForIdle()
            ecran.toucherTag(ReperesFaq.MANUEL)
            ecran.waitForIdle()
            assertEquals(l, attendue, ouvertes.last())
        }
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
