// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.fil

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Separateur

/**
 * Ce qui a fait trouver un dossier, dans sa carte (#835), comme le site (`ExtraitRecherche.svelte`) : « Trouvé dans une
 * suite », puis le passage, les mots cherchés surlignés — quand et de qui, pour une suite ou un message.
 */
@Composable
internal fun ExtraitTrouve(trouve: DossierTrouve) {
    val couleurs = LocalCouleurs.current
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        trouve.ou?.let {
            Text(
                stringResource(it.phrase),
                style = MaterialTheme.typography.labelSmall,
                color = couleurs.text,
                modifier = Modifier
                    .background(couleurs.accent.copy(alpha = VOILE), CircleShape)
                    .border(1.dp, couleurs.accent.copy(alpha = FILET), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        if (trouve.passage.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().background(couleurs.bg, RoundedCornerShape(Mise.rayon)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                origine(trouve)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = couleurs.textMuted) }
                Text(
                    buildAnnotatedString {
                        trouve.passage.forEach { morceau ->
                            if (morceau.cherche) withStyle(SpanStyle(background = couleurs.accent.copy(alpha = SURLIGNE), color = couleurs.text)) { append(morceau.texte) } else append(morceau.texte)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = couleurs.textMuted,
                )
            }
        }
    }
}

/** « Suite du 12 nov. 2026 · … » ; `null` quand l'endroit ne se date pas. Sans date servie, l'auteur seul : l'endroit est déjà dit (#850). */
@Composable
private fun origine(trouve: DossierTrouve): String? {
    val source = trouve.ou?.source ?: return null
    return listOfNotNull(trouve.date?.let { stringResource(source, FormatsDuSite.date(it)) }, trouve.auteur)
        .takeIf { it.isNotEmpty() }?.joinToString(Separateur.point)
}

/** Le même, en une phrase, pour le lecteur d'écran. */
@Composable
internal fun enClair(trouve: DossierTrouve): String? = listOfNotNull(
    trouve.ou?.let { stringResource(it.phrase) },
    origine(trouve),
    trouve.passage.joinToString("") { it.texte }.trim().takeIf { it.isNotEmpty() },
).takeIf { it.isNotEmpty() }?.joinToString(", ")

/** Les teintes du site (`color-mix` de l'accent) : le voile de la pastille, son filet, le surligneur. */
private const val VOILE = 0.16f
private const val FILET = 0.45f
private const val SURLIGNE = 0.35f
