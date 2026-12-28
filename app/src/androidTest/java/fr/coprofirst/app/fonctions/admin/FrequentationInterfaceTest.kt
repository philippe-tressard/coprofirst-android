// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.admin

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.api.modeles.IndicateursTelemetrie
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.formats.FormatsDuSite
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #766 (coprofirst#4263) : en Année et en Total, les utilisateurs d'une page sont un cumul et se disent ainsi ; en Jour et en
 * Mois, des personnes, comme avant. Un mois sans nombre d'utilisateurs dit ses vues, et rien de plus.
 */
@RunWith(AndroidJUnit4::class)
class FrequentationInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @After
    fun remettre() {
        // La suite partage le processus : un anglais resté ici parlerait dans les tests suivants.
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
    }

    private fun ouvrir(portee: PorteeTelemetrie, langue: String = LangueDeLInterface.FRANCAIS) {
        val tableau = TableauTelemetrie(
            kpi = IndicateursTelemetrie(vues = 7820, pages = 1),
            graphe = listOf(TableauTelemetrie.Baton("2026-04", 3120, null), TableauTelemetrie.Baton("2026-10", 4700, 9)),
            titreGraphe = "Vues par mois (12 mois)",
            pages = listOf(TableauTelemetrie.PageVue("/tableau-de-bord", 58, 21)),
            utilisateurs = emptyList(),
            filtre = TableauTelemetrie.FiltreGestionnaire(propose = false, gestionnaireDesigne = true, sansApplique = false, nonDistingueJusquAu = null),
        )
        val parlant = LangueAppliquee.envelopper(InstrumentationRegistry.getInstrumentation().targetContext, langue)
        ecran.setContent {
            CompositionLocalProvider(LocalContext provides parlant) {
                ThemeCoproFirst { TableauDeFrequentation(tableau, portee, Modifier.verticalScroll(rememberScrollState())) }
            }
        }
    }

    private fun neDitPas(texte: String) = ecran.attendreDisparition(hasText(texte, substring = true))

    private fun ditLeCumul(portee: PorteeTelemetrie) {
        ouvrir(portee)
        ecran.attendreTexte("58 vues ·\u00A0Utilisateurs cumulés : 21")
        ecran.amener(hasText(AIDE))
        neDitPas("uniques")
    }

    @Test
    fun lAnneeDitUnCumul() = ditLeCumul(PorteeTelemetrie.Annee)

    @Test
    fun leTotalDitUnCumul() = ditLeCumul(PorteeTelemetrie.Total)

    @Test
    fun lAnneeDitUnCumulEnAnglais() {
        ouvrir(PorteeTelemetrie.Annee, LangueDeLInterface.ANGLAIS)
        ecran.attendreTexte("58 views ·\u00A0Cumulative users: 21")
        ecran.amener(hasText(AIDE_EN))
    }

    private fun ditDesPersonnes(portee: PorteeTelemetrie) {
        ouvrir(portee)
        ecran.attendreTexte("58 vues ·\u00A021 uniques")
        neDitPas("cumulés")
    }

    @Test
    fun leJourDitDesPersonnes() = ditDesPersonnes(PorteeTelemetrie.Jour)

    @Test
    fun leMoisDitDesPersonnes() = ditDesPersonnes(PorteeTelemetrie.Mois)

    @Test
    fun unMoisSansPersonnesNeDitQueSesVues() {
        ouvrir(PorteeTelemetrie.Annee)
        ecran.amener(hasContentDescription("avril 2026 : ${FormatsDuSite.nombre(3120)} vues"))
        ecran.amener(hasContentDescription("octobre 2026 : ${FormatsDuSite.nombre(4700)} vues, 9 uniques"))
    }

    private companion object {
        const val AIDE =
            "Une personne compte une fois par jour où elle a ouvert la page, et ces jours s’additionnent : venue dix jours, elle compte pour dix."
        const val AIDE_EN =
            "A person counts once for each day they opened the page, and those days add up: someone who came on ten days counts as ten."
    }
}
