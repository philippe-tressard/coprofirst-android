// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.acces

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Pastille

/** Des fonctions proposées à la saisie (`FONCTIONS_SUGGEREES` du site) — une aide, jamais une liste fermée. */
private val FONCTIONS_SUGGEREES = listOf(
    R.string.monlot_fonction_infirmier,
    R.string.monlot_fonction_aide_domicile,
    R.string.monlot_fonction_auxiliaire,
    R.string.monlot_fonction_proche,
    R.string.monlot_fonction_artisan,
)

private val GARDE = listSaver<MutableState<PersonneExterieure>, String>(
    save = { etat -> etat.value.let { listOf(it.fonction, it.nom, it.telephone.orEmpty(), it.courriel.orEmpty()) } },
    restore = { mutableStateOf(PersonneExterieure(it[0], it[1], it[2], it[3])) },
)

/** La personne en cours de saisie, qui survit à une rotation ; `depart` : la fiche qu'on corrige. */
@Composable
fun rememberSaisieDePersonne(depart: PersonneExterieure? = null): MutableState<PersonneExterieure> =
    rememberSaveable(saver = GARDE) { mutableStateOf(depart ?: PersonneExterieure("", "")) }

/**
 * Une personne SANS COMPTE à qui l'on confie un badge, une clé ou un matériel (`ChampsPersonneExterieure.svelte`) : la fonction
 * et le nom, requis ; un téléphone et un courriel s'il le faut, aux longueurs du serveur. `aide` : qui la lira et quand elle
 * s'efface — la réponse dépend de ce qu'on lui confie.
 */
@Composable
fun ChampsPersonneExterieure(personne: PersonneExterieure, @StringRes aide: Int, changer: (PersonneExterieure) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
        ChampPersonne(personne.fonction, { changer(personne.copy(fonction = it.take(PersonneExterieure.FONCTION_MAX))) }, R.string.monlot_fonction, ReperesAcces.CONFIER_FONCTION) {
            Text(stringResource(R.string.monlot_fonction_indication))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FONCTIONS_SUGGEREES.map { stringResource(it) }.forEach { suggestion ->
                Pastille(suggestion, retenue = personne.fonction == suggestion) { changer(personne.copy(fonction = suggestion)) }
            }
        }
        ChampPersonne(personne.nom, { changer(personne.copy(nom = it.take(PersonneExterieure.NOM_MAX))) }, R.string.monlot_nom, ReperesAcces.CONFIER_NOM, KeyboardCapitalization.Words)
        ChampPersonne(
            personne.telephone.orEmpty(), { changer(personne.copy(telephone = it.take(PersonneExterieure.TELEPHONE_MAX))) }, R.string.monlot_telephone,
            clavier = KeyboardType.Phone,
        )
        ChampPersonne(
            personne.courriel.orEmpty(), { changer(personne.copy(courriel = it.take(PersonneExterieure.COURRIEL_MAX))) }, R.string.monlot_courriel,
            clavier = KeyboardType.Email,
        )
        Text(stringResource(aide), style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted)
    }
}

/** Un champ d'une personne, sur une ligne. */
@Composable
internal fun ChampPersonne(
    valeur: String,
    changer: (String) -> Unit,
    @StringRes libelle: Int,
    repere: String? = null,
    majuscules: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    clavier: KeyboardType = KeyboardType.Text,
    indication: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = valeur,
        onValueChange = changer,
        label = { Text(stringResource(libelle)) },
        placeholder = indication,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = majuscules,
            keyboardType = clavier,
            autoCorrectEnabled = clavier == KeyboardType.Text,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth().then(if (repere != null) Modifier.testTag(repere) else Modifier),
    )
}
