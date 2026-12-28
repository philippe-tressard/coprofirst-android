// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.ChampSecret
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.ReponseADeux
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.navigation.MoyenDEntree
import fr.coprofirst.app.navigation.ParcoursResidence
import fr.coprofirst.app.session.SessionOuverte

/** Les repères de la revue des moyens d'entrer (#758). */
object ReperesMoyens {
    const val TITRE = "moyens.titre"
    const val MOT_DE_PASSE = "moyens.motDePasse"
    const val ENREGISTRER = "moyens.enregistrer"
    fun reponse(moyen: MoyenDEntree, garder: Boolean) = "moyens.${moyen.cle}." + if (garder) "garder" else "retirer"
}

/**
 * Après une réinitialisation du mot de passe, ce qui ouvre encore le compte sans lui (#758, `RevueMoyensDEntree.svelte`) :
 * ses passkeys, ses comptes Google et Apple, une ligne chacun, à garder ou à retirer. Rien n'est choisi d'avance et le bouton
 * attend une réponse par ligne : un défaut répondrait à la place de la personne. Le nouveau mot de passe est redemandé.
 *
 * Un refus porte la phrase du serveur et relit la liste — elle a pu changer ailleurs — sans perdre les réponses données. Le
 * serveur ne tient rien : « Plus tard » laisse entrer, et la question revient à la connexion suivante.
 */
@Composable
fun PorteMoyensDEntree(session: SessionOuverte, sortie: GestesDeSortie, parcours: ParcoursResidence, avis: AvisDuGeste) {
    val envoi = rememberEnvoi()
    val ressources = LocalResources.current
    var reponses by rememberSaveable { mutableStateOf(mapOf<String, Boolean>()) }
    var motDePasse by remember { mutableStateOf("") }
    PorteDeResidence(
        session, sortie, stringResource(R.string.moyens_titre), ReperesMoyens.TITRE,
        relire = { parcours.relireDroits() != null }, plusTard = { if (!envoi.enCours) parcours.remettreLesMoyens() },
    ) { porte ->
        Text(
            stringResource(R.string.moyens_aide),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalCouleurs.current.text,
            modifier = Modifier.padding(horizontal = porte.marge),
        )
        Chargement(parcours::moyensDEntree, squelette = { Moyens(SQUELETTE, emptyMap(), actif = false) { _, _ -> } }) { moyens, relire ->
            val enregistrer = {
                envoi.lancer(effacer = true, echec = { relire() }) {
                    parcours.repondreAuxMoyens(motDePasse, moyens.associateWith { reponses.getValue(it.cle) })
                    avis.dire(ressources.getString(R.string.moyens_enregistrees))
                }
            }
            val complet = motDePasse.isNotEmpty() && moyens.all { it.cle in reponses }
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Moyens(moyens, reponses, actif = !envoi.enCours) { moyen, garder -> reponses = reponses + (moyen.cle to garder) }
                Note(stringResource(R.string.moyens_consequence), Modifier.padding(horizontal = porte.marge))
                ChampSecret(
                    motDePasse, stringResource(R.string.moyens_mot_de_passe), ReperesMoyens.MOT_DE_PASSE,
                    Modifier.padding(horizontal = Mise.marge), actif = !envoi.enCours, valider = { if (complet) enregistrer() },
                ) { motDePasse = it }
                envoi.erreur?.let { MessageErreur(it, Modifier.padding(horizontal = Mise.marge)) }
                BoutonPlein(
                    R.string.feuille_enregistrer,
                    Modifier.padding(horizontal = Mise.marge).testTag(ReperesMoyens.ENREGISTRER),
                    actif = complet,
                    enCours = envoi.enCours,
                ) { enregistrer() }
            }
        }
    }
}

@Composable
private fun Moyens(moyens: List<MoyenDEntree>, reponses: Map<String, Boolean>, actif: Boolean, repondre: (MoyenDEntree, Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = Mise.marge), verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
        moyens.forEach { moyen -> Carte { Moyen(moyen, reponses[moyen.cle]) { if (actif) repondre(moyen, it) } } }
    }
}

/** Une passkey ou un compte lié : son nom servi, sa dernière connexion, et les deux réponses. */
@Composable
private fun Moyen(moyen: MoyenDEntree, reponse: Boolean?, repondre: (Boolean) -> Unit) {
    val couleurs = LocalCouleurs.current
    val passkey = moyen.genre == MoyenDEntree.Genre.Passkey
    val titre = stringResource(if (passkey) R.string.moyens_passkey else R.string.moyens_compte, moyen.nom)
    val usage = moyen.utiliseLe?.let { stringResource(R.string.moyens_derniere_connexion, FormatsDuSite.dateHeure(it)) }
        ?: stringResource(if (passkey) R.string.moyens_passkey_pas_utilisee else R.string.moyens_compte_pas_utilise)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text(titre, style = MaterialTheme.typography.titleMedium, color = couleurs.text)
            Text(usage, style = MaterialTheme.typography.bodySmall, color = couleurs.textMuted)
        }
        ReponseADeux(
            R.string.moyens_garder, R.string.moyens_retirer, reponse, { ReperesMoyens.reponse(moyen, it) },
            // Deux lignes portent les mêmes mots : le groupe dit laquelle.
            Modifier.selectableGroup().semantics { contentDescription = titre }, repondre,
        )
    }
}

/** Deux lignes factices : la place que la liste prendra. */
private val SQUELETTE = listOf(
    MoyenDEntree(MoyenDEntree.Genre.Passkey, 0, "—", null),
    MoyenDEntree(MoyenDEntree.Genre.Compte, 0, "—", null),
)
