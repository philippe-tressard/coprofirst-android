// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** #752 : « Vos droits (RGPD) » dit, au mot près, ce que dit le site v4.57.0 (`DroitsRgpd.svelte`, `TelemetrieRGPD.svelte`). */
@RunWith(AndroidJUnit4::class)
class DroitsInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @After
    fun remettre() {
        // La suite partage le processus : un anglais resté ici parlerait dans les tests suivants.
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
    }

    private fun ouvrir(langue: String) {
        val compte = Serializer.kotlinxSerializationJson.decodeFromString<UserRead>(FixturesProfil.MOI)
        val service = ServiceProfilApi(SessionOuverte(residenceSimulee(), SessionsParHote()))
        val parlant = LangueAppliquee.envelopper(InstrumentationRegistry.getInstrumentation().targetContext, langue)
        ecran.setContent {
            CompositionLocalProvider(LocalContext provides parlant) {
                ThemeCoproFirst { Column(Modifier.verticalScroll(rememberScrollState())) { SectionDroits(compte, residenceSimulee(), service) {} } }
            }
        }
    }

    private fun ditEnEntier(texte: String) {
        ecran.attendreTexte(texte)
        assertEquals(texte, ecran.onNode(hasText(texte)).fetchSemanticsNode().config[SemanticsProperties.Text].single().text)
    }

    @Test
    fun enFrancais() {
        ouvrir(LangueDeLInterface.FRANCAIS)
        listOf(DROITS, NOTE).forEach(::ditEnEntier)
        ecran.attendreDisparition(hasText("Cette traduction de courtoisie est donnée pour information : la version française fait foi."))
    }

    /** La traduction acceptée (coprofirst#4203), suivie de l'avis qu'elle ne fait pas foi. */
    @Test
    fun enAnglais() {
        ouvrir(LangueDeLInterface.ANGLAIS)
        listOf(DROITS_EN, TRADUCTION, NOTE_EN).forEach(::ditEnEntier)
        ecran.attendreDisparition(hasText(DROITS))
    }

    private companion object {
        const val DROITS =
            "Conformément au RGPD, vous pouvez exercer vos droits d'accès, de rectification, d'effacement, de limitation et " +
            "d'opposition, et votre droit à la portabilité des données traitées avec votre consentement, en écrivant au " +
            "responsable du traitement à l'adresse indiquée dans la politique de confidentialité. Votre accord pour publier un " +
            "avis se retire à tout moment depuis l'onglet Avis. En cas de litige, vous pouvez saisir la CNIL."
        const val DROITS_EN =
            "Under the GDPR, you can exercise your rights of access, rectification, erasure, restriction and objection, and your " +
            "right to the portability of the data processed with your consent, by writing to the data controller at the address " +
            "given in the privacy policy. You can withdraw your consent to the publication of a review at any time from the " +
            "Feedback tab. In the event of a dispute, you can lodge a complaint with the CNIL (the French data protection " +
            "authority)."
        const val TRADUCTION =
            "This courtesy translation is provided for information only: the French version is the authoritative one."
        const val NOTE =
            "Les pages et les onglets que vous ouvrez sont rattachés à votre compte : l'administration du site voit quels écrans " +
            "servent, qui utilise le site et quels comptes ne viennent plus. Les erreurs, les durées d'affichage et les " +
            "formulaires ouverts ou envoyés sont comptés sans lien avec votre compte. Ces statistiques ne contiennent aucune " +
            "donnée personnelle sensible et ne sont jamais partagées avec des tiers. Votre refus arrête toute la collecte tant que " +
            "vous êtes connecté ; pour effacer ce qui est déjà rattaché à votre compte, utilisez le bouton ci-dessous."
        const val NOTE_EN =
            "The pages and tabs you open are linked to your account: the site's administration sees which screens are used, who " +
            "uses the site and which accounts no longer visit. Errors, display times and forms opened or sent are counted without " +
            "being linked to your account. These statistics contain no sensitive personal data and are never shared with third " +
            "parties. Refusing stops all collection while you are signed in; to erase what is already linked to your account, use " +
            "the button below."
    }
}
