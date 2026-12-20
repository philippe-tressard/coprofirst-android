// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.PropositionReclassement
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.lecture.Lecture
import fr.coprofirst.app.commun.texte.phraseEnGras

/**
 * La proposition de reclassement d'un dossier Bug (coprofirst#3733) : l'éditeur juge qu'il ne
 * parle pas du site mais de la copropriété, et propose une catégorie. Servie à l'auteur seul
 * (`GET /tickets/{id}/reclassement`) : la catégorie, son libellé SERVI, et « qui lira » le dossier
 * reclassé (`lecture`, la pastille servie avec les dossiers).
 */
data class PropositionDeReclassement(val categorie: String, val libelle: String, val lecture: Lecture) {
    companion object {
        fun depuis(p: PropositionReclassement) = PropositionDeReclassement(p.categorie, p.libelle, Lecture.depuis(p.lecture))
    }
}

/**
 * L'encart de la proposition, comme le site (`PropositionReclassement.svelte`) : sous le fil de la
 * carte, au-dessus des messages. L'auteur décide : « Reclasser » le fait lire comme les autres
 * dossiers de la catégorie ; « Garder privé » le clôt. Chaque bouton passe par sa confirmation ;
 * la décision faite, l'encart part et la fiche se relit (le dossier, son fil, ses messages) — aucune
 * phrase de succès, le site n'en dit pas. Un échec se dit DANS l'encart, sous les phrases, comme
 * l'iOS (`reclassement.echec`), jusqu'au geste suivant ; le site le dit par un toast.
 */
@Composable
internal fun EncartReclassement(affaire: DetailAffaire, service: ServiceAffaires, recharger: () -> Unit) {
    val proposition = affaire.reclassement ?: return
    val envoi = rememberEnvoi()
    // Les deux boutons s'éteignent le temps de l'envoi, comme le site ; la décision rendue, l'encart part
    // sans attendre la relecture : un second toucher vaudrait un 404.
    var decidee by remember(proposition) { mutableStateOf(false) }
    var aConfirmer by remember(proposition) { mutableStateOf<Boolean?>(null) }
    if (decidee) return
    val couleurs = LocalCouleurs.current
    val geste = gesteEnLigne(!envoi.enCours)
    EncartAvertissement(Modifier.testTag(ReperesAffaires.RECLASSEMENT)) {
        Text(
            stringResource(R.string.reclassement_proposition, proposition.libelle),
            style = MaterialTheme.typography.bodyMedium, color = couleurs.warningTexte,
        )
        Text(
            phraseEnGras(stringResource(R.string.reclassement_lu_par, proposition.lecture.titre), proposition.lecture.titre),
            Modifier.testTag(ReperesAffaires.RECLASSEMENT_LECTURE),
            style = MaterialTheme.typography.bodyMedium, color = couleurs.warningTexte,
        )
        AnimatedVisibility(visible = envoi.erreur != null) {
            envoi.erreur?.let { MessageErreur(it, Modifier.testTag(ReperesAffaires.RECLASSEMENT_ECHEC)) }
        }
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BoutonPlein(
                stringResource(R.string.reclassement_reclasser_en, proposition.libelle),
                geste.modifier.testTag(ReperesAffaires.RECLASSER), actif = geste.actif,
            ) { aConfirmer = true }
            BoutonContour(R.string.reclassement_garder, geste.modifier.testTag(ReperesAffaires.GARDER_PRIVE), actif = geste.actif) {
                aConfirmer = false
            }
        }
    }
    aConfirmer?.let { accepter ->
        ConfirmationDeGeste(
            stringResource(if (accepter) R.string.reclassement_question else R.string.reclassement_garder_question),
            if (accepter) {
                stringResource(R.string.reclassement_engage, proposition.libelle, proposition.lecture.titre)
            } else {
                stringResource(R.string.reclassement_garder_engage)
            },
            stringResource(if (accepter) R.string.reclassement_confirmer else R.string.reclassement_garder),
            ReperesAffaires.CONFIRMER_RECLASSEMENT,
            fermer = { aConfirmer = null },
            danger = false,
        ) {
            envoi.lancer(effacer = true) {
                service.decider(affaire.id, accepter)
                decidee = true
                recharger()
            }
        }
    }
}
