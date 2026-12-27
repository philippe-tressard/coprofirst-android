// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
 * #714 (coprofirst#4056) : la carte repliée d'un dossier dit qui a la main, et nomme le prestataire quand
 * le dossier est chez lui — dans Dossiers comme au Fil. La carte qu'on vient de déplacer dit son
 * état, d'ici la prochaine lecture. Tout est inventé.
 */
@RunWith(AndroidJUnit4::class)
class MainDuDossierInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private fun dossiers(vararg mains: MainDuDossier?) = ecran.setContent {
        ThemeCoproFirst {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                mains.forEachIndexed { i, m -> CarteAffaire(affaire(m), archive = false, ouvrir = {}, modifier = Modifier.testTag("dossier.$i")) }
            }
        }
    }

    private fun dossier(i: Int) = ecran.onNodeWithTag("dossier.$i")

    @Test
    fun laCarteDUnDossierDitQuiALaMainAuLieuDeLEtat() {
        dossiers(MainDuDossier("Syndic", "en_cours"), MainDuDossier("Prestataire", "chez_prestataire", "Ascenseurs du Parc"))
        dossier(0).assert(hasText("Syndic")).assert(!hasText(ETAT)).assert(hasContentDescription("Statut : Syndic", substring = true))
        dossier(1).assert(hasText("Prestataire")).assert(hasText("Ascenseurs du Parc"))
            .assert(hasContentDescription("Statut : Prestataire, Ascenseurs du Parc", substring = true))
    }

    @Test
    fun uneCarteDeplaceeDitSonEtatDIciLaProchaineLecture() {
        dossiers(null)
        dossier(0).assert(hasText(ETAT)).assert(hasContentDescription(ETAT, substring = true)).assert(!hasText("Syndic"))
    }

    @Test
    fun unDossierFusionneLeDitEtUneActualiteSansSuiviSeTait() {
        dossiers(MainDuDossier("Prestataire", "chez_prestataire", "Ascenseurs du Parc", fusionnee = true), MainDuDossier("", "publie"))
        dossier(0).assert(hasText("Fusionné")).assert(!hasText("Prestataire")).assert(!hasText("Ascenseurs du Parc"))
        dossier(1).assert(!hasText(ETAT)).assert(!hasContentDescription("Statut", substring = true))
    }

    @Test
    fun laCarteDuFilLeDitAussi() {
        val elements = listOf(element(1, MainDuDossier("Prestataire", "chez_prestataire", "Ascenseurs du Parc")), element(2, null))
        ecran.setContent { ThemeCoproFirst { Column { elements.forEach { CarteDuFil(it, session = null) } } } }
        val (servie, muette) = elements.map { ecran.onNodeWithTag(repereCarte(it)) }
        servie.assert(hasContentDescription("Statut : Prestataire, Ascenseurs du Parc", substring = true))
        muette.assert(hasContentDescription(TITRE, substring = true)).assert(!hasContentDescription("Statut", substring = true))
    }

    private companion object {
        const val TITRE = "Fuite au local vélos"
        const val ETAT = "Chez le syndic"
        val QUAND: Instant = Instant.parse("2026-12-20T09:00:00Z")

        fun affaire(main: MainDuDossier?) = Affaire(
            id = 7, numero = "#7", titre = TITRE, apercu = "<p>Sous l'escalier.</p>", creeLe = QUAND,
            statut = "en_cours", statutLibelle = ETAT, categorie = "panne", categorieLibelle = "Panne", main = main,
        )

        fun element(id: Int, main: MainDuDossier?) = ElementDuFil(
            id = "ticket_mis_a_jour:$id", type = "ticket_mis_a_jour", date = QUAND, titre = TITRE, detail = null,
            cible = CibleDuFil.Affaire(id), meta = MetaDuFil(ticketId = id, natures = listOf("activite"), main = main),
        )
    }
}
