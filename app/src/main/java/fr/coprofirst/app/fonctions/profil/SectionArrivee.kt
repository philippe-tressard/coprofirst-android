// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.StatutUtilisateur
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Section
import fr.coprofirst.app.commun.SqueletteEstompe
import fr.coprofirst.app.commun.arrivee.ArriveeDeclaree
import fr.coprofirst.app.commun.arrivee.FeuilleArrivee
import fr.coprofirst.app.commun.arrivee.LignesDArrivee
import fr.coprofirst.app.commun.arrivee.QuestionsDArrivee
import fr.coprofirst.app.commun.arrivee.SaisieArrivee
import fr.coprofirst.app.commun.arrivee.ServiceMonArrivee
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEnvoi

/**
 * « Votre arrivée ou votre achat » (`MonArrivee.svelte`, coprofirst#4130, #737) : des questions facultatives, données
 * quand on veut, relues, corrigées ou effacées. La section se propose sans insister — ni alerte ni relance —, et ne
 * paraît pas au profil qui n'a pas de question. Elle se lit à part du compte : illisible, le reste du Profil demeure.
 * La société se modifie avec les informations personnelles. `dire` reçoit la phrase d'un geste réussi.
 */
@Composable
internal fun SectionArrivee(service: ServiceMonArrivee, statut: StatutUtilisateur, dire: (Int) -> Unit) {
    val questions = QuestionsDArrivee.de(statut.value)
    if (questions.aucune) return
    val chargeur = rememberChargement({ service.lire() })
    var aRepondre by remember { mutableStateOf<ArriveeDeclaree?>(null) }
    var aEffacer by remember { mutableStateOf(false) }
    val envoi = rememberEnvoi()
    Section(stringResource(R.string.arrivee_titre)) {
        when (val etat = chargeur.etat) {
            EtatChargement.EnCours -> SqueletteEstompe { Note(stringResource(R.string.arrivee_invitation)) }
            is EtatChargement.Echec -> MessageErreur(etat.erreur, reessayer = chargeur::reessayer)
            is EtatChargement.Pret -> {
                val lue = etat.valeur
                MesReponses(lue, questions)
                envoi.erreur?.let { MessageErreur(it) }
                val geste = gesteEnLigne(!envoi.enCours)
                LigneAction(
                    stringResource(if (lue.renseignee) R.string.geste_modifier else R.string.reponses_repondre),
                    ReperesProfil.ARRIVEE_REPONDRE, geste.modifier, actif = geste.actif,
                ) { aRepondre = lue }
                if (lue.renseignee) {
                    LigneAction(
                        stringResource(R.string.arrivee_effacer), ReperesProfil.ARRIVEE_EFFACER, geste.modifier, detruit = true, actif = geste.actif,
                    ) { aEffacer = true }
                }
            }
        }
    }
    aRepondre?.let { lue ->
        FeuilleArrivee(questions, lue, parLeConseil = false, fermer = { aRepondre = null }) { saisie ->
            chargeur.etat = EtatChargement.Pret(service.enregistrer(saisie))
            dire(R.string.arrivee_enregistrees)
        }
    }
    if (aEffacer) {
        ConfirmationDeGeste(
            stringResource(R.string.arrivee_effacer), stringResource(R.string.arrivee_effacer_message), stringResource(R.string.arrivee_effacer),
            ReperesProfil.ARRIVEE_EFFACER_CONFIRMER, fermer = { aEffacer = false },
        ) {
            // Un envoi vide efface tout ; la société, elle, reste avec les informations personnelles.
            envoi.lancer(effacer = true) {
                chargeur.etat = EtatChargement.Pret(service.enregistrer(SaisieArrivee().envoyee(questions, avecSociete = false)))
                dire(R.string.arrivee_effacees)
            }
        }
    }
}

/** Les réponses données, ou l'invitation à répondre. */
@Composable
private fun MesReponses(lue: ArriveeDeclaree, questions: QuestionsDArrivee) {
    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!lue.renseignee) return@Column Note(stringResource(R.string.arrivee_invitation))
        LignesDArrivee(lue, questions, pourLeConseil = false)
        if (lue.traitee) Note(stringResource(R.string.arrivee_traitee))
    }
}
