// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.ApercuCanal
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.TexteRiche
import fr.coprofirst.app.commun.texte.lignesDuCourriel
import fr.coprofirst.app.commun.texte.Separateur

/** Les repères de l'aperçu d'un envoi (#812). */
object ReperesApercu {
    fun canal(rang: Int) = "apercu.canal.$rang"
}

/**
 * Voir ce qui partira avant de confirmer (`ApercuDiffusion.svelte`, #812) : chaque courriel rendu par le serveur avec les fonctions de
 * l'envoi, à qui il part, et ce qui ne partira pas, avec son motif. Rien n'est composé ici. « Annuler » revient à la saisie, intacte.
 * `sansEnvoi` : le verbe du bouton quand rien ne peut partir. Tant que l'aperçu n'est pas lu, rien ne se confirme.
 *
 * ⚠️ Divergence déclarée (définitive) : le site montre le courriel dans son gabarit, au fond d'un cadre cloisonné ; l'app en montre
 * les mots, l'objet et les destinataires, par son lecteur de texte riche — aucune vue web n'y charge ni n'exécute rien.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeuilleApercu(
    chargeur: Chargeur<List<ApercuCanal>>,
    envoi: Envoi,
    @StringRes sansEnvoi: Int,
    repere: String,
    fermer: () -> Unit,
    envoyer: (List<ApercuCanal>) -> Unit,
) {
    val lus = (chargeur.etat as? EtatChargement.Pret)?.valeur
    FeuilleDeSaisie(
        envoi, rememberEtatDeFeuille(envoi.enCours), stringResource(R.string.apercu_avant), fermer,
        piedFixe = {
            val verbe = if (lus == null || lus.any { it.actif }) R.string.apercu_confirmer else sansEnvoi
            BoutonsFeuille(envoi.enCours, repere, fermer, libelle = verbe, actif = lus != null, enCours = R.string.envoi_en_cours) { lus?.let(envoyer) }
        },
    ) {
        Note(stringResource(R.string.apercu_intro))
        when (val etat = chargeur.etat) {
            EtatChargement.EnCours -> Precision(stringResource(R.string.apercu_composition))
            is EtatChargement.Echec -> MessageErreur(etat.erreur, reessayer = chargeur::reessayer)
            is EtatChargement.Pret -> etat.valeur.forEachIndexed { rang, canal -> UnCanal(canal, Modifier.testTag(ReperesApercu.canal(rang))) }
        }
    }
}

@Composable
private fun UnCanal(canal: ApercuCanal, modifier: Modifier) = Carte(modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowCapsules {
            Nom(if (canal.canal == COURRIEL) stringResource(R.string.admin_fiche_email) else ReplisServis.TYPE)
            if (canal.actif) {
                PastilleTeinte(stringResource(R.string.apercu_partira), "badge-green", compacte = true)
            } else {
                PastilleTeinte(stringResource(R.string.apercu_ne_partira_pas), "badge-red", compacte = true)
            }
        }
        if (canal.actif) {
            LigneFiche(stringResource(R.string.apercu_a), canal.destinataires.orEmpty().joinToString(Separateur.point))
        } else {
            canal.inactifMotif?.let { Precision(it) }
        }
        canal.ecartes?.takeIf { it.isNotEmpty() }?.let { ecartes ->
            EncartAvertissement {
                Note(stringResource(R.string.apercu_rien), couleur = LocalCouleurs.current.warningTexte, fort = true)
                ecartes.forEach { Note(it.qui + Separateur.tiret + it.motif, couleur = LocalCouleurs.current.warningTexte) }
            }
        }
        if (canal.actif) {
            canal.sujet?.let { LigneFiche(stringResource(R.string.apercu_objet), it) }
            TexteRiche(canal.corpsHtml?.let(::lignesDuCourriel) ?: canal.texte.orEmpty(), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Le canal servi d'un courriel. */
private const val COURRIEL = "email"
