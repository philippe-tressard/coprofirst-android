// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import fr.coprofirst.app.commun.MotsCites
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.texte.Separateur

/**
 * Une section repliée d'abord (`SectionRepliee.svelte`) : l'écran s'ouvre pour agir, pas pour relire. Une `revision` nouvelle l'ouvre.
 * `ouverte` : dépliée d'emblée, elle porte déjà une valeur ; `resume` : ce qu'elle contient, dit tant qu'elle est repliée.
 */
@Composable
fun SectionPliee(titre: String, repere: String, revision: Int = 0, ouverte: Boolean = false, resume: String? = null, contenu: @Composable () -> Unit) {
    var ouvert by rememberSaveable { mutableStateOf(ouverte) }
    LaunchedEffect(revision) { if (revision > 0) ouvert = true }
    Column {
        EnTeteDepliable(ouvert, titre, { ouvert = !ouvert }, Modifier.testTag(repere)) {
            Column(Modifier.weight(1f)) {
                TitreDeBloc(titre)
                resume?.takeUnless { ouvert }?.let { Note(it) }
            }
        }
        AnimatedVisibility(ouvert) { contenu() }
    }
}

/**
 * Un historique plié (`HistoriquePlie.svelte`, coprofirst#3974) : celui d'un bail, celui de ses badges. Il se lit à CHAQUE
 * dépliage — un geste fait entre-temps doit s'y lire —, et son échec se dit, sans passer pour vide. `revision` : change
 * quand un geste vient d'être fait SOUS les yeux — l'historique s'ouvre et le montre.
 */
@Composable
fun <T> HistoriquePlie(titre: Int, vide: Int, repere: String, charger: suspend () -> List<T>, revision: Int = 0, ligne: @Composable (T) -> Unit) {
    SectionPliee(stringResource(titre), repere, revision) {
        Chargement(charger = charger, cle = revision, squelette = { LigneFiche(stringResource(R.string.squelette_libelle), stringResource(R.string.squelette_valeur)) }) { lignes, _ ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (lignes.isEmpty()) Discret(stringResource(vide))
                lignes.forEach { ligne(it) }
            }
        }
    }
}

/**
 * « 📁 Historique du bail » : ce qui s'y est fait, par qui, quand (coprofirst#3974, #676).
 */
@Composable
fun HistoriqueDuBail(bail: Int, historique: HistoriqueDesBaux, revision: Int) = HistoriquePlie(
    R.string.monlot_historique_bail, R.string.monlot_historique_bail_vide, ReperesMonLot.historiqueDuBail(bail),
    charger = { historique.duBail(bail) }, revision = revision,
) { UnGeste(it) }

/**
 * « 📁 Baux supprimés » (`BauxSupprimes.svelte`), aux Archives : un bail supprimé n'a plus de carte où lire ce qui s'y est
 * fait. `baux` : la liste, dont chaque changement le fait relire.
 */
@Composable
fun BauxSupprimes(historique: HistoriqueDesBaux, baux: List<Bail>) = HistoriquesRanges(
    R.string.monlot_baux_supprimes, R.string.monlot_baux_supprimes_illisibles, ReperesMonLot.BAUX_SUPPRIMES, baux, { historique.supprimes() },
) { stringResource(R.string.monlot_bail_supprime_le, FormatsDuSite.dateCourte(it.supprimeLe)) }

/**
 * « 📁 Lots rendus ou retirés, sans bail » (`LotsRendus.svelte`, coprofirst#4055, #716) : au bailleur et au conseil aux
 * Archives, au locataire et au copropriétaire résident dans « Mes lots ». `cle` : ce dont le changement le fait relire.
 */
@Composable
fun LotsRendus(historique: HistoriqueDesBaux, cle: Any?) = HistoriquesRanges(
    R.string.monlot_lots_rendus, R.string.monlot_lots_rendus_illisibles, ReperesMonLot.LOTS_RENDUS, cle, { historique.lotsRendus() },
) { rendu -> rendu.locataire?.let { "👤 $it" } }

/** Des historiques rangés : sous chaque objet, ses gestes. */
@Composable
private fun <T : HistoriqueRange> HistoriquesRanges(
    titre: Int,
    echec: Int,
    repere: String,
    cle: Any?,
    charger: suspend () -> List<T>,
    precision: @Composable (T) -> String?,
) = ObjetsRanges(titre, echec, repere, cle, charger, { it.lot }, precision) { range -> range.historique.forEach { UnGeste(it) } }

/**
 * Ce qui n'a plus de carte où se lire (`HistoriquesRanges.svelte`) : une carte par objet, `contenu` dessous. Se tait quand il
 * n'y en a aucun ; un échec se dit. `precision` : ce qui situe l'objet, à droite du nom de son lot.
 */
@Composable
internal fun <T> ObjetsRanges(
    titre: Int,
    echec: Int,
    repere: String,
    cle: Any?,
    charger: suspend () -> List<T>,
    lot: (T) -> String,
    precision: @Composable (T) -> String? = { null },
    contenu: @Composable (T) -> Unit,
) {
    val lecture = rememberChargement(charger, cle)
    when (val etat = lecture.etat) {
        EtatChargement.EnCours -> Unit
        is EtatChargement.Echec -> {
            Discret(stringResource(echec))
            MessageErreur(etat.erreur, reessayer = lecture::reessayer)
        }
        is EtatChargement.Pret -> if (etat.valeur.isNotEmpty()) {
            SectionPliee(stringResource(titre, etat.valeur.size), repere) {
                Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
                    etat.valeur.forEach { range ->
                        Carte {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                TeteDeCarte(lot(range)) { precision(range)?.let { Discret(it) } }
                                contenu(range)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Un geste, lu d'un bloc : la phrase du serveur, les mots de son auteur, ce qui a changé, puis qui et quand. */
@Composable
private fun UnGeste(geste: GesteFait) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(geste.texte, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.text)
        geste.commentaire?.let { MotsCites(it) }
        geste.precisions.forEach { Discret(it) }
        val par = geste.auteur?.let { stringResource(R.string.monlot_par, it) }
        Discret(listOfNotNull(par, FormatsDuSite.dateHeure(geste.le)).joinToString(Separateur.point))
    }
}

@Composable
private fun Discret(texte: String) = Text(texte, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)
