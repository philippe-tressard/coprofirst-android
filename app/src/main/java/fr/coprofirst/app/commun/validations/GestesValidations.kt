// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.validations

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.PhraseAvis
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.arrivee.BienvenueAuGroupe
import fr.coprofirst.app.commun.arrivee.LotsDeLaSociete
import fr.coprofirst.app.commun.arrivee.LotsDuNom
import fr.coprofirst.app.commun.arrivee.ReponsesDuCompte
import fr.coprofirst.app.commun.arrivee.ServiceArrivees
import fr.coprofirst.app.commun.arrivee.ServiceLotsDuNom
import fr.coprofirst.app.commun.arrivee.rememberArriveeDuCompte
import fr.coprofirst.app.commun.arrivee.rememberLotsDuNom
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille

/** Rejeter un compte ou une demande : la question, puis « Rejeter » (en rouge) ou « Annuler ». */
@Composable
internal fun ConfirmationRejet(question: String, fermer: () -> Unit, rejeter: () -> Unit) {
    ConfirmationDeGeste(question, null, stringResource(R.string.espacecs_rejeter), ReperesValidations.REJET_CONFIRMER, fermer, confirmer = rejeter)
}

/** Accepter une commande : les codes des badges remis, s'ils sont connus (le champ peut rester vide). */
@Composable
internal fun AccepterCommande(fermer: () -> Unit, accepter: (String) -> Unit) {
    var codes by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = fermer,
        title = { Text(stringResource(R.string.espacecs_accepter_commande)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
                Text(stringResource(R.string.espacecs_accepter_message))
                OutlinedTextField(
                    value = codes,
                    onValueChange = { codes = it },
                    label = { Text(stringResource(R.string.espacecs_codes_libelle)) },
                    placeholder = { Text(stringResource(R.string.espacecs_codes_indication)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().testTag(ReperesValidations.COMMANDE_CODES),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    fermer()
                    accepter(codes)
                },
                modifier = Modifier.testTag(ReperesValidations.COMMANDE_ACCEPTER),
            ) { Text(stringResource(R.string.espacecs_accepter)) }
        },
        dismissButton = { TextButton(onClick = fermer) { Text(stringResource(R.string.espacecs_annuler)) } },
    )
}

/**
 * Approuver un compte (`ValidationCompte.svelte`), comme l'iOS (`ValidationCompteFeuille`) :
 * la case « Nouvel Arrivant », qui ouvre deux champs et déclenche l'accueil ; puis
 * « Approuver ». `groupeOffert` : l'accueil propose aussi le message au groupe, coché d'avance (#795). `arrivees` : ce que la personne a dit de son arrivée ou de son achat s'y lit et s'y complète (#737).
 * `lotsDuNom` : les lots que son nom ne suffit pas à lui attribuer s'y cochent (#771).
 * Sur un succès, la feuille se ferme et `fait` reçoit l'annonce du serveur ;
 * sur un refus, elle reste ouverte et dit la phrase du serveur.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleValidationCompte(
    compte: CompteEnAttente,
    arrivees: ServiceArrivees,
    lotsDuNom: ServiceLotsDuNom,
    groupeOffert: Boolean,
    valider: suspend (AccueilArrivant?, lots: Set<Int>?, rattacher: (suspend () -> PhraseAvis)?) -> PhraseAvis?,
    fermer: () -> Unit,
    fait: (PhraseAvis?) -> Unit,
) {
    val c = LocalCouleurs.current
    var nouvelArrivant by rememberSaveable { mutableStateOf(false) }
    var batiment by rememberSaveable { mutableStateOf("") }
    var ancien by rememberSaveable { mutableStateOf("") }
    var auGroupe by rememberSaveable { mutableStateOf(true) }
    val ressources = LocalResources.current
    val arrivee = rememberArriveeDuCompte(arrivees, compte.id, compte.statut)
    val nom = rememberLotsDuNom(lotsDuNom, compte.id)
    // « J'emménage » coche la case quand la réponse arrive ou change, « non » la décoche : le conseil garde le dernier mot.
    var emmenage by rememberSaveable { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(arrivee?.lue) {
        val dite = arrivee?.lue ?: return@LaunchedEffect
        if (dite.emmenage != emmenage) {
            emmenage = dite.emmenage
            nouvelArrivant = dite.emmenage == true
        }
    }
    val envoi = rememberEnvoi()
    val etat = rememberEtatDeFeuille(envoi.enCours)
    val envoyer: () -> Unit = {
        envoi.lancer {
            val accueil = if (nouvelArrivant) AccueilArrivant(batiment, ancien, auGroupe) else null
            val rattacher: (suspend () -> PhraseAvis)? = arrivee?.takeIf { it.retenus.isNotEmpty() }?.let { { it.rattacherOuDire(ressources) } }
            val annonce = nom.relireSiRefuse { valider(accueil, nom.retenus, rattacher) }
            fait(annonce)
            etat.hide()
            fermer()
        }
    }
    FeuilleDeSaisie(envoi, etat, compte.nomAffiche, fermer) {
        if (arrivee != null) {
            TitreDeBloc(stringResource(R.string.arrivee_fiche))
            ReponsesDuCompte(arrivee)
            LotsDeLaSociete(arrivee)
        }
        // Hors du bloc d'arrivée : un mandataire n'a pas de question d'arrivée, et a des lots.
        LotsDuNom(nom)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Mise.cible)
                .toggleable(nouvelArrivant, enabled = !envoi.enCours, role = Role.Switch) { nouvelArrivant = it }
                .testTag(ReperesValidations.NOUVEL_ARRIVANT),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Home, contentDescription = null, tint = c.primary)
            Text(stringResource(R.string.espacecs_nouvel_arrivant), style = MaterialTheme.typography.titleMedium, color = c.text, modifier = Modifier.weight(1f))
            Switch(checked = nouvelArrivant, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = c.primaryPlein))
        }
        val aide = stringResource(R.string.espacecs_nouvel_arrivant_aide)
        val miseEnGarde = stringResource(R.string.espacecs_nouvel_arrivant_mise_en_garde)
        Text(
            buildAnnotatedString {
                append(aide)
                append(" ")
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(miseEnGarde) }
            },
            style = MaterialTheme.typography.bodySmall,
            color = c.textMuted,
        )
        AnimatedVisibility(nouvelArrivant) {
            Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
                Champ(batiment, { batiment = it }, R.string.espacecs_batiment_logement, R.string.espacecs_batiment_indication)
                Champ(ancien, { ancien = it }, R.string.espacecs_ancien_resident, R.string.espacecs_ancien_resident_indication)
                if (groupeOffert) BienvenueAuGroupe(auGroupe, dAvance = true, ReperesValidations.GROUPE) { auGroupe = it }
            }
        }
        BoutonsFeuille(
            envoi = envoi.enCours,
            repere = ReperesValidations.VALIDATION_ENREGISTRER,
            annuler = fermer,
            libelle = R.string.espacecs_approuver,
            envoyer = envoyer,
        )
    }
}

@Composable
private fun Champ(valeur: String, changer: (String) -> Unit, libelle: Int, indication: Int) {
    OutlinedTextField(
        value = valeur,
        onValueChange = changer,
        label = { Text(stringResource(libelle)) },
        placeholder = { Text(stringResource(indication)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
