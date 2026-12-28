// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Section
import fr.coprofirst.app.commun.audience.QuestionMesure
import fr.coprofirst.app.commun.audience.TexteEtReponses
import fr.coprofirst.app.commun.audience.phraseEnregistree
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.audience.CheminDuSite
import fr.coprofirst.app.session.audience.ReponseMesure
import kotlinx.coroutines.launch

/**
 * « Vos droits (RGPD) », comme l'iOS (`SectionDroits`) : la politique de confidentialité,
 * la question de la mesure d'audience (#757) — ou, sur une installation plus ancienne, le refus
 * des statistiques de navigation —, leur export et leur effacement. Le refus s'applique
 * sur-le-champ ; un échec remet la case où elle était.
 *
 * ⚠️ Divergence déclarée : l'iOS partage l'export en fichier ; ici il se partage en texte
 * (le JSON servi, mis en forme) — sans fichier écrit ni fournisseur de fichiers à déclarer.
 */
@Composable
fun SectionDroits(
    compte: UserRead,
    installation: Installation,
    service: ServiceProfil,
    /** Après un refus (ou un accord) enregistré : la mesure d'audience le voit aussitôt (#144). */
    relireDroits: suspend () -> Unit = {},
    /** La question de la mesure (#757), qui remplace le refus ; `null` : une installation plus ancienne, le refus d'avant. */
    question: QuestionMesure? = null,
    modifie: (UserRead) -> Unit,
) {
    val couleurs = LocalCouleurs.current
    val contexte = LocalContext.current
    val liens = LocalUriHandler.current
    val portee = rememberCoroutineScope()
    var phrase by remember { mutableStateOf<Phrase?>(null) }
    var export by remember { mutableStateOf<String?>(null) }
    val exportation = rememberEnvoi()
    val accord = rememberEnvoi()
    var effacer by remember { mutableStateOf(false) }
    val refus = compte.optOutTelemetrie == true
    val libelleRefus = stringResource(R.string.profil_refuser_statistiques)

    fun avec(echec: (ErreurService) -> Unit = { phrase = Phrase.Erreur(it) }, geste: suspend () -> Unit) = portee.launch {
        try {
            geste()
        } catch (e: ErreurService) {
            echec(e)
        }
    }

    Section(stringResource(R.string.profil_droits)) {
        // Texte juridique, au mot près du site (`DroitsRgpd.svelte`) ; sa traduction (coprofirst#4203) dit qu'elle ne fait pas foi.
        Note(stringResource(R.string.profil_droits_texte))
        if (LangueDeLInterface.langue != LangueDeLInterface.FRANCAIS) Note(stringResource(R.string.profil_droits_traduction))
        LigneAction(stringResource(R.string.profil_politique), ReperesProfil.DROITS_POLITIQUE) {
            liens.openUri(CheminDuSite.politique(installation))
        }
        if (question != null) {
            Text(
                stringResource(R.string.mesure_titre),
                Modifier.padding(top = Mise.ecart).semantics { heading() },
                style = MaterialTheme.typography.titleMedium, color = couleurs.text,
            )
            // Pas encore lue par la résidence : le compte que le Profil vient de lire la dit.
            TexteEtReponses(question.reponse ?: ReponseMesure.lue(compte), actif = !accord.enCours, Modifier.padding(vertical = Mise.ecart)) { accepte ->
                accord.lancer(echec = { phrase = Phrase.Erreur(it) }) {
                    question.repondre(accepte)
                    phrase = Phrase.Texte(phraseEnregistree(accepte))
                }
            }
            Note(stringResource(R.string.mesure_note))
        } else {
            val enLigne = gesteEnLigne()
            Row(
                enLigne.modifier.fillMaxWidth().heightIn(min = Mise.cible).testTag(ReperesProfil.DROITS_REFUS)
                    .toggleable(value = refus, enabled = enLigne.actif, role = Role.Switch) { valeur ->
                        modifie(compte.copy(optOutTelemetrie = valeur))
                        avec(echec = { e ->
                            modifie(compte)
                            phrase = Phrase.Erreur(e)
                        }) {
                            service.refuserTelemetrie(valeur)
                            relireDroits()
                            phrase = Phrase.Texte(if (valeur) R.string.profil_statistiques_desactivees else R.string.profil_statistiques_reactivees)
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(libelleRefus, color = couleurs.text, modifier = Modifier.weight(1f))
                Switch(checked = refus, onCheckedChange = null, enabled = enLigne.actif)
            }
            Note(stringResource(R.string.profil_statistiques_note))
        }
        val pret = export
        if (pret != null) {
            LigneAction(stringResource(R.string.profil_partager_export), ReperesProfil.DROITS_PARTAGER) {
                val envoi = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_TEXT, pret)
                contexte.startActivity(Intent.createChooser(envoi, null))
            }
        } else {
            val geste = gesteEnLigne(!exportation.enCours)
            LigneAction(stringResource(R.string.profil_exporter), ReperesProfil.DROITS_EXPORTER, actif = geste.actif, modifier = geste.modifier) {
                // La phrase se partage avec les autres gestes de la section : l'échec y va aussi.
                exportation.lancer(echec = { phrase = Phrase.Erreur(it) }) {
                    export = service.exporterTelemetrie()
                    phrase = Phrase.Texte(R.string.profil_export_pret)
                }
            }
        }
        val effacement = gesteEnLigne()
        LigneAction(
            stringResource(R.string.profil_effacer), ReperesProfil.DROITS_EFFACER, detruit = true, actif = effacement.actif, modifier = effacement.modifier,
        ) { effacer = true }
        phrase?.let { Note(it.texte()) }
    }
    if (effacer) {
        ConfirmationDeGeste(
            stringResource(R.string.profil_effacer),
            null,
            stringResource(R.string.profil_oui_effacer),
            null,
            fermer = { effacer = false },
        ) {
            avec {
                service.effacerTelemetrie()
                phrase = Phrase.Texte(R.string.profil_donnees_effacees)
            }
        }
    }
}
