// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.toucherTag

/** La liste des baux est pliée (coprofirst#4364) : ouvre la section d'une personne (à son premier bail), puis le bloc d'un de ses lots. */
fun ComposeTestRule.ouvrirLeBail(premier: Int, lot: Int = premier) {
    deplier(ReperesMonLot.personneDuBail(premier))
    deplier(ReperesMonLot.lotDuBail(lot))
}

/** Déplie un bloc s'il est replié — un second toucher le refermerait. */
fun ComposeTestRule.deplier(repere: String) {
    attendreTag(repere)
    if (onAllNodes(hasTestTag(repere) and replie()).fetchSemanticsNodes().isNotEmpty()) toucherTag(repere)
}

/** « Replié » ou « Déplié », tel que l'en-tête d'un bloc le dit au lecteur d'écran (`EnTeteDepliable`). */
fun replie(): SemanticsMatcher = etat(R.string.commun_replie)

fun depliee(): SemanticsMatcher = etat(R.string.commun_deplie)

private fun etat(texte: Int) = SemanticsMatcher.expectValue(
    SemanticsProperties.StateDescription,
    InstrumentationRegistry.getInstrumentation().targetContext.getString(texte),
)
