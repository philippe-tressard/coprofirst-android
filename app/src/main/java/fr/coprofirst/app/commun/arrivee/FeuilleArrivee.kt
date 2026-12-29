// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import fr.coprofirst.api.modeles.ArriveeSaisie
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.ChampDate
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.LigneACocher
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.ReponseADeux
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille

/**
 * Les questions sur l'arrivée ou l'achat (`ChampsArrivee.svelte`), au Profil et au conseil, comme l'iOS
 * (`FeuilleArrivee`). Aucune n'est obligatoire — « Enregistrer » ne s'éteint jamais —, aucune n'est cochée d'avance, et
 * une question ne paraît que si la réponse d'avant la rend utile. `parLeConseil` : il répond à la place de la personne,
 * et pose aussi la question de la société. `envoyer` lève une `ErreurService` : la feuille reste ouverte et la dit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeuilleArrivee(
    questions: QuestionsDArrivee,
    lue: ArriveeDeclaree,
    parLeConseil: Boolean,
    fermer: () -> Unit,
    envoyer: suspend (ArriveeSaisie) -> Unit,
) {
    var saisie by remember { mutableStateOf(SaisieArrivee.de(lue)) }
    val envoi = rememberEnvoi()
    val etat = rememberEtatDeFeuille(envoi.enCours)
    FeuilleDeSaisie(envoi, etat, stringResource(if (parLeConseil) R.string.arrivee_fiche else R.string.arrivee_titre), fermer) {
        if (questions.emmenage) {
            QuestionOuiNon(
                if (parLeConseil) R.string.arrivee_a_t_elle_emmenage else R.string.arrivee_emmenagez_vous,
                saisie.emmenage, ReperesArrivee.EMMENAGE,
                aide = if (parLeConseil) null else R.string.arrivee_emmenagez_vous_aide,
            ) { saisie = saisie.copy(emmenage = it) }
        }
        if (questions.achat) {
            QuestionOuiNon(
                if (parLeConseil) R.string.arrivee_a_t_elle_achete else R.string.arrivee_avez_vous_achete,
                saisie.achat, ReperesArrivee.ACHAT,
            ) { saisie = saisie.copy(achat = it) }
        }
        SiUtile(questions.concerneUnBien(saisie.emmenage, saisie.achat)) {
            ChampDate(
                stringResource(questions.libelleDate), saisie.date, ReperesArrivee.DATE,
                vide = R.string.arrivee_non_precise, effacer = { saisie = saisie.copy(date = null) },
            ) { saisie = saisie.copy(date = it) }
            Biens(saisie) { saisie = it }
        }
        SiUtile(questions.achat && saisie.achat == true) {
            if (!lue.ancienInutile) {
                Champ(saisie.ancien, R.string.arrivee_ancien, SaisieArrivee.NOM_MAX, ReperesArrivee.ANCIEN, R.string.arrivee_ancien_aide) {
                    saisie = saisie.copy(ancien = it)
                }
            }
            QuestionOuiNon(R.string.arrivee_est_ce_a_plusieurs, saisie.aPlusieurs, ReperesArrivee.PLUSIEURS) { saisie = saisie.copy(aPlusieurs = it) }
        }
        if (questions.achat && parLeConseil) {
            QuestionOuiNon(R.string.arrivee_en_societe, saisie.enSociete, ReperesArrivee.EN_SOCIETE) { saisie = saisie.copy(enSociete = it) }
            SiUtile(saisie.enSociete == true) {
                Champ(saisie.societe, R.string.arrivee_nom_societe, SaisieArrivee.SOCIETE_MAX, ReperesArrivee.SOCIETE) { saisie = saisie.copy(societe = it) }
            }
        }
        SiUtile(questions.emmenage && saisie.emmenage == true && !lue.interphoneInutile) {
            Champ(
                saisie.interphone, R.string.arrivee_interphone, SaisieArrivee.NOM_MAX, ReperesArrivee.INTERPHONE,
                R.string.arrivee_interphone_aide,
            ) { saisie = saisie.copy(interphone = it) }
        }
        BoutonsFeuille(envoi.enCours, ReperesArrivee.ENREGISTRER, annuler = fermer) {
            envoi.lancer {
                envoyer(saisie.envoyee(questions, avecSociete = parLeConseil))
                etat.hide()
                fermer()
            }
        }
    }
}

/** Ce qu'une réponse rend utile : il se déplie et se replie avec elle. */
@Composable
private fun SiUtile(utile: Boolean, contenu: @Composable () -> Unit) = AnimatedVisibility(utile) {
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) { contenu() }
}

@Composable
private fun Biens(saisie: SaisieArrivee, changer: (SaisieArrivee) -> Unit) {
    val ressources = LocalResources.current
    Text(stringResource(R.string.arrivee_biens), color = LocalCouleurs.current.text)
    NATURES.forEach { nature ->
        val numero = saisie.biens[nature]
        LigneACocher(nature.nom { ressources.getString(it) }, numero != null, Modifier.testTag(ReperesArrivee.bien(nature.value))) {
            changer(saisie.avecBien(nature, it))
        }
        if (numero != null) {
            Champ(
                numero, R.string.arrivee_numero, SaisieArrivee.NUMERO_MAX, ReperesArrivee.numero(nature.value),
                indication = R.string.arrivee_numero_indication, majuscules = KeyboardCapitalization.Characters,
            ) { changer(saisie.copy(biens = saisie.biens + (nature to it))) }
        }
    }
}

/** Une question à deux réponses, sans réponse d'avance : ni oui ni non, ce qu'un interrupteur ne sait pas dire. */
@Composable
private fun QuestionOuiNon(libelle: Int, reponse: Boolean?, repere: String, aide: Int? = null, repondre: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(Mise.proche)) {
        Text(stringResource(libelle), style = MaterialTheme.typography.bodyLarge, color = LocalCouleurs.current.text)
        ReponseADeux(R.string.avis_oui, R.string.avis_non, reponse, { ReperesArrivee.reponse(repere, it) }, repondre = repondre)
        aide?.let { Note(stringResource(it)) }
    }
}

@Composable
private fun Champ(
    valeur: String,
    libelle: Int,
    maximum: Int,
    repere: String,
    aide: Int? = null,
    indication: Int? = null,
    majuscules: KeyboardCapitalization = KeyboardCapitalization.Words,
    changer: (String) -> Unit,
) {
    // L'aide au bord du champ, comme sous une question : `supportingText` la mettrait en retrait (#797).
    Column(verticalArrangement = Arrangement.spacedBy(Mise.proche)) {
        OutlinedTextField(
            value = valeur,
            onValueChange = { changer(it.take(maximum)) },
            label = { Text(stringResource(libelle)) },
            placeholder = indication?.let { { Text(stringResource(it)) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = majuscules),
            modifier = Modifier.fillMaxWidth().testTag(repere),
        )
        aide?.let { Note(stringResource(it)) }
    }
}

/** Les repères des tests d'interface : ceux de l'iOS (coprofirst-ios#837). */
object ReperesArrivee {
    const val EMMENAGE = "arrivee.emmenage"
    const val ACHAT = "arrivee.achat"
    const val DATE = "arrivee.date"
    const val ANCIEN = "arrivee.ancien"
    const val PLUSIEURS = "arrivee.plusieurs"
    const val EN_SOCIETE = "arrivee.enSociete"
    const val SOCIETE = "arrivee.societe"
    const val INTERPHONE = "arrivee.interphone"
    const val ENREGISTRER = "arrivee.enregistrer"
    const val COMPLETER = "arrivee.completer"
    const val ILLISIBLE = "arrivee.illisible"
    const val RATTACHER = "arrivee.rattacher"
    fun reponse(question: String, oui: Boolean) = "$question.${if (oui) "oui" else "non"}"
    fun bien(nature: String) = "arrivee.bien.$nature"
    fun numero(nature: String) = "arrivee.numero.$nature"
    fun ligne(id: Int) = "$SOCIETE.$id"

    // Les lots au seul nom de famille (#771).
    fun lotDuNom(id: Int) = "arrivee.nom.$id"
    const val NOM_ILLISIBLE = "arrivee.nom.illisible"
    const val NOM_RATTACHER = "arrivee.nom.rattacher"
}
