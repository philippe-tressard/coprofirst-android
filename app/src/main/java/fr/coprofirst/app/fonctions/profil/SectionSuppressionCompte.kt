// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.RaisonSuppression
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonPleinDestructif
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Section
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.session.ErreurService

/**
 * « Supprimer mon compte », sous « Vos droits (RGPD) » du Profil — le même geste que le
 * site (`SuppressionCompte.svelte`, coprofirst#2699) et l'iOS (`SectionSuppressionCompte`),
 * ce qu'exige aussi Google Play (suppression demandée depuis l'app) : la personne
 * DEMANDE, l'administration de la résidence traite. Là où l'installation efface aussitôt (`immediat`,
 * coprofirst#4291, #772), le compte se SUPPRIME : l'écran le dit d'abord, puis l'app ferme la session. Le
 * délai et ce qui sera effacé sont SERVIS ; l'app ne les écrit nulle part.
 */
@Composable
fun SectionSuppressionCompte(service: ServiceProfil, compteSupprime: () -> Unit) {
    var etat by remember { mutableStateOf<EtatSuppressionCompte?>(null) }
    var erreur by remember { mutableStateOf<ErreurService?>(null) }
    var lecture by remember { mutableIntStateOf(0) }
    var formulaire by remember { mutableStateOf(false) }
    val retrait = rememberEnvoi()
    var phrase by remember { mutableStateOf<Phrase?>(null) }
    LaunchedEffect(lecture) {
        try {
            etat = service.etatSuppression()
            erreur = null
        } catch (e: ErreurService) {
            erreur = e
        }
    }
    Section(stringResource(R.string.profil_supprimer_compte)) {
        val lu = etat
        val demande = lu?.demande
        when {
            erreur != null -> Note(stringResource(R.string.profil_suppression_illisible, erreur!!.phrase()))
            // Un statut inconnu de l'app (#446) : la demande se dit, sans geste à offrir.
            demande != null && demande.inconnue -> Note(demandeEnvoyee(demande) + " ${ReplisServis.ETAT}.", Modifier.testTag(ReperesProfil.SUPPRESSION_INCONNUE))
            demande != null -> {
                Note(demandeEnvoyee(demande))
                LigneAction(stringResource(R.string.profil_retirer_demande), ReperesProfil.SUPPRESSION_RETIRER, actif = !retrait.enCours) {
                    // La phrase se partage avec la demande : l'échec y va aussi.
                    retrait.lancer(echec = { phrase = Phrase.Erreur(it) }) {
                        service.retirerDemandeSuppression()
                        phrase = Phrase.Texte(R.string.profil_demande_retiree)
                        lecture++
                    }
                }
            }
            lu != null -> {
                Note(if (lu.immediat) stringResource(R.string.profil_suppression_immediate) else invitation(lu.delaiJours))
                LigneAction(
                    stringResource(if (lu.immediat) R.string.profil_supprimer_compte else R.string.profil_demander_suppression),
                    ReperesProfil.SUPPRESSION_DEMANDER,
                    detruit = true,
                ) {
                    formulaire = true
                }
            }
            else -> CircularProgressIndicator(Modifier.padding(8.dp).align(Alignment.CenterHorizontally))
        }
        phrase?.let { Note(it.texte()) }
    }
    val lu = etat
    if (formulaire && lu != null) {
        FeuilleSuppression(lu, fermer = { formulaire = false }) { saisie ->
            when (service.demanderSuppression(saisie)) {
                // Rien ne se relit : le serveur a fermé la session avec le compte.
                IssueSuppression.Efface -> compteSupprime()
                IssueSuppression.Conserve -> phrase = Phrase.Texte(R.string.profil_suppression_demonstration)
                IssueSuppression.Demandee -> {
                    phrase = Phrase.Texte(R.string.profil_demande_suppression_envoyee)
                    lecture++
                }
            }
        }
    }
}

@Composable
private fun demandeEnvoyee(demande: DemandeSuppressionCompte): String =
    stringResource(R.string.profil_suppression_envoyee_le, FormatsDuSite.date(demande.creeLe)) +
        (demande.delaiJours?.let { " " + pluralStringResource(R.plurals.profil_traitee_sous, it, it) } ?: "")

@Composable
private fun invitation(delai: Int?): String =
    stringResource(R.string.profil_suppression_invitation) +
        (delai?.let { pluralStringResource(R.plurals.profil_invitation_delai, it, it) } ?: ".")

/**
 * La confirmation, comme l'iOS (`DemandeSuppressionFeuille`) : ce qui sera effacé (les
 * phrases servies), le mot de passe, un motif facultatif. Un refus du serveur (« Mot de
 * passe incorrect. ») s'affiche dans la feuille, qui reste ouverte. L'effacement immédiat propose en
 * plus une raison servie, et son geste est un bouton plein sous la saisie : son libellé, « définitivement »
 * compris, se couperait dans la barre.
 */
@Composable
private fun FeuilleSuppression(etat: EtatSuppressionCompte, fermer: () -> Unit, demander: suspend (SaisieSuppression) -> Unit) {
    var motDePasse by remember { mutableStateOf("") }
    var motif by remember { mutableStateOf("") }
    var raison by remember { mutableStateOf<RaisonSuppression?>(null) }
    val envoi = rememberEnvoi()
    val envoyer = {
        envoi.lancer {
            demander(SaisieSuppression(motDePasse, motif, raison, etat.immediat))
            fermer()
        }
    }
    FeuilleProfil(
        titre = stringResource(R.string.profil_supprimer_compte),
        fermer = fermer,
        geste = if (etat.immediat) {
            null
        } else {
            GesteDeFeuille(stringResource(R.string.profil_confirmer_demande), ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER, motDePasse.isNotEmpty(), envoi.enCours) { envoyer() }
        },
        enCours = envoi.enCours,
    ) {
        Section(titre = null) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                etat.consequences.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        SecretProfil(motDePasse, stringResource(R.string.profil_mot_de_passe_confirmer), ReperesProfil.FEUILLE_SUPPRESSION_MOT_DE_PASSE) { motDePasse = it }
        if (etat.immediat) {
            Choix(
                libelle = stringResource(R.string.profil_raison_facultative),
                choix = listOf(null to stringResource(R.string.profil_raison_non_precisee)) + etat.raisons.map { it.code to it.libelle },
                choisi = raison,
                repere = ReperesProfil.FEUILLE_SUPPRESSION_RAISON,
            ) { raison = it }
        }
        ChampProfil(
            motif,
            stringResource(if (etat.immediat) R.string.profil_commentaire_facultatif else R.string.profil_motif_facultatif),
            ReperesProfil.FEUILLE_SUPPRESSION_MOTIF,
            lignes = 2,
        ) { motif = it }
        if (etat.immediat) Note(stringResource(R.string.profil_suppression_transmis), Modifier.padding(horizontal = Mise.marge + 4.dp))
        envoi.erreur?.let { MessageErreur(it, Modifier.fillMaxWidth().padding(horizontal = Mise.marge)) }
        if (etat.immediat) {
            val geste = gesteEnLigne(motDePasse.isNotEmpty())
            BoutonPleinDestructif(
                stringResource(R.string.profil_supprimer_definitivement),
                geste.modifier.fillMaxWidth().padding(horizontal = Mise.marge).testTag(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER),
                actif = geste.actif,
                enCours = envoi.enCours,
            ) { envoyer() }
        }
    }
}
