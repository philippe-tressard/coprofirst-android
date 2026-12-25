// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.phrase

/**
 * Un étage et ce qu'il situe (`NiveauSitue.svelte`) : le titre, le bâtiment et l'étage AVANT le dessin. Une pièce qui réunit
 * plusieurs lots s'allume entière, et l'écran dit que l'emplacement exact du sien n'y figure pas.
 */
@Composable
fun NiveauSitue(titre: String, niveau: NiveauDessine, allumes: Set<Int>, fiche: ((Int) -> (() -> Unit)?)?, modifier: Modifier = Modifier) {
    val couleurs = LocalCouleurs.current
    val partages = niveau.zones.filter { it.partagee }.flatMap { it.lots }.filter { it.id in allumes }.map { it.nom }.distinct()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
            Text(titre, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = couleurs.text)
            Text(niveau.lieu, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = couleurs.primary)
        }
        if (partages.isNotEmpty()) {
            Text(stringResource(R.string.plan_piece_partagee, partages.joinToString(", ")), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
        }
        PlanDeNiveau(niveau, allumes, fiche = fiche)
    }
}

/**
 * « Où se trouve mon lot » (`PlanDuLot.svelte`), sous ce qu'on dit du lot : ses étages — un duplex en a deux —, le mien en or, les
 * autres muets, tels que l'API les sert. Un lot que personne n'a dessiné ne montre rien ; un plan qui n'a pas pu se lire le dit.
 * `niveaux` : lus une fois pour l'écran ; `null`, l'installation ne sert pas le plan.
 */
@Composable
fun PlanDuLot(lot: Int, niveaux: EtatChargement<List<NiveauDessine>>?) {
    when (niveaux) {
        null, EtatChargement.EnCours -> Unit
        is EtatChargement.Echec -> Text(
            stringResource(R.string.plan_erreur_mon_etage, niveaux.erreur.phrase()),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalCouleurs.current.textMuted,
        )
        is EtatChargement.Pret -> niveaux.valeur.filter { lot in it.lots }.flatMap { it.vuesDe(setOf(lot)) }.forEach { niveau ->
            NiveauSitue(stringResource(R.string.plan_ou_se_trouve_mon_lot), niveau, setOf(lot), fiche = null)
        }
    }
}
