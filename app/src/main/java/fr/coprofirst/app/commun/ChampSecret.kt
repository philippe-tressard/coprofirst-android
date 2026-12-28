// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation

/**
 * La saisie d'un mot de passe, écrite une fois (#758) : masqué, au clavier des mots de passe, sans correction ni capitale.
 * `valider` : le geste de la touche « OK » du clavier, quand la saisie est la dernière du formulaire. La valeur vit dans un
 * simple `remember` de l'écran qui la demande, jamais dans l'état sauvegardé. La connexion a le sien, qui se révèle.
 */
@Composable
fun ChampSecret(
    valeur: String,
    libelle: String,
    repere: String,
    modifier: Modifier = Modifier,
    actif: Boolean = true,
    valider: (() -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = valeur,
        onValueChange = onChange,
        label = { Text(libelle) },
        enabled = actif,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = if (valider != null) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { valider?.invoke() }),
        modifier = modifier.fillMaxWidth().testTag(repere),
    )
}
