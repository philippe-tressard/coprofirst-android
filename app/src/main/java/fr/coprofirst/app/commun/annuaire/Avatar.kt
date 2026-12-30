// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.annuaire

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.pieces.PhotoProtegee
import fr.coprofirst.app.session.SessionOuverte

/**
 * La photo ronde d'une personne, ou ses initiales — l'annuaire, son propre profil (#798). Quand la photo
 * change, la nouvelle paraît en fondu sur l'ancienne ; sans animation si l'appareil les coupe (Compose suit
 * son réglage). `modifier` se pose DANS le rond : un toucher y garde sa forme. Les initiales ne se lisent
 * pas à voix haute : l'appelant dit la personne.
 */
@Composable
fun Avatar(photo: String?, initiales: String, session: SessionOuverte?, modifier: Modifier = Modifier, cote: Dp = Mise.avatar) {
    val couleurs = LocalCouleurs.current
    Box(Modifier.size(cote).clip(CircleShape).background(couleurs.primaryLight).then(modifier)) {
        Crossfade(targetState = photo.takeIf { session != null }, animationSpec = tween(DUREE_FONDU_MS), label = "avatar") { montree ->
            if (montree != null && session != null) {
                PhotoProtegee(montree, session, Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        initiales,
                        style = if (cote > Mise.avatar) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                        color = couleurs.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}

private const val DUREE_FONDU_MS = 200
