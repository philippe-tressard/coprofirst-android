// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.NoteEnCarte
import fr.coprofirst.app.commun.plan.PlanDuLot

/**
 * Vue locataire (`LotsLocataire.svelte`) : ses baux, une carte par propriétaire (coprofirst#3974, #676), puis ses lots — ceux qu'il
 * loue et qu'aucun de ses baux ne montre, ceux qu'il possède. Il lit, commente, et rend un lot si le serveur le permet
 * (coprofirst#4055, #716) ; une installation qui ne le sert pas garde l'écran d'avant : un bail en cours tait tous les lots loués.
 */
@Composable
internal fun LotsDuLocataire(donnees: DonneesMonLot, service: ServiceMonLot, niveaux: EtagesDeMesLots, avis: AvisDuGeste, recharger: () -> Unit) {
    var aRendre by remember { mutableStateOf<LotDuCompte?>(null) }
    val historique = service.historiqueDuLocataire
    val retours = donnees.retours
    val rendre: @Composable (LotDuCompte) -> Unit = { lot -> RendreCeLot(lot, retours) { aRendre = it } }
    val (loues, possedes) = donnees.lots.partition { it.loue }
    val enCours = when (val lues = donnees.locations) {
        is LocationsLues.Illisibles -> {
            LectureImpossible(R.string.monlot_erreur_bail, lues.erreur)
            emptyList()
        }
        is LocationsLues.Lues -> {
            SesBaux(lues, loues, SurChaqueLocation(historique, avis, niveaux, rendre))
            lues.enCours
        }
    }
    retours?.erreur?.let { LectureImpossible(R.string.monlot_erreur_retours, it) }
    LotsRendus(historique, donnees)
    val autres = if (retours == null && enCours.isNotEmpty()) emptyList() else loues.filter { lot -> enCours.none { it.bail.lotId == lot.id } }
    if (autres.isNotEmpty()) {
        Intertitre(stringResource(if (enCours.isEmpty()) R.string.monlot_lots_loues else R.string.monlot_autres_lots_loues, autres.size))
        autres.forEach { lot ->
            CarteLot(lot) {
                rendre(lot)
                PlanDuLot(lot.id, niveaux)
            }
        }
    }
    if (possedes.isNotEmpty()) {
        Intertitre(stringResource(R.string.monlot_lots_en_propriete, possedes.size))
        ChargesSurLeSite()
        possedes.forEach { CarteLot(it) { PlanDuLot(it.id, niveaux) } }
    }
    aRendre?.let { FeuilleRendre(it, service.retours, avis, fermer = { aRendre = null }, rendu = recharger) }
}

/** Ce que l'écran pose sur chaque bail du locataire ; `niveaux` et `rendre` : ceux d'un bail en cours seulement. */
private class SurChaqueLocation(
    val historique: HistoriqueDesBaux,
    val avis: AvisDuGeste,
    val niveaux: EtagesDeMesLots,
    val rendre: (@Composable (LotDuCompte) -> Unit)?,
) {
    fun termine() = SurChaqueLocation(historique, avis, niveaux = null, rendre = null)
}

/** Aucun bail, et aucun lot déclaré loué : comment être rattaché. */
@Composable
private fun AucunBail(loues: List<LotDuCompte>) {
    if (loues.isEmpty()) {
        NoteEnCarte(stringResource(R.string.monlot_aucun_bail_actif_aide), stringResource(R.string.monlot_aucun_bail_actif), Icons.Outlined.Key)
    }
}

/** Ses baux en cours, les terminés aux Archives, et ceux que le conseil a supprimés. */
@Composable
private fun SesBaux(lues: LocationsLues.Lues, loues: List<LotDuCompte>, pose: SurChaqueLocation) {
    val n = lues.enCours.size
    if (n > 0) {
        Intertitre(if (n > 1) stringResource(R.string.monlot_lots_loues, n) else stringResource(R.string.monlot_lot_loue))
        CartesDesProprietaires(lues.enCours, pose)
    } else {
        AucunBail(loues)
    }
    if (lues.termines.isNotEmpty()) {
        SectionPliee(stringResource(R.string.monlot_archives, lues.termines.size), ReperesMonLot.ARCHIVES_DU_LOCATAIRE) {
            Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) { CartesDesProprietaires(lues.termines, pose.termine()) }
        }
    }
    BauxSupprimes(pose.historique, lues.locations.map(Location::bail))
}

/** Une carte par propriétaire (`bailleur_cle`, servie), le plan sous chaque lot d'un bail en cours, avec tous les lots qu'il loue à ce compte : les baux sans bailleur inscrit en font une. */
@Composable
private fun CartesDesProprietaires(locations: List<Location>, pose: SurChaqueLocation) {
    locations.groupBy { it.bailleurCle }.values.forEach { siennes ->
        val premiere = siennes.first()
        val parBail = siennes.associateBy { it.bail.id }
        CarteDeBaux(
            PersonneDuBail(
                premiere.nomBailleur ?: stringResource(R.string.monlot_proprietaire_sans_compte),
                premiere.bailleurEmail, premiere.bailleurTelephone, R.string.monlot_votre_proprietaire,
            ),
            siennes.map { it.bail }, { parBail.getValue(it.id).lot },
            SurChaqueBail(pose.historique, pose.avis, pose.rendre?.let { rendre -> { bail -> rendre(parBail.getValue(bail.id).lot) } }) { bail ->
                val location = parBail.getValue(bail.id)
                CaracteristiquesDuLot(location.lot)
                PlanDuLot(bail.lotId, pose.niveaux)
                BadgesDuBail(bail, BadgesDesBaux.Lus(mapOf(bail.id to location.badges)), gestes = null, vide = R.string.monlot_aucun_badge_confie)
            },
        )
    }
}
