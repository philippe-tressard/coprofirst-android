// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.ChampSecret
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.rememberEnvoi

/** La question d'un geste de rôle (`ConfirmationRole`) : « votre compte » sur la fiche du lecteur, puis sa suite. */
@Composable
internal fun ConfirmationDeRole(offert: GesteDeRole, compte: UtilisateurAdmin, lecteur: Int?, fermer: () -> Unit, confirmer: () -> Unit) {
    val confirmation = ConfirmationRole.de(offert, compte, lecteur)
    ConfirmationDeGeste(
        question(offert, compte, confirmation),
        confirmation.suite?.let { stringResource(TextesRoles.suite(it)) },
        stringResource(R.string.admin_fiche_confirmer),
        ReperesAdmin.FICHE_CONFIRMER,
        fermer,
        danger = offert.geste == GesteRole.Retirer,
        confirmer = confirmer,
    )
}

@Composable
private fun question(offert: GesteDeRole, compte: UtilisateurAdmin, confirmation: ConfirmationRole): String = stringResource(
    TextesRoles.question(offert),
    TextesRoles.libelle(offert.role),
    if (confirmation.pourSoi) stringResource(R.string.admin_fiche_votre_compte) else compte.nomAffiche,
)

/**
 * La question d'un rôle donné SOUS PREUVE (#758, `QuestionRole.svelte`) : Administrateur, Opérateur — ceux que le serveur dit.
 * Le mot de passe de qui agit y est redemandé. Refusé, la boîte reste ouverte avec la phrase du serveur : un mot de passe mal
 * tapé se reprend. Pendant l'envoi elle ne se ferme pas, ni la fiche dessous : elles emporteraient le geste sans rien dire.
 *
 * Qui n'a pas de mot de passe (un compte créé par Google ou Apple : `sans_mot_de_passe`) reçoit d'ici le lien qui en fait
 * choisir un, comme au site (`MotDePasseActuel.svelte`). Le compte se relit à l'ouverture de la boîte pour le savoir ;
 * illisible, le champ reste, et le serveur dit la suite.
 */
@Composable
internal fun QuestionSousPreuve(
    offert: GesteDeRole,
    compte: UtilisateurAdmin,
    etat: EtatUtilisateurs,
    moi: suspend () -> UserRead?,
    fermer: () -> Unit,
    donner: suspend (motDePasse: String) -> Unit,
) {
    val confirmation = ConfirmationRole.de(offert, compte, etat.lecteur.id)
    val envoi = rememberEnvoi()
    var motDePasse by remember { mutableStateOf("") }
    var sansMotDePasse by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { sansMotDePasse = moi()?.takeIf { it.sansMotDePasse == true }?.email }
    val geste = gesteEnLigne(motDePasse.isNotEmpty() && sansMotDePasse == null && !envoi.enCours)
    val valider = { if (geste.actif) envoi.lancer(effacer = true) { donner(motDePasse) } }
    AlertDialog(
        onDismissRequest = { if (!envoi.enCours) fermer() },
        title = { Text(question(offert, compte, confirmation)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                confirmation.suite?.let { Text(stringResource(TextesRoles.suite(it))) }
                Text(stringResource(R.string.admin_fiche_administrateurs_prevenus))
                sansMotDePasse?.let { SansMotDePasse(it, etat) } ?: ChampSecret(
                    motDePasse, stringResource(R.string.admin_fiche_votre_mot_de_passe), ReperesAdmin.FICHE_MOT_DE_PASSE,
                    actif = !envoi.enCours, valider = valider,
                ) { motDePasse = it }
                envoi.erreur?.let { MessageErreur(it) }
            }
        },
        confirmButton = {
            TextButton(valider, geste.modifier.testTag(ReperesAdmin.FICHE_CONFIRMER), enabled = geste.actif) {
                Text(stringResource(R.string.admin_fiche_confirmer))
            }
        },
        dismissButton = { TextButton(fermer, enabled = !envoi.enCours) { Text(stringResource(R.string.annuler)) } },
    )
}

/** Le lien qui fait choisir un premier mot de passe, à l'adresse du compte qui agit. */
@Composable
private fun SansMotDePasse(email: String, etat: EtatUtilisateurs) {
    val envoi = rememberEnvoi()
    var parti by remember { mutableStateOf(false) }
    if (parti) {
        Text(stringResource(R.string.admin_fiche_lien_parti, email))
        return
    }
    Text(stringResource(R.string.admin_fiche_sans_mot_de_passe))
    val geste = gesteEnLigne(!envoi.enCours)
    BoutonContour(R.string.admin_fiche_recevoir_le_lien, geste.modifier.testTag(ReperesAdmin.FICHE_RECEVOIR_LE_LIEN), actif = geste.actif) {
        envoi.lancer(effacer = true) {
            etat.envoyerLeLien(email)
            parti = true
        }
    }
    envoi.erreur?.let { MessageErreur(it) }
}
