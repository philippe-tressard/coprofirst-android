// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import android.content.res.Resources
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.BoutonPleinDestructif
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.session.ErreurService

/** La quantité qu'une demande admet (le pas de l'iOS). */
private val QUANTITES = 1..5

/** « Nouvelle demande d'accès » (`FormulairesAcces.svelte`) : type, un de SES lots, quantité, motif. */
@Composable
fun FeuilleDemander(lots: List<LotDuCompte>, service: ServiceMonLot, fermer: () -> Unit, fait: () -> Unit) {
    // Un seul lot : il est choisi d'avance, comme l'iOS.
    var type by rememberSaveable { mutableStateOf(TypeAcces.Vigik) }
    var lotId by rememberSaveable { mutableStateOf(lots.singleOrNull()?.id) }
    var quantite by rememberSaveable { mutableIntStateOf(1) }
    var motif by rememberSaveable { mutableStateOf("") }
    Feuille(R.string.monlot_nouvelle_demande, fermer, envoyer = {
        val lot = lotId ?: throw ErreurService.Refus(it.getString(R.string.monlot_choisir_un_lot), 0)
        service.demander(DemandeAcces(type, lot, quantite, motif))
        fait()
    }) {
        ChoixType(type) { type = it }
        Libelle(stringResource(R.string.monlot_lot_concerne))
        // Seuls SES lots : `/lots/mes-lots` ne sert jamais celui d'un voisin.
        Column(Modifier.selectableGroup().testTag(ReperesMonLot.DEMANDE_LOT)) {
            lots.forEach { lot -> Choix(lot.designation(), lotId == lot.id) { lotId = lot.id } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.monlot_quantite), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { quantite-- }, enabled = quantite > QUANTITES.first) {
                Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.monlot_moins))
            }
            Text(FormatsDuSite.nombre(quantite), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { quantite++ }, enabled = quantite < QUANTITES.last) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.monlot_plus))
            }
        }
        OutlinedTextField(
            value = motif,
            onValueChange = { motif = it },
            label = { Text(stringResource(R.string.monlot_motif)) },
            placeholder = { Text(stringResource(R.string.monlot_motif_indication)) },
            minLines = 2,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** « Déclarer un accès existant » : type (télécommande par défaut, comme le site) et code. */
@Composable
fun FeuilleDeclarer(service: ServiceMonLot, fermer: () -> Unit, fait: (importResolu: Boolean) -> Unit) {
    var type by rememberSaveable { mutableStateOf(TypeAcces.Telecommande) }
    var code by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    Feuille(R.string.monlot_declarer_existant, fermer, envoyer = {
        val saisi = code.trim().ifEmpty { throw ErreurService.Refus(it.getString(R.string.monlot_saisir_un_code), 0) }
        fait(service.declarer(type, saisi))
    }) { envoyer ->
        ChoixType(type) { type = it }
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text(stringResource(R.string.monlot_code_reference)) },
            placeholder = { Text(stringResource(R.string.monlot_code_indication)) },
            supportingText = { Text(stringResource(R.string.monlot_code_aide)) },
            singleLine = true,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { envoyer() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(ReperesMonLot.DECLARER_CODE),
        )
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

/** Des fonctions proposées à la saisie (`FONCTIONS_SUGGEREES` du site) — une aide, jamais une liste fermée. */
private val FONCTIONS_SUGGEREES = listOf(
    R.string.monlot_fonction_infirmier,
    R.string.monlot_fonction_aide_domicile,
    R.string.monlot_fonction_auxiliaire,
    R.string.monlot_fonction_proche,
    R.string.monlot_fonction_artisan,
)

/**
 * « Confier » ou « Modifier la personne » (`ConfierBadge.svelte`, coprofirst#3777) : la fonction et
 * le nom, requis — « Enregistrer » reste éteint sans eux, comme le site ; un téléphone et un
 * courriel s'il le faut, aux longueurs du serveur. Corriger part de la fiche servie.
 */
@Composable
fun FeuilleConfier(acces: AccesDetenu, service: ServiceMonLot, fermer: () -> Unit, fait: () -> Unit) {
    val servie = acces.personneExterieure
    var fonction by rememberSaveable { mutableStateOf(servie?.fonction.orEmpty()) }
    var nom by rememberSaveable { mutableStateOf(servie?.nom.orEmpty()) }
    var telephone by rememberSaveable { mutableStateOf(servie?.telephone.orEmpty()) }
    var courriel by rememberSaveable { mutableStateOf(servie?.courriel.orEmpty()) }
    val personne = PersonneExterieure(fonction, nom, telephone, courriel)
    val titre = if (servie == null) R.string.monlot_confier else R.string.monlot_modifier_personne
    Feuille(titre, fermer, actif = !personne.incomplete, envoyer = {
        service.confier(acces, personne)
        fait()
    }) {
        val suggestions = FONCTIONS_SUGGEREES.map { stringResource(it) }
        ChampPersonne(fonction, { fonction = it.take(PersonneExterieure.FONCTION_MAX) }, R.string.monlot_fonction, ReperesMonLot.CONFIER_FONCTION) {
            Text(stringResource(R.string.monlot_fonction_indication))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.forEach { suggestion -> Pastille(suggestion, retenue = fonction == suggestion) { fonction = suggestion } }
        }
        ChampPersonne(nom, { nom = it.take(PersonneExterieure.NOM_MAX) }, R.string.monlot_nom, ReperesMonLot.CONFIER_NOM, KeyboardCapitalization.Words)
        ChampPersonne(telephone, { telephone = it.take(PersonneExterieure.TELEPHONE_MAX) }, R.string.monlot_telephone, clavier = KeyboardType.Phone)
        ChampPersonne(courriel, { courriel = it.take(PersonneExterieure.COURRIEL_MAX) }, R.string.monlot_courriel, clavier = KeyboardType.Email)
        Text(stringResource(R.string.monlot_personne_aide), style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted)
    }
}

/** Un champ de la personne extérieure, sur une ligne. */
@Composable
internal fun ChampPersonne(
    valeur: String,
    changer: (String) -> Unit,
    libelle: Int,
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

/**
 * Une feuille de geste : titre, erreur (la phrase du serveur, ou celle de l'écran),
 * champs, puis « Enregistrer », ou `libelle` quand ce mot ne dit pas le geste, en rouge si le geste est définitif (`danger`). `envoyer` reçoit les ressources (pour la phrase d'un
 * champ manquant, dite en `Refus` de statut 0 : `MessageErreur` ne dit qu'une
 * `ErreurService`) et lève une `ErreurService` pour dire l'échec ; la feuille se ferme
 * sur un succès.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Feuille(
    titre: Int,
    fermer: () -> Unit,
    actif: Boolean = true,
    libelle: Int = R.string.monlot_enregistrer,
    danger: Boolean = false,
    envoyer: suspend (Resources) -> Unit,
    champs: @Composable ColumnScope.(envoyer: () -> Unit) -> Unit,
) {
    val ressources = LocalResources.current
    val envoi = rememberEnvoi()
    val etat = rememberEtatDeFeuille(envoi.enCours)
    val lancer: () -> Unit = {
        envoi.lancer {
            envoyer(ressources)
            etat.hide()
            fermer()
        }
    }
    FeuilleDeSaisie(envoi, etat, stringResource(titre), fermer) {
        champs(lancer)
        val repere = Modifier.testTag(ReperesMonLot.ENREGISTRER)
        if (danger) {
            BoutonPleinDestructif(stringResource(libelle), repere.fillMaxWidth(), actif, envoi.enCours, onClick = lancer)
        } else {
            BoutonPlein(libelle, repere, actif = actif, enCours = envoi.enCours, onClick = lancer)
        }
    }
}

@Composable
private fun ChoixType(type: TypeAcces, choisir: (TypeAcces) -> Unit) {
    Libelle(stringResource(R.string.monlot_type_d_acces))
    Column(Modifier.selectableGroup()) {
        TypeAcces.entries.forEach { t -> Choix(t.libelle, t == type) { choisir(t) } }
    }
}

/** Un choix parmi d'autres, d'une touche sur sa ligne. */
@Composable
internal fun Choix(libelle: String, retenu: Boolean, choisir: () -> Unit) =
    LigneDeChoix(libelle, Modifier.selectable(retenu, role = Role.RadioButton, onClick = choisir)) { RadioButton(selected = retenu, onClick = null) }

/** Une ligne de choix, de la hauteur d'une cible : la case ou la pastille, puis son libellé ; `modifier` la rend sélectionnable. */
@Composable
internal fun LigneDeChoix(libelle: String, modifier: Modifier, controle: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = Mise.cible).then(modifier), verticalAlignment = Alignment.CenterVertically) {
        controle()
        Text(libelle, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
    }
}
