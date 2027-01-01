// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.charte.Mise

/** Une ligne de choix, de la hauteur d'une cible : la case ou la pastille, puis son libellé ; `modifier` la rend sélectionnable. */
@Composable
fun LigneDeChoix(libelle: String, modifier: Modifier, controle: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = Mise.cible).then(modifier), verticalAlignment = Alignment.CenterVertically) {
        controle()
        Text(libelle, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Une case à cocher, d'une touche sur toute sa ligne (`LigneACocher` de l'iOS). */
@Composable
fun LigneACocher(libelle: String, cochee: Boolean, modifier: Modifier = Modifier, changer: (Boolean) -> Unit) =
    LigneDeChoix(libelle, Modifier.toggleable(cochee, role = Role.Checkbox, onValueChange = changer).then(modifier)) {
        Checkbox(checked = cochee, onCheckedChange = null)
    }

/** Un choix parmi d'autres, d'une touche sur sa ligne. */
@Composable
fun Choix(libelle: String, retenu: Boolean, choisir: () -> Unit) =
    LigneDeChoix(libelle, Modifier.selectable(retenu, role = Role.RadioButton, onClick = choisir)) { RadioButton(selected = retenu, onClick = null) }
