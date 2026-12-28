// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.audience

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.FeuilleDeSaisie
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
}

/**
 * La question de la mesure d'audience, telle que la résidence la pose (#757) : la réponse donnée (`null` : pas encore lue)
 * et le geste qui l'enregistre. `null` là où l'installation ne la pose pas — le Profil garde alors son refus.
 */
class QuestionMesure(val reponse: ReponseMesure?, val repondre: suspend (accepte: Boolean) -> Unit)

/** La phrase du site, la réponse enregistrée (`AccordMesure.svelte`). */
fun phraseEnregistree(accepte: Boolean): Int = if (accepte) R.string.mesure_accord_enregistre else R.string.mesure_refus_enregistre

/**
 * La question et ses deux réponses, comme `AccordMesureView` de l'iOS : la même à l'ouverture et au Profil, au mot près du
 * site. « Oui » et « Non » ont la même apparence et rien n'est choisi d'avance : refuser est aussi simple qu'accepter
 * (RGPD art. 7-3) — jamais un `BoutonPlein` ici. La réponse donnée se coche.
 */
@Composable
fun TexteEtReponses(donnee: ReponseMesure?, actif: Boolean, modifier: Modifier = Modifier, repondre: (accepte: Boolean) -> Unit) {
    val groupe = stringResource(R.string.mesure_votre_reponse)
    val couleurs = LocalCouleurs.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.mesure_question), color = couleurs.text)
        Text(stringResource(R.string.mesure_suites), color = couleurs.text)
        Column(Modifier.semantics { contentDescription = groupe }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Reponse(R.string.mesure_oui, ReperesMesure.OUI, donnee == ReponseMesure.OUI, actif) { repondre(true) }
            Reponse(R.string.mesure_non, ReperesMesure.NON, donnee == ReponseMesure.NON, actif) { repondre(false) }
        }
    }
}

@Composable
private fun Reponse(libelle: Int, repere: String, donnee: Boolean, actif: Boolean, choisir: () -> Unit) {
    val geste = gesteEnLigne(actif)
    BoutonContour(libelle, geste.modifier.testTag(repere).semantics { selected = donnee }, actif = geste.actif, retenu = donnee, onClick = choisir)
}

/**
 * La question posée à l'ouverture de la résidence, tant que le compte n'y a pas répondu (`posee`). La fermer n'est pas
 * répondre. Elle reste composée après la réponse : c'est elle qui la dit, par l'avis du bas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FenetreMesure(question: QuestionMesure?, posee: Boolean, installation: Installation, fermer: () -> Unit) {
    val envoi = rememberEnvoi()
    val avis = remember { AvisDuGeste() }
    val ressources = LocalResources.current
    val site = LocalUriHandler.current
    AvisEphemere(avis, Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = BARRE)) {}
    if (question == null || !posee) return
    FeuilleDeSaisie(
        envoi, rememberEtatDeFeuille(envoi.enCours), stringResource(R.string.mesure_titre), fermer,
        actionTitre = {
            TextButton(onClick = fermer, Modifier.testTag(ReperesMesure.FERMER), enabled = !envoi.enCours) { Text(stringResource(R.string.mesure_fermer)) }
        },
    ) {
        TexteEtReponses(question.reponse, actif = !envoi.enCours) { accepte ->
            envoi.lancer {
                question.repondre(accepte)
                avis.dire(ressources.getString(phraseEnregistree(accepte)))
            }
        }
        TextButton(onClick = { site.openUri(CheminDuSite.politique(installation)) }) { Text(stringResource(R.string.mesure_politique)) }
    }
}

/** La barre du bas (`NavigationBar`) : l'avis se pose au-dessus d'elle, comme ceux des écrans. */
private val BARRE = 80.dp
