// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.ChampDate
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.LigneACocher
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.commun.texte.TexteDuSite
import kotlinx.coroutines.launch

/** Les repères des feuilles, ceux de l'iOS. */
object ReperesFeuilles {
    const val REPONDRE_TEXTE = "repondre.texte"
    const val REPONDRE_ENVOYER = "repondre.envoyer"
    const val SUITE_TEXTE = "suite.texte"
    const val SUITE_ENREGISTRER = "suite.enregistrer"
    const val SUITE_STAND_BY = "suite.standby"
    const val SUITE_REPRISE = "suite.standby.reprise"
    const val SUITE_FIN = "suite.fin"
    fun suiteEtat(code: String) = "suite.etat.$code"
}

/**
 * Une feuille de saisie d'une affaire : son titre, l'erreur d'un envoi (la phrase du
 * serveur), ses champs, puis `BoutonsFeuille`. `envoyer` lève une `ErreurService` pour dire
 * l'échec ; sur un succès, la feuille se ferme. `retenue` : la fermer se confirme ailleurs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleAffaire(
    @StringRes titre: Int,
    @StringRes verbe: Int,
    repere: String,
    prete: Boolean,
    fermer: () -> Unit,
    envoyer: suspend () -> Unit,
    retenue: Boolean = false,
    demanderAbandon: () -> Unit = fermer,
    champs: @Composable ColumnScope.() -> Unit,
) {
    val envoi = rememberEnvoi()
    val etat = rememberEtatDeFeuille(envoi.enCours, retenue)
    val portee = rememberCoroutineScope()
    val annuler: () -> Unit = {
        when {
            envoi.enCours -> Unit // la fermer annulerait l'envoi (#504)
            retenue -> demanderAbandon()
            else -> portee.launch { etat.hide(); fermer() }
        }
    }
    FeuilleDeSaisie(envoi, etat, stringResource(titre), annuler) {
        champs()
        BoutonsFeuille(envoi.enCours, repere, annuler, libelle = verbe, actif = prete) {
            envoi.lancer {
                envoyer()
                etat.hide()
                fermer()
            }
        }
    }
}

/**
 * « Répondre », comme l'iOS (`RepondreFeuille`) : un message du fil de l'affaire.
 *
 * Et sa CORRECTION, « Modifier mon message » (`corrige`, #281) : la même feuille, partie du
 * texte servi ; elle n'enregistre qu'un changement. Elle ne s'ouvre que sur un texte que
 * l'app réécrit sans rien perdre (`MessageAffaire.contenuSaisi`).
 */
@Composable
internal fun FeuilleRepondre(
    affaire: DetailAffaire,
    service: ServiceAffaires,
    fermer: () -> Unit,
    corrige: MessageAffaire? = null,
    envoyee: () -> Unit,
) {
    var texte by rememberSaveable(corrige?.id) { mutableStateOf(corrige?.contenuSaisi.orEmpty()) }
    val focus = remember { FocusRequester() }
    val change = corrige == null || TexteDuSite.html(texte.trim()) != corrige.contenu
    FeuilleAffaire(
        if (corrige == null) R.string.geste_repondre else R.string.historique_titre_correction,
        if (corrige == null) R.string.nouvelle_envoyer else R.string.feuille_enregistrer,
        ReperesFeuilles.REPONDRE_ENVOYER, texte.isNotBlank() && change, fermer,
        envoyer = {
            if (corrige == null) service.repondre(affaire.id, texte) else service.corrigerMessage(affaire.id, corrige.id, texte)
            envoyee()
        },
    ) {
        Text(affaire.titre, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        OutlinedTextField(
            texte, { texte = it }, Modifier.fillMaxWidth().focusRequester(focus).testTag(ReperesFeuilles.REPONDRE_TEXTE),
            label = { Text(stringResource(R.string.repondre_votre_reponse)) }, minLines = 5,
        )
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

/**
 * « Ajouter une suite », comme l'iOS (`SuiteFeuille`) : le Suivi d'abord — l'état courant
 * choisi ; le garder fait de l'entrée un commentaire —, puis le commentaire, requis s'il est seul.
 *
 * Et sa CORRECTION, « Modifier la suite » (`corrigee`) : la même feuille, partie de l'entrée ;
 * seul ce qui a changé part (`CorrectionSuite`), et un texte mis en forme sur le site se
 * montre sans se modifier. `nonSuivie` reçoit ce que l'affaire n'a pas suivi, AVANT `envoyee`.
 */
@Composable
internal fun FeuilleSuite(
    affaire: DetailAffaire,
    service: ServiceAffaires,
    fermer: () -> Unit,
    corrigee: SuiteAffaire? = null,
    nonSuivie: (IssueCorrection) -> Unit = {},
    pause: PauseDeSuite? = null,
    envoyee: (changeEtat: Boolean) -> Unit,
) {
    var saisie by remember(affaire.id, corrigee?.id) {
        mutableStateOf(corrigee?.let { SaisieSuite.corrigeant(it, affaire) } ?: SaisieSuite(affaire.statut, pause = pause, fin = FinDeDossier.de(affaire)))
    }
    val proposes = remember(affaire) { SaisieSuite.etats(affaire) }
    // En correction, le Suivi ne se montre que si la liste sait dire les deux états de l'entrée.
    val etats = if (corrigee == null || saisie.suiviCorrigeable(proposes.map { it.code })) proposes else emptyList()
    val prete = corrigee?.let { saisie.prete(it, affaire) } ?: saisie.prete
    FeuilleAffaire(
        if (corrigee == null) R.string.suite_titre else R.string.historique_titre_correction,
        R.string.feuille_enregistrer, ReperesFeuilles.SUITE_ENREGISTRER, prete, fermer,
        envoyer = {
            if (corrigee != null) {
                service.corrigerSuite(affaire.id, corrigee.id, saisie.correction(corrigee, affaire))?.let(nonSuivie)
            } else {
                service.ajouterSuite(affaire.id, saisie)
            }
            envoyee(saisie.changeEtat)
        },
    ) {
        if (etats.isNotEmpty()) {
            Libelle(stringResource(R.string.suite_suivi), Modifier.semantics { heading() })
            Column(Modifier.selectableGroup()) {
                etats.forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().selectable(saisie.statut == e.code, role = Role.RadioButton) { saisie = saisie.choisir(e.code) }
                            .padding(vertical = 4.dp).testTag(ReperesFeuilles.suiteEtat(e.code)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(saisie.statut == e.code, onClick = null)
                        Text(e.libelle, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyLarge, color = LocalCouleurs.current.text)
                    }
                }
            }
            val pied = when {
                corrigee != null && saisie.changeEtat -> R.string.historique_etat_donne
                corrigee != null -> R.string.historique_etat_d_avant
                saisie.changeEtat -> R.string.suite_changera
                else -> R.string.suite_garder
            }
            Text(stringResource(pied), style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted)
        }
        saisie.finMontree?.let { fin ->
            ChampDate(
                stringResource(R.string.date_fin), fin.choisie, ReperesFeuilles.SUITE_FIN, minimum = fin.ouverture, maximum = FinDeDossier.dernierJour(),
            ) { saisie = saisie.copy(fin = fin.copy(choisie = it)) }
        }
        saisie.pauseMontree(affaire.referentiels)?.let { CocheStandBy(it) { neuve -> saisie = saisie.copy(pause = neuve) } }
        Libelle(stringResource(R.string.suite_commentaire), Modifier.semantics { heading() })
        val fige = corrigee?.contenu?.takeIf { corrigee.contenuSaisi == null }
        if (fige != null) {
            // Un texte mis en forme sur le site : le réenregistrer le perdrait.
            Text(TexteDuSite.riche(fige), style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)
            Text(stringResource(TexteDuSite.MISE_EN_FORME_AU_SITE), style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted)
        } else {
            OutlinedTextField(
                saisie.contenu, { saisie = saisie.copy(contenu = it) }, Modifier.fillMaxWidth().testTag(ReperesFeuilles.SUITE_TEXTE),
                placeholder = { Text(stringResource(if (saisie.texteRequis) R.string.suite_commentaire_indication else R.string.suite_mot_facultatif)) },
                minLines = 4,
            )
        }
    }
}

/** « En stand-by », et son jour de reprise dès qu'elle est cochée (`CaseStandBy` du site). */
@Composable
private fun CocheStandBy(pause: PauseDeSuite, changer: (PauseDeSuite) -> Unit) {
    LigneACocher(stringResource(R.string.suite_stand_by), pause.cochee, Modifier.testTag(ReperesFeuilles.SUITE_STAND_BY)) {
        changer(pause.copy(cochee = it))
    }
    AnimatedVisibility(pause.cochee) {
        ChampDate(
            stringResource(R.string.suite_date_reprise), pause.reprise, ReperesFeuilles.SUITE_REPRISE,
            minimum = PauseDeSuite.premierJour(),
        ) { changer(pause.copy(reprise = it)) }
    }
}
