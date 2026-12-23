// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * Une pastille de filtre qui déroule ses choix (`PastilleDeroulante.svelte` du site) : « Tous… » d'abord, puis
 * les `options` (valeur → libellé), dans leur ordre. Rien de choisi, elle dit `tous` ; un choix la retient et la
 * nomme, par `court` quand son libellé de menu serait trop long. Un choix que les options ne portent pas (encore)
 * la laisse retenue sous `tous` : elle ne prétend pas qu'aucun filtre ne joue.
 */
@Composable
fun <T : Any> PastilleDeroulante(
    options: List<Pair<T, String>>,
    choisie: T?,
    tous: String,
    modifier: Modifier = Modifier,
    court: (T) -> String? = { null },
    choisir: (T?) -> Unit,
) {
    var deplie by remember { mutableStateOf(false) }
    val libelle = choisie?.let { valeur -> court(valeur) ?: options.firstOrNull { it.first == valeur }?.second }
    Box {
        Pastille(libelle ?: tous, retenue = choisie != null, modifier) { deplie = true }
        DropdownMenu(expanded = deplie, onDismissRequest = { deplie = false }) {
            DropdownMenuItem(text = { Text(tous) }, onClick = { choisir(null); deplie = false })
            options.forEach { (valeur, texte) ->
                DropdownMenuItem(text = { Text(texte) }, onClick = { choisir(valeur); deplie = false })
            }
        }
    }
}
