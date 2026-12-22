// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.acces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.texte.libelleEnGras

/**
 * Une ligne d'icône et de texte sous un badge — le lot, ce qu'il ouvre, le commentaire du conseil,
 * la note pour l'occupant. Une seule mise en forme pour le parc du conseil et « Mes lots & accès »
 * (`LigneNoteAcces.svelte` du site, 21/12/2026) : deux rendus du même bloc divergeraient au premier
 * réglage. Un texte qui peut passer à la ligne garde son icône en haut (`alignement`).
 */
@Composable
fun LigneSousLeBadge(
    icone: ImageVector,
    texte: AnnotatedString,
    couleur: Color,
    modifier: Modifier = Modifier,
    ditIcone: String? = null,
    alignement: Alignment.Vertical = Alignment.CenterVertically,
) {
    Row(modifier, verticalAlignment = alignement, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icone, contentDescription = ditIcone, tint = LocalCouleurs.current.textMuted, modifier = Modifier.size(18.dp))
        Text(texte, style = MaterialTheme.typography.bodyMedium, color = couleur)
    }
}

/** Un texte simple, sans graisse. */
@Composable
fun LigneSousLeBadge(
    icone: ImageVector,
    texte: String,
    couleur: Color,
    ditIcone: String? = null,
    alignement: Alignment.Vertical = Alignment.CenterVertically,
) = LigneSousLeBadge(icone, AnnotatedString(texte), couleur, ditIcone = ditIcone, alignement = alignement)

/**
 * La note que le conseil syndical écrit POUR l'occupant (`note_occupant`, coprofirst#3849) : « Note du
 * conseil syndical : » en gras, puis le texte servi, tel quel. Le commentaire du conseil, lui, reste au
 * conseil seul — il n'est jamais servi au porteur (`AccesPorteur`). Une note blanche ne se montre pas.
 */
@Composable
fun NoteDuConseil(note: String, modifier: Modifier = Modifier) {
    LigneSousLeBadge(
        Icons.Outlined.EditNote,
        libelleEnGras(stringResource(R.string.acces_note_du_conseil), note),
        LocalCouleurs.current.textMuted,
        // Lue d'un bloc : le libellé, puis la note.
        modifier.semantics(mergeDescendants = true) {},
        alignement = Alignment.Top,
    )
}
