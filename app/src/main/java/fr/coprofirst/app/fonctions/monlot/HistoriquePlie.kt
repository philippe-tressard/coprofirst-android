// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.texte.Separateur

/** Une section repliée d'abord (`SectionRepliee.svelte`) : l'écran s'ouvre pour agir, pas pour relire. */
@Composable
fun SectionPliee(titre: String, repere: String, contenu: @Composable () -> Unit) {
    var ouvert by rememberSaveable { mutableStateOf(false) }
    Column {
        EnTeteDepliable(ouvert, titre, { ouvert = !ouvert }, Modifier.testTag(repere)) {
            Row(Modifier.weight(1f)) { TitreDeBloc(titre) }
        }
        AnimatedVisibility(ouvert) { contenu() }
    }
}

/**
 * Un historique plié (`HistoriquePlie.svelte`, coprofirst#3974) : celui d'un bail, celui de ses badges. Il se lit à CHAQUE
 * dépliage — un geste fait entre-temps doit s'y lire —, et son échec se dit, sans passer pour vide.
 */
@Composable
fun <T> HistoriquePlie(titre: Int, vide: Int, repere: String, charger: suspend () -> List<T>, ligne: @Composable (T) -> Unit) {
    SectionPliee(stringResource(titre), repere) {
        Chargement(charger = charger, squelette = { LigneFiche(stringResource(R.string.squelette_libelle), stringResource(R.string.squelette_valeur)) }) { lignes, _ ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (lignes.isEmpty()) Discret(stringResource(vide))
                lignes.forEach { ligne(it) }
            }
        }
    }
}

/**
 * « 📁 Historique du bail » : ce qui s'y est fait, par qui, quand (coprofirst#3974, #676).
 *
 * Divergence déclarée (d'étape, coprofirst-ios#767) : l'iOS n'a pas encore l'historique d'un bail, ni ceux des baux
 * supprimés, ni tous les baux du locataire.
 */
@Composable
fun HistoriqueDuBail(bail: Int, historique: HistoriqueDesBaux) = HistoriquePlie(
    R.string.monlot_historique_bail, R.string.monlot_historique_bail_vide, ReperesMonLot.historiqueDuBail(bail),
    charger = { historique.duBail(bail) },
) { UnGeste(it) }

/**
 * « 📁 Baux supprimés » (`BauxSupprimes.svelte`), aux Archives : un bail supprimé n'a plus de carte où lire ce qui s'y est
 * fait. Se tait quand il n'y en a aucun ; un échec se dit. `baux` : la liste, dont chaque changement le fait relire.
 */
@Composable
fun BauxSupprimes(historique: HistoriqueDesBaux, baux: List<Bail>) {
    val lecture = rememberChargement({ historique.supprimes() }, baux)
    when (val etat = lecture.etat) {
        EtatChargement.EnCours -> Unit
        is EtatChargement.Echec -> {
            Discret(stringResource(R.string.monlot_baux_supprimes_illisibles))
            MessageErreur(etat.erreur, reessayer = lecture::reessayer)
        }
        is EtatChargement.Pret -> if (etat.valeur.isNotEmpty()) {
            SectionPliee(stringResource(R.string.monlot_baux_supprimes, etat.valeur.size), ReperesMonLot.BAUX_SUPPRIMES) {
                Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) { etat.valeur.forEach { UnBailSupprime(it) } }
            }
        }
    }
}

@Composable
private fun UnBailSupprime(bail: BailSupprime) = Carte {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TeteDeCarte(bail.lot) { Discret(stringResource(R.string.monlot_bail_supprime_le, FormatsDuSite.dateCourte(bail.supprimeLe))) }
        bail.historique.forEach { UnGeste(it) }
    }
}

/** Un geste, lu d'un bloc : la phrase du serveur, ce qui a changé, puis qui et quand. */
@Composable
private fun UnGeste(geste: GesteFait) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(geste.texte, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.text)
        geste.precisions.forEach { Discret(it) }
        val par = geste.auteur?.let { stringResource(R.string.monlot_par, it) }
        Discret(listOfNotNull(par, FormatsDuSite.dateHeure(geste.le)).joinToString(Separateur.point))
    }
}

@Composable
private fun Discret(texte: String) = Text(texte, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)
