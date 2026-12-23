// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.acces.LibellesAcces
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille

/**
 * « Accès — {locataire} » (`ModaleAccesBail.svelte`, coprofirst#3934) : les badges et télécommandes d'un bail, que le
 * conseil (#664) ou le bailleur (#681) remet au locataire ou reprend. Qui n'en décide pas (`decide`) les lit, sans case ni
 * bouton. Les badges recommandés par le serveur sont cochés d'avance ; ceux du bailleur viennent de tous ses lots, et se
 * filtrent par lot source — le filtre cache, il ne décoche pas.
 *
 * Divergence déclarée (d'étape, coprofirst-ios#770) : l'iOS n'a pas encore ces gestes chez le bailleur.
 * Divergence déclarée : une fois le geste fait, la feuille se ferme et l'avis le dit, comme toute feuille de l'app — un
 * avis dit sous une feuille ouverte d'Android ne se voit pas ; celle du site reste ouverte.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeuilleAccesBail(bail: Bail, typeDuLot: String?, service: ServiceAccesBail, fermer: () -> Unit, fait: (Int, TonAvis) -> Unit) {
    val envoi = rememberEnvoi()
    val etat = rememberEtatDeFeuille(envoi.enCours)
    var choix by remember { mutableStateOf<Set<String>?>(null) }
    var toutReprendre by remember { mutableStateOf(false) }
    var lotsRetenus by remember { mutableStateOf(emptySet<Int>()) }
    val decide = service.decide(bail)
    val agir: (Deplacement, suspend () -> Int) -> Unit = { deplacement, geste ->
        envoi.lancer(effacer = true) {
            // L'avis suit ce que le serveur a RENDU, jamais ce qu'on lui a demandé (`direRecuperes`, coprofirst#3962).
            if (geste() > 0) fait(deplacement.reussi, TonAvis.Succes) else fait(deplacement.rien, TonAvis.Avertissement)
            etat.hide()
            fermer()
        }
    }
    FeuilleDeSaisie(envoi, etat, stringResource(R.string.bauxcs_acces_de, bail.nomLocataire), fermer) {
        if (!decide) Avertissement(R.string.bauxcs_coproprietaire_decide)
        when (typeDuLot) {
            "parking" -> Avertissement(R.string.bauxcs_bail_parking)
            "cave" -> Avertissement(R.string.bauxcs_bail_cave)
        }
        Chargement(charger = { service.badges(bail.id) }, squelette = { SqueletteFiche() }) { badges, _ ->
            val offerts = if (decide) badges.filter { it.choisissable(bail) } else emptyList()
            val recommandes = offerts.filter { it.recommande }.map { it.cle }.toSet()
            val coches = choix ?: recommandes
            val retenus = offerts.filter { it.cle in coches }
            Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
                if (badges.isEmpty()) Sourd(stringResource(R.string.bauxcs_aucun_badge))
                if (offerts.isNotEmpty()) {
                    Sourd(stringResource(R.string.bauxcs_selection))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { choix = recommandes }) { Text(stringResource(R.string.bauxcs_preselection)) }
                        TextButton(onClick = { choix = emptySet() }) { Text(stringResource(R.string.effacer)) }
                    }
                }
                FiltreDesLots(badges, lotsRetenus) { lotsRetenus = if (it in lotsRetenus) lotsRetenus - it else lotsRetenus + it }
                badges.filter { lotsRetenus.isEmpty() || it.lotId in lotsRetenus }.forEach { badge ->
                    CarteBadge(badge, coche = (badge.cle in coches).takeIf { badge in offerts }) { retenu ->
                        choix = if (retenu) coches + badge.cle else coches - badge.cle
                    }
                }
                val (aReprendre, aRemettre) = retenus.partition { it.chezLocataire }
                BoutonDuChoix(R.string.bauxcs_transferer, aRemettre, ReperesMonLot.BAIL_TRANSFERER, envoi.enCours) {
                    agir(Deplacement.Remise) { service.remettre(bail.id, aRemettre) }
                }
                BoutonDuChoix(R.string.bauxcs_recuperer, aReprendre, ReperesMonLot.BAIL_RECUPERER, envoi.enCours) {
                    agir(Deplacement.Reprise) { service.reprendre(bail.id, aReprendre) }
                }
                if (decide && badges.any { it.seRend(bail) }) {
                    val geste = gesteEnLigne(!envoi.enCours)
                    TextButton(
                        onClick = { toutReprendre = true }, enabled = geste.actif,
                        modifier = geste.modifier.testTag(ReperesMonLot.BAIL_TOUT_RECUPERER),
                    ) { Text(stringResource(R.string.monlot_tout_recuperer)) }
                }
            }
        }
        HistoriquePlie(R.string.bauxcs_historique, R.string.bauxcs_historique_vide, ReperesMonLot.BAIL_HISTORIQUE, { service.historique(bail.id) }) { UneRemise(it) }
    }
    if (toutReprendre) {
        ConfirmationDeGeste(
            stringResource(R.string.bauxcs_tout_recuperer_question), bail.nomLocataire, stringResource(R.string.monlot_tout_recuperer),
            ReperesMonLot.BAIL_TOUT_RECUPERER_CONFIRMER, fermer = { toutReprendre = false }, danger = false,
        ) { agir(Deplacement.Reprise) { service.toutReprendre(bail.id) } }
    }
}

/** Ce que l'avis dit d'un geste : des badges ont changé de main, ou aucun. */
private enum class Deplacement(val reussi: Int, val rien: Int) {
    Remise(R.string.bauxcs_acces_transferes, R.string.monlot_aucun_acces_remis),
    Reprise(R.string.monlot_acces_recuperes, R.string.bauxcs_rien_a_recuperer),
}

/** « Filtrer lots source » : plusieurs à la fois, aucun retenu les montre tous ; absent quand les badges viennent d'un seul lot. */
@Composable
private fun FiltreDesLots(badges: List<BadgeDuBail>, retenus: Set<Int>, basculer: (Int) -> Unit) {
    val sources = badges.mapNotNull { badge -> badge.lotId?.let { it to badge.lotLibelle } }.distinctBy { it.first }
    if (sources.size < 2) return
    Sourd(stringResource(R.string.monlot_filtrer_lots_source))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        sources.forEach { (lot, libelle) ->
            Pastille(libelle ?: FormatsDuSite.TIRET, lot in retenus, Modifier.testTag(ReperesMonLot.lotSource(lot))) { basculer(lot) }
        }
    }
}

/** Un geste sur les badges choisis : absent sans choix, son libellé en dit le nombre. */
@Composable
private fun BoutonDuChoix(libelle: Int, choisis: List<BadgeDuBail>, repere: String, enCours: Boolean, agir: () -> Unit) {
    if (choisis.isEmpty()) return
    val geste = gesteEnLigne(!enCours)
    BoutonPlein(stringResource(libelle, choisis.size), geste.modifier.testTag(repere), actif = geste.actif, enCours = enCours, onClick = agir)
}

@Composable
private fun Avertissement(texte: Int) = EncartAvertissement {
    Text(stringResource(texte), style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.warningTexte)
}

/** Un badge du lot, lu d'un bloc ; `coche` : `null`, il ne se choisit pas, et le serveur dit pourquoi. */
@Composable
private fun CarteBadge(badge: BadgeDuBail, coche: Boolean?, cocher: (Boolean) -> Unit) {
    val c = LocalCouleurs.current
    val geste = if (coche == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.toggleable(coche, role = Role.Checkbox, onValueChange = cocher)
    Carte(Modifier.testTag(ReperesMonLot.badgeDuBail(badge.cle)).then(geste)) {
        Row(Modifier.fillMaxWidth().heightIn(min = Mise.cible), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (coche != null) Checkbox(checked = coche, onCheckedChange = null)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pastilles {
                    Text(badge.code, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text(LibellesAcces.typeAcces(badge.type), style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
                    PastilleTeinte(LibellesAcces.statutAcces(badge.statut), compacte = true)
                }
                Sourd(badge.lotLibelle ?: FormatsDuSite.TIRET)
                Pastilles {
                    PastilleDuPorteur(badge)
                    if (badge.recommande) PastilleTeinte(stringResource(R.string.bauxcs_recommande), "badge-green", compacte = true)
                    badge.motif?.let { PastilleTeinte(it, "badge-gray", compacte = true) }
                }
            }
        }
    }
}

@Composable
private fun Pastilles(contenu: @Composable () -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
) { contenu() }

/** Une remise ou un retour de badge, une ligne de son historique (`HistoriqueAccesBail.svelte`). */
@Composable
private fun UneRemise(remise: RemiseDeBadge) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(remise.code, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, color = LocalCouleurs.current.text)
        Text(
            when {
                remise.remis -> stringResource(R.string.bauxcs_remis_par, remise.auteur ?: FormatsDuSite.TIRET)
                remise.auteur != null -> stringResource(R.string.bauxcs_repris_par, remise.auteur)
                else -> stringResource(R.string.bauxcs_rendu_fin_de_bail)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = LocalCouleurs.current.text,
        )
        Sourd(FormatsDuSite.dateHeure(remise.le))
    }
}
