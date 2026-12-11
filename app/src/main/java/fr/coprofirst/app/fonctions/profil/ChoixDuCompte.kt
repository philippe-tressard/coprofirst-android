// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Section
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.launch

/**
 * Une option d'un choix du compte : son code, son libellé, ce que lit le lecteur d'écran, et un
 * signe qui le précède (le drapeau d'une langue, #479) — décoratif : le lecteur d'écran ne le lit pas.
 */
internal data class OptionDuCompte(val code: String, val libelle: String, val enClair: String = libelle, val signe: String? = null)

/**
 * Un choix qui vit sur le COMPTE, pour tous ses appareils (la saisie d'une affaire, la
 * langue) : des pastilles, comme l'iOS. Il s'applique sur-le-champ — la pastille change
 * d'abord (`choisir`), puis `envoyer` part, puis `apres` (relire le compte) ; un refus la
 * remet où elle était (`annuler`), avec la phrase du serveur. Les repères des pastilles sont
 * `repere.code`.
 */
@Composable
internal fun ChoixDuCompte(
    titre: String,
    note: String?,
    repere: String,
    options: List<OptionDuCompte>,
    coche: String,
    choisir: (String) -> Unit,
    annuler: () -> Unit,
    envoyer: suspend (String) -> Unit,
    apres: suspend () -> Unit = {},
) {
    val portee = rememberCoroutineScope()
    var refus by remember { mutableStateOf<ErreurService?>(null) }
    Section(titre, note = note) {
        Column {
            val geste = gesteEnLigne()
            SingleChoiceSegmentedButtonRow(geste.modifier.fillMaxWidth().testTag(repere)) {
                options.forEachIndexed { i, option ->
                    SegmentedButton(
                        selected = option.code == coche,
                        enabled = geste.actif,
                        onClick = {
                            if (option.code == coche) return@SegmentedButton
                            refus = null
                            choisir(option.code)
                            portee.launch {
                                try {
                                    envoyer(option.code)
                                    apres()
                                } catch (e: ErreurService) {
                                    annuler()
                                    refus = e
                                }
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        modifier = Modifier.heightIn(min = Mise.cible).testTag("$repere.${option.code}")
                            .semantics { contentDescription = option.enClair },
                    ) {
                        // Le signe à part, sans sémantique : le nœud ne lit que le nom (« Français »).
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            option.signe?.let { Text("$it ", maxLines = 1, modifier = Modifier.clearAndSetSemantics {}) }
                            Text(option.libelle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            refus?.let { MessageErreur(it) }
        }
    }
}
