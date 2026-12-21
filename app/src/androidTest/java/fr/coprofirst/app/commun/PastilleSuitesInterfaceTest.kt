// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.fil.CarteDuFil
import fr.coprofirst.app.commun.fil.CibleDuFil
import fr.coprofirst.app.commun.fil.ElementDuFil
import fr.coprofirst.app.commun.fil.MetaDuFil
import fr.coprofirst.app.commun.fil.repereCarte
import fr.coprofirst.app.fonctions.affaires.Affaire
import fr.coprofirst.app.fonctions.affaires.CarteAffaire
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * coprofirst#3853 (arbitrage n° 95 du site, maquette B « Gouttière ») : le nombre de suites d'un
 * dossier se lit sur sa carte repliée, au Fil comme dans Dossiers — « 1 suite », « 12 suites », et
 * rien à zéro. La carte du fil se dit en une phrase (`TextesFil.carte`), celle d'un dossier aussi
 * (`CarteAffaire`) : le nombre y entre. Tout est inventé.
 */
@RunWith(AndroidJUnit4::class)
class PastilleSuitesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @Test
    fun laCarteDuFilDitSesSuites() {
        val elements = NOMBRES.map(::element)
        ecran.setContent { ThemeCoproFirst { Column { elements.forEach { CarteDuFil(it, session = null) } } } }
        val (zero, une, douze) = elements.map { ecran.onNodeWithTag(repereCarte(it)) }
        zero.assert(hasContentDescription(TITRE, substring = true)).assert(!hasContentDescription("suite", substring = true))
        une.assert(hasContentDescription("1 suite", substring = true)).assert(!hasContentDescription("suites", substring = true))
        douze.assert(hasContentDescription("12 suites", substring = true))
    }

    @Test
    fun laCarteDUnDossierMontreSesSuites() {
        ecran.setContent {
            ThemeCoproFirst {
                Column { NOMBRES.forEach { CarteAffaire(affaire(it), archive = false, ouvrir = {}, modifier = Modifier.testTag("dossier.$it")) } }
            }
        }
        val (zero, une, douze) = NOMBRES.map { ecran.onNodeWithTag("dossier.$it") }
        zero.assert(hasContentDescription(TITRE, substring = true))
            .assert(!hasText("suite", substring = true)).assert(!hasContentDescription("suite", substring = true))
        une.assert(hasText("1 suite", substring = true)).assert(hasContentDescription("1 suite", substring = true))
            .assert(!hasText("suites", substring = true))
        douze.assert(hasText("12 suites", substring = true)).assert(hasContentDescription("12 suites", substring = true))
    }

    private companion object {
        val NOMBRES = listOf(0, 1, 12)
        const val TITRE = "Fuite au local vélos"
        val QUAND: Instant = Instant.parse("2026-12-20T09:00:00Z")

        fun element(suites: Int) = ElementDuFil(
            id = "ticket_mis_a_jour:$suites", type = "ticket_mis_a_jour", date = QUAND, titre = TITRE, detail = null,
            cible = CibleDuFil.Affaire(suites), meta = MetaDuFil(ticketId = suites, natures = listOf("activite"), suites = suites),
        )

        fun affaire(suites: Int) = Affaire(
            id = suites + 1, numero = "#${suites + 1}", titre = TITRE, apercu = "<p>Sous l'escalier.</p>", creeLe = QUAND,
            statut = "ouvert", statutLibelle = "Ouvert", categorie = "panne", categorieLibelle = "Panne", suites = suites,
        )
    }
}
