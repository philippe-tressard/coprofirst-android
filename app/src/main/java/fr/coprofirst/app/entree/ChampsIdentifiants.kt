// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.session.AuthentificateurAppareil
import fr.coprofirst.app.session.ErreurService

/**
 * Les identifiants, sous la résidence, comme l'iOS : adresse électronique, mot de passe
 * (avec l'œil), « Mot de passe oublié ? », « Se connecter », « Demander l'accès ». Les
 * deux liens ouvrent les pages du site de la résidence reconnue.
 */
@Composable
fun ChampsIdentifiants(etat: EtatEntree, parcours: ActionsEntree) {
    val site = LocalUriHandler.current
    val racine = etat.reconnue?.adresse?.url
    // Les champs ne s'accusent que d'identifiants refusés, comme l'iOS (`enErreur`) : un refus
    // servi après le mot de passe reconnu (#638) ne les dit pas faux.
    val refuses = etat.erreurConnexion == ErreurService.IdentifiantsRefuses
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = etat.email,
            onValueChange = parcours::saisirEmail,
            label = { Text(stringResource(R.string.connexion_email)) },
            placeholder = { Text(stringResource(R.string.connexion_email_exemple)) },
            isError = refuses,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Username }.testTag(Reperes.EMAIL),
        )
        OutlinedTextField(
            value = etat.motDePasse,
            onValueChange = parcours::saisirMotDePasse,
            label = { Text(stringResource(R.string.connexion_mot_de_passe)) },
            placeholder = { Text(stringResource(R.string.connexion_mot_de_passe_exemple)) },
            isError = refuses,
            singleLine = true,
            visualTransformation = if (etat.voirMotDePasse) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = parcours::basculerVoirMotDePasse) {
                    Icon(
                        if (etat.voirMotDePasse) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = stringResource(
                            if (etat.voirMotDePasse) R.string.connexion_cacher_mot_de_passe else R.string.connexion_voir_mot_de_passe,
                        ),
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { parcours.seConnecter() }),
            modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password }.testTag(Reperes.MOT_DE_PASSE),
        )
        TextButton(
            onClick = { racine?.let { site.openUri("$it/auth/mot-de-passe-oublie") } },
            enabled = racine != null,
            modifier = Modifier.align(Alignment.End),
        ) { Text(stringResource(R.string.connexion_oublie)) }
        etat.erreurConnexion?.let { MessageErreur(it) }
        BoutonPlein(
            R.string.connexion_valider,
            modifier = Modifier.testTag(Reperes.VALIDER),
            actif = etat.connexionPossible,
            enCours = etat.connexionEnCours,
            onClick = parcours::seConnecter,
        )
        ParPasskey(etat, parcours)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.connexion_pas_de_compte),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { racine?.let { site.openUri("$it/auth/inscription") } }, enabled = racine != null) {
                Text(stringResource(R.string.connexion_demander_acces))
            }
        }
    }
}

/**
 * « Se connecter avec une passkey » (#638), par la voie de cet appareil (`VoiePasskey`) : lui-même, ou la page
 * de la résidence dans le navigateur (#698). Quand le geste ne s'offre pas, l'écran dit ce qui le permettrait.
 */
@Composable
internal fun ParPasskey(etat: EtatEntree, parcours: ActionsEntree, parLAppareil: Boolean = AuthentificateurAppareil.disponible) {
    val contexte = LocalContext.current
    val navigateur = LocalNavigateurDeConnexion.current
    val moyen = remember(etat.reconnue, navigateur) { navigateur?.moyen }
    val voie = VoiePasskey.pour(etat.reconnue, parLAppareil, moyen)
    val bouton: @Composable (() -> Unit) -> Unit = { geste ->
        BoutonContour(R.string.connexion_passkey, Modifier.testTag(Reperes.PASSKEY), actif = !etat.connexionEnCours, onClick = geste)
    }
    when (voie) {
        VoiePasskey.Aucune -> Unit
        VoiePasskey.Appareil -> bouton { parcours.seConnecterParPasskey(AuthentificateurAppareil(contexte)) }
        is VoiePasskey.Navigateur -> bouton { parcours.navigateur.seConnecter(voie.moyen) }
        VoiePasskey.ResidenceAMettreAJour -> {
            // Ce qu'on sait d'elle peut dater d'avant sa mise à jour : relue une fois.
            LaunchedEffect(etat.reconnue?.url) { parcours.navigateur.relireLaResidence() }
            NotePasskey(stringResource(R.string.passkey_residence_a_mettre_a_jour))
        }
        VoiePasskey.SansNavigateur -> NotePasskey(stringResource(R.string.passkey_sans_navigateur))
        is VoiePasskey.AutreAdresse -> Column {
            NotePasskey(stringResource(R.string.passkey_autre_adresse, voie.adresse.enSaisie))
            TextButton(onClick = { parcours.navigateur.allerA(voie.adresse) }) { Text(stringResource(R.string.passkey_autre_adresse_y_aller)) }
        }
    }
}

@Composable
private fun NotePasskey(texte: String) =
    Text(texte, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
