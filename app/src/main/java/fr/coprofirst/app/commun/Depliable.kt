// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise

/**
 * L'en-tête d'un bloc replié : son contenu, puis le chevron qui dit s'il est ouvert ; un toucher
 * bascule, et le lecteur d'écran dit ce qu'il fera (`action`) et l'état, « Déplié » ou « Replié ».
 * Le contenu replié se montre sous l'en-tête, dans un `AnimatedVisibility(ouvert)` : la FAQ, les
 * archives de la Communauté, l'inventaire d'un bail, les écarts du parc.
 */
@Composable
fun EnTeteDepliable(
    ouvert: Boolean,
    action: String,
    basculer: () -> Unit,
    modifier: Modifier = Modifier,
    teinte: Color = LocalCouleurs.current.textMuted,
    contenu: @Composable RowScope.() -> Unit,
) {
    val etat = stringResource(if (ouvert) R.string.commun_deplie else R.string.commun_replie)
    Row(
        modifier.fillMaxWidth().heightIn(min = Mise.cible).cliquable(action, basculer).semantics { stateDescription = etat },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        contenu()
        Icon(if (ouvert) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = teinte)
    }
}
