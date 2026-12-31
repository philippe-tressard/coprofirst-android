// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.session.ErreurService

/** La largeur, en cadratins, que la phrase et sa pastille gardent à côté de « Réessayer ». */
private const val CADRATINS = 10

/** La phrase d'une erreur : celle du serveur s'il en a donné une, sinon celle de l'app. */
@Composable
fun ErreurService.phrase(): String = (this as? ErreurService.Refus)?.phraseServie ?: stringResource(phraseRes)

/** La même, hors composition — l'avis d'un geste échoué (`avis.dire(e.phrase(ressources), TonAvis.Erreur)`). */
fun ErreurService.phrase(ressources: Resources): String = (this as? ErreurService.Refus)?.phraseServie ?: ressources.getString(phraseRes)

/**
 * Une erreur dite en une phrase, avec, au besoin, de quoi réessayer — comme l'iOS
 * (`MessageErreur`) : la phrase de l'erreur (celle du serveur s'il en a donné une).
 */
@Composable
fun MessageErreur(erreur: ErreurService, modifier: Modifier = Modifier, reessayer: (() -> Unit)? = null) =
    MessageErreur(erreur.phrase(), modifier, reessayer = reessayer)

/**
 * Une phrase composée par l'écran (`MessageErreur(texte:)` de l'iOS) — « 500 notifications
 * sur 1200 ont été supprimées ; les 700 autres sont toujours là. », puis la raison : pastille
 * d'erreur sur `dangerFond`, annoncée au lecteur d'écran, « Réessayer » si `reessayer` — à côté de
 * la phrase tant qu'elle garde de quoi se lire, dessous sinon (grand texte, colonne étroite : #799).
 * `geste` : le nom du bouton, quand réessayer ne suffit pas (« Ouvrir les réglages », #818).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageErreur(texte: String, modifier: Modifier = Modifier, @StringRes geste: Int = R.string.reessayer, reessayer: (() -> Unit)? = null) {
    val couleurs = LocalCouleurs.current
    // En cadratins : à la taille du texte choisie, pas en points fixes.
    val lisible = with(LocalDensity.current) { MaterialTheme.typography.bodyMedium.fontSize.toDp() } * CADRATINS
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .background(couleurs.dangerFond, RoundedCornerShape(Mise.rayon))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).widthIn(min = lisible),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Error, contentDescription = null, tint = couleurs.danger)
            Text(texte, style = MaterialTheme.typography.bodyMedium, color = couleurs.text, modifier = Modifier.weight(1f))
        }
        if (reessayer != null) {
            TextButton(onClick = reessayer, modifier = Modifier.heightIn(min = Mise.cible)) {
                Text(stringResource(geste), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
