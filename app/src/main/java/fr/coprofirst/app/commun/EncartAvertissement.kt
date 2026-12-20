// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.charte.Mise

/**
 * Un encart d'avertissement (`EncartAvertissement.svelte` du site) : toute la largeur, sur le fond
 * et le filet `warning` de la charte, le contenu en colonne. Le texte y prend `warningTexte` ; le
 * `modifier` porte ce que l'écran y ajoute (fusion pour le lecteur d'écran, repère).
 */
@Composable
fun EncartAvertissement(modifier: Modifier = Modifier, contenu: @Composable ColumnScope.() -> Unit) {
    val couleurs = LocalCouleurs.current
    val forme = RoundedCornerShape(Mise.rayon)
    Column(
        modifier.fillMaxWidth().background(couleurs.warningFond, forme).border(1.dp, couleurs.warningBordure, forme).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = contenu,
    )
}
