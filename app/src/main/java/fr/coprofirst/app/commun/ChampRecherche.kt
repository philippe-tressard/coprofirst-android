// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.clavier.Raccourci
import fr.coprofirst.app.commun.clavier.RaccourciClavier

/**
 * Le champ de recherche d'une liste, DANS la page (il ne vaut que pour l'onglet qui le
 * porte), comme `ChampRecherche` de l'iOS : la loupe, l'`indication` de ce que l'on peut
 * y chercher (« Nom, métier, équipement… »), la croix qui l'efface. La règle de recherche
 * est `Recherche.contientTousLesMots(champs, texte)` (`commun/texte`), jamais une autre.
 * `repere` : l'identifiant du champ pour les tests d'interface. Ctrl+F au clavier d'une tablette
 * y place le curseur (`Raccourci.Rechercher`, coprofirst-ios#223).
 */
@Composable
fun ChampRecherche(
    texte: String,
    changer: (String) -> Unit,
    indication: String,
    repere: String,
    modifier: Modifier = Modifier,
) {
    val couleurs = LocalCouleurs.current
    val clavier = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    RaccourciClavier(Raccourci.Rechercher) { focus.requestFocus() }
    OutlinedTextField(
        value = texte,
        onValueChange = changer,
        // Deux lignes au plus : sur la page étroite d'un carnet, l'indication poussait la liste hors de l'écran (#835).
        placeholder = { Text(indication, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = couleurs.textMuted) },
        trailingIcon = if (texte.isEmpty()) null else {
            {
                IconButton(onClick = { changer("") }) {
                    Icon(Icons.Filled.Cancel, contentDescription = stringResource(R.string.recherche_effacer), tint = couleurs.textMuted)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(Mise.rayon),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = couleurs.surface,
            unfocusedContainerColor = couleurs.surface,
            unfocusedBorderColor = couleurs.borderChamp,
        ),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { clavier?.hide() }),
        modifier = modifier.fillMaxWidth().focusRequester(focus).testTag(repere),
    )
}

/** La ligne qui suit une recherche : ce qu'elle a trouvé, annoncé au lecteur d'écran quand elle change (`BilanRecherche.svelte`). */
@Composable
fun BilanRecherche(texte: String) = Text(
    texte,
    style = MaterialTheme.typography.bodySmall,
    color = LocalCouleurs.current.textMuted,
    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
)
