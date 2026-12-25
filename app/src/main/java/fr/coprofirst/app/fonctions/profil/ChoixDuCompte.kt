// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import fr.coprofirst.app.LocalCouleurs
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
 * langue) : des pastilles, comme l'iOS — ou des LIGNES (`enLignes`), une option par ligne et
 * une coche sur la retenue, quand les libellés ne tiennent pas côte à côte (la langue, #479 :
 * « 🌐 Automatique », « 🇫🇷 Français », « 🇬🇧 English » se coupaient dès 412 dp). Il s'applique
 * sur-le-champ — l'option change d'abord (`choisir`), puis `envoyer` part, puis `apres` (relire
 * le compte) ; un refus la remet où elle était (`annuler`), avec la phrase du serveur. Les
 * repères des options sont `repere.code`.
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
    enLignes: Boolean = false,
) {
    val portee = rememberCoroutineScope()
    var refus by remember { mutableStateOf<ErreurService?>(null) }
    val retenir: (OptionDuCompte) -> Unit = retenir@{ option ->
        if (option.code == coche) return@retenir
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
    }
    Section(titre, note = note) {
        Column {
            val geste = gesteEnLigne()
            if (enLignes) {
                LignesDuChoix(options, coche, repere, geste.modifier, geste.actif, retenir)
            } else {
                SingleChoiceSegmentedButtonRow(geste.modifier.fillMaxWidth().testTag(repere)) {
                    options.forEachIndexed { i, option ->
                        SegmentedButton(
                            selected = option.code == coche,
                            enabled = geste.actif,
                            onClick = { retenir(option) },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                            modifier = Modifier.heightIn(min = Mise.cible).testTag("$repere.${option.code}")
                                .semantics { contentDescription = option.enClair },
                        ) { LibelleDuChoix(option) }
                    }
                }
            }
            refus?.let { MessageErreur(it) }
        }
    }
}

/** Une option par ligne : aucun libellé ne se coupe, à toute largeur et à toute taille de texte. */
@Composable
internal fun LignesDuChoix(
    options: List<OptionDuCompte>,
    coche: String,
    repere: String,
    modifier: Modifier = Modifier,
    actif: Boolean = true,
    retenir: (OptionDuCompte) -> Unit,
) {
    Column(modifier.fillMaxWidth().selectableGroup().testTag(repere)) {
        options.forEachIndexed { i, option ->
            if (i > 0) HorizontalDivider(color = LocalCouleurs.current.border)
            LigneDuChoix(option, option.code == coche, actif, "$repere.${option.code}") { retenir(option) }
        }
    }
}

/** Une option en ligne : toute la largeur se touche, la coche dit la retenue (lue « sélectionné »). */
@Composable
private fun LigneDuChoix(option: OptionDuCompte, retenue: Boolean, actif: Boolean, repere: String, retenir: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Mise.cible)
            .selectable(retenue, enabled = actif, role = Role.RadioButton, onClick = retenir)
            .testTag(repere).semantics { contentDescription = option.enClair },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { LibelleDuChoix(option, MaterialTheme.typography.bodyLarge) }
        if (retenue) Icon(Icons.Filled.Check, contentDescription = null, tint = LocalCouleurs.current.primary)
    }
}

/** Le signe à part, sans sémantique : le nœud ne lit que le nom (« Français »), le drapeau décore. */
@Composable
private fun LibelleDuChoix(option: OptionDuCompte, style: TextStyle = LocalTextStyle.current) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        option.signe?.let { Text("$it ", style = style, maxLines = 1, modifier = Modifier.clearAndSetSemantics {}) }
        Text(option.libelle, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
