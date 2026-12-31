// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R

/** L'en-tête d'un champ requis : l'étoile reste rouge tant que le champ est vide (`EtoileRequis` du site). */
@Composable
fun EnteteRequis(texte: String, vide: Boolean) {
    val couleurs = LocalCouleurs.current
    val requis = stringResource(R.string.sondage_requis)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Libelle(texte)
        Libelle(
            "*",
            Modifier.semantics { contentDescription = requis },
            couleur = if (vide) couleurs.danger else couleurs.textMuted,
            fort = true,
        )
    }
}
