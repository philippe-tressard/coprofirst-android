// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.charte.Mise

/**
 * Le liseré rouge d'une urgence, peint sur le bord gauche de la carte quand `montre`. Double au Fil
 * et dans la liste des dossiers ; la carte du Kanban garde `Mise.lisere`, comme le site et l'iOS.
 */
@Composable
internal fun Modifier.lisereUrgence(montre: Boolean, largeur: Dp = Mise.lisereUrgence): Modifier {
    val rouge = LocalCouleurs.current.danger
    return drawWithContent {
        drawContent()
        if (montre) drawRect(rouge, size = Size(largeur.toPx(), size.height))
    }
}

/** Le retrait que le contenu d'une carte laisse à son liseré. */
internal fun retraitUrgence(montre: Boolean, largeur: Dp = Mise.lisereUrgence): Dp = if (montre) largeur else 0.dp
