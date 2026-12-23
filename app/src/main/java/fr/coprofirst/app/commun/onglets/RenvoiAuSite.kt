// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.cliquable

/**
 * Ce qu'un onglet laisse au site, comme l'iOS (`RenvoiAuSite`) : une phrase, et le lien vers la page du site
 * qui le porte en entier — ouvert par le navigateur, à l'adresse de la résidence (`OngletsSurLeSite.lien`).
 * `lien` nul (une adresse illisible) : la phrase seule. Le Paramétrage et l'Espace CS l'emploient.
 */
@Composable
fun RenvoiAuSite(texte: String, lien: String?, repere: String) {
    val couleurs = LocalCouleurs.current
    val site = LocalUriHandler.current
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Public, contentDescription = null, tint = couleurs.textMuted)
            Text(texte, style = MaterialTheme.typography.bodySmall, color = couleurs.textMuted)
        }
        if (lien != null) {
            val action = stringResource(R.string.onglets_ouvrir_le_site)
            Row(
                Modifier.heightIn(min = Mise.cible).cliquable(action) { site.openUri(lien) }.testTag(repere),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = couleurs.primary)
                Text(
                    stringResource(R.string.onglets_sur_le_site),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = couleurs.primary,
                )
            }
        }
    }
}
