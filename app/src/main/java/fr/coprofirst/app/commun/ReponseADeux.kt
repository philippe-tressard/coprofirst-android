// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Deux réponses opposées, sans réponse d'avance (`null`) : ni l'une ni l'autre, ce qu'un interrupteur ne sait pas dire —
 * « Oui » ou « Non » (la fiche d'arrivée), « Garder » ou « Retirer » (la revue des moyens d'entrer, #758). La question et son
 * groupe (`selectableGroup`) restent à l'appelant.
 */
@Composable
fun ReponseADeux(
    @StringRes oui: Int,
    @StringRes non: Int,
    reponse: Boolean?,
    repere: (Boolean) -> String,
    modifier: Modifier = Modifier,
    repondre: (Boolean) -> Unit,
) {
    FlowCapsules(modifier, espace = 8.dp) {
        listOf(true to oui, false to non).forEach { (valeur, mot) ->
            Pastille(stringResource(mot), reponse == valeur, Modifier.testTag(repere(valeur)), role = Role.RadioButton) { repondre(valeur) }
        }
    }
}
