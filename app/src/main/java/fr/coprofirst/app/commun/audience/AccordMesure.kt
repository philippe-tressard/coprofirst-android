// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.audience

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.audience.CheminDuSite
import fr.coprofirst.app.session.audience.ReponseMesure

/** Les repères de la question — les identifiants d'accessibilité de l'iOS (#536). */
object ReperesMesure {
    const val OUI = "mesure.oui"
    const val NON = "mesure.non"
    const val FERMER = "mesure.fermer"
    const val PLUS_TARD = "mesure.plusTard"
    const val REPOSEE = "mesure.reposee"
    const val POLITIQUE = "mesure.politique"
}

/**
 * La question de la mesure d'audience, telle que la résidence la pose (#757) : la réponse donnée (`null` : pas encore lue)
 * et le geste qui l'enregistre. `anonyme` : « Non » compte sans le nom, et le texte le dit (#769) ; `reposee` : la personne
 * avait répondu à l'ancien ; `plusTard` : la remet à la connexion suivante, `null` si l'installation ne sait pas le faire.
 */
class QuestionMesure(
    val reponse: ReponseMesure?,
    val anonyme: Boolean = false,
    val reposee: Boolean = false,
    val plusTard: (() -> Unit)? = null,
    val repondre: suspend (accepte: Boolean) -> Unit,
)

/**
 * « Vos droits (RGPD) », écrit une fois (`TexteDroitsRgpd.svelte`) : au Profil, et sous la question de l'ouverture. Texte
 * juridique, au mot près du site ; sa traduction (coprofirst#4203) dit qu'elle ne fait pas foi.
 */
@Composable
fun TexteDesDroits() {
    Note(stringResource(R.string.profil_droits_texte))
    if (LangueDeLInterface.langue != LangueDeLInterface.FRANCAIS) Note(stringResource(R.string.profil_droits_traduction))
}

/** La phrase du site, la réponse enregistrée (`AccordMesure.svelte`). */
fun phraseEnregistree(accepte: Boolean, anonyme: Boolean): Int = when {
    accepte -> R.string.mesure_accord_enregistre
    anonyme -> R.string.mesure_anonyme_enregistre
    else -> R.string.mesure_refus_enregistre
}

/**
 * La question et ses deux réponses, comme `AccordMesureView` de l'iOS : la même à l'ouverture et au Profil, au mot près du
 * site. « Oui » et « Non » ont la même apparence et rien n'est choisi d'avance : refuser est aussi simple qu'accepter
 * (RGPD art. 7-3) — jamais un `BoutonPlein` ici. La réponse donnée se coche.
 */
@Composable
fun TexteEtReponses(donnee: ReponseMesure?, anonyme: Boolean, actif: Boolean, modifier: Modifier = Modifier, repondre: (accepte: Boolean) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TexteDeLaQuestion(anonyme)
        Reponses(donnee?.accepte, anonyme, actif, repondre)
    }
}

@Composable
private fun TexteDeLaQuestion(anonyme: Boolean) {
    val couleurs = LocalCouleurs.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.mesure_question), color = couleurs.text)
        Text(stringResource(if (anonyme) R.string.mesure_suites_anonyme else R.string.mesure_suites), color = couleurs.text)
        // À quoi sert un Oui, sans presser (coprofirst#4255) : les deux réponses gardent leur poids.
        Text(stringResource(R.string.mesure_raison), color = couleurs.text)
    }
}

@Composable
private fun Reponses(accepte: Boolean?, anonyme: Boolean, actif: Boolean, repondre: (accepte: Boolean) -> Unit) {
    val groupe = stringResource(R.string.mesure_votre_reponse)
    Column(Modifier.semantics { contentDescription = groupe }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Reponse(if (anonyme) R.string.mesure_oui_nom else R.string.mesure_oui, ReperesMesure.OUI, accepte == true, actif) { repondre(true) }
        Reponse(if (anonyme) R.string.mesure_non_anonyme else R.string.mesure_non, ReperesMesure.NON, accepte == false, actif) { repondre(false) }
    }
}

@Composable
private fun Reponse(libelle: Int, repere: String, donnee: Boolean, actif: Boolean, choisir: () -> Unit) {
    val geste = gesteEnLigne(actif)
    BoutonContour(libelle, geste.modifier.testTag(repere).semantics { selected = donnee }, actif = geste.actif, retenu = donnee, onClick = choisir)
}

/**
 * La question posée à l'ouverture de la résidence, quand le parcours le dit (`posee`). La fermer n'est pas répondre, « Plus tard » non plus (#769). Rien
 * n'y est coché, même quand elle revient à qui avait répondu. La réponse enregistrée se dit par `avis`, celui de la page dessous : la fenêtre s'est fermée.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FenetreMesure(question: QuestionMesure, posee: Boolean, installation: Installation, avis: AvisDuGeste, fermer: () -> Unit) {
    val envoi = rememberEnvoi()
    val ressources = LocalResources.current
    val site = LocalUriHandler.current
    if (!posee) return
    FeuilleDeSaisie(
        envoi, rememberEtatDeFeuille(envoi.enCours), stringResource(R.string.mesure_titre), fermer,
        actionTitre = {
            TextButton(onClick = fermer, Modifier.testTag(ReperesMesure.FERMER), enabled = !envoi.enCours) { Text(stringResource(R.string.mesure_fermer)) }
        },
        // Les deux réponses se voient d'emblée, même sur un petit écran : le texte défile au-dessus d'elles, comme au site.
        piedFixe = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Reponses(accepte = null, question.anonyme, actif = !envoi.enCours) { accepte ->
                    envoi.lancer {
                        question.repondre(accepte)
                        avis.dire(ressources.getString(phraseEnregistree(accepte, question.anonyme)))
                    }
                }
                question.plusTard?.let { remettre ->
                    TextButton(onClick = remettre, Modifier.testTag(ReperesMesure.PLUS_TARD), enabled = !envoi.enCours) { Text(stringResource(R.string.garde_plus_tard)) }
                }
            }
        },
    ) {
        if (question.reposee) {
            Text(stringResource(R.string.mesure_reposee), Modifier.testTag(ReperesMesure.REPOSEE), color = LocalCouleurs.current.text, fontWeight = FontWeight.Bold)
        }
        TexteDeLaQuestion(question.anonyme)
        // Ce que la personne peut exiger, là où elle décide.
        Text(
            stringResource(R.string.profil_droits),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text,
        )
        TexteDesDroits()
        TextButton(onClick = { site.openUri(CheminDuSite.politique(installation)) }, Modifier.testTag(ReperesMesure.POLITIQUE)) {
            Text(stringResource(R.string.profil_politique))
        }
    }
}
