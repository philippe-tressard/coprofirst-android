// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs

/**
 * Les mots de quelqu'un, pas ceux de l'app : un filet à gauche les met à part, leurs retours à la ligne gardés — une
 * réponse libre d'un sondage, le commentaire laissé sur un bail (#716).
 */
@Composable
fun MotsCites(texte: String, style: TextStyle = MaterialTheme.typography.bodyMedium, couleur: Color = LocalCouleurs.current.text) {
    Row(Modifier.height(IntrinsicSize.Min).padding(start = 2.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(CircleShape).background(LocalCouleurs.current.border))
        Text(texte, style = style, color = couleur)
    }
}
