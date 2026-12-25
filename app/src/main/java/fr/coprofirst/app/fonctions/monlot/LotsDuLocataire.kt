// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.NoteEnCarte
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.plan.PlanDuLot

/**
 * Vue locataire (`LotsLocataire.svelte`) : ses baux, une carte par propriétaire, en lecture (contrat 4.5.0, coprofirst#3974,
 * #676), puis ses lots — ceux qu'il loue quand aucun bail ne les montre, ceux qu'il possède. Une installation plus ancienne
 * ne sert que son bail en cours : la carte d'avant.
 */
@Composable
internal fun LotsDuLocataire(donnees: DonneesMonLot, historique: HistoriqueDesBaux?, niveaux: EtagesDeMesLots) {
    val (loues, possedes) = donnees.lots.partition { it.loue }
    val montres = when (val lues = donnees.locations) {
        LocationsLues.NonServies -> {
            donnees.bail?.let {
                Intertitre(stringResource(R.string.monlot_lot_loue))
                CarteDuBail(it)
            } ?: AucunBail(loues)
            donnees.bail != null
        }
        is LocationsLues.Illisibles -> {
            Text(stringResource(R.string.monlot_erreur_bail), style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text)
            MessageErreur(lues.erreur)
            false
        }
        is LocationsLues.Lues -> {
            SesBaux(lues, loues, historique, niveaux)
            lues.enCours.isNotEmpty()
        }
    }
    if (!montres && loues.isNotEmpty()) {
        Intertitre(stringResource(R.string.monlot_lots_loues, loues.size))
        loues.forEach { CarteLot(it) { PlanDuLot(it.id, niveaux) } }
    }
    if (possedes.isNotEmpty()) {
        Intertitre(stringResource(R.string.monlot_lots_en_propriete, possedes.size))
        ChargesSurLeSite()
        possedes.forEach { CarteLot(it) { PlanDuLot(it.id, niveaux) } }
    }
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
private fun SesBaux(lues: LocationsLues.Lues, loues: List<LotDuCompte>, historique: HistoriqueDesBaux?, niveaux: EtagesDeMesLots) {
    val n = lues.enCours.size
    if (n > 0) {
        Intertitre(if (n > 1) stringResource(R.string.monlot_lots_loues, n) else stringResource(R.string.monlot_lot_loue))
        CartesDesProprietaires(lues.enCours, historique, niveaux)
    } else {
        AucunBail(loues)
    }
    if (lues.termines.isNotEmpty()) {
        SectionPliee(stringResource(R.string.monlot_archives, lues.termines.size), ReperesMonLot.ARCHIVES_DU_LOCATAIRE) {
            Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) { CartesDesProprietaires(lues.termines, historique, niveaux = null) }
        }
    }
    historique?.let { BauxSupprimes(it, lues.locations.map(Location::bail)) }
}

/** Une carte par propriétaire (`bailleur_cle`, servie), le plan sous chaque lot d'un bail en cours, avec tous les lots qu'il loue à ce compte : les baux sans bailleur inscrit en font une. */
@Composable
private fun CartesDesProprietaires(locations: List<Location>, historique: HistoriqueDesBaux?, niveaux: EtagesDeMesLots) {
    locations.groupBy { it.bailleurCle }.values.forEach { siennes ->
        val premiere = siennes.first()
        val parBail = siennes.associateBy { it.bail.id }
        CarteDeBaux(
            PersonneDuBail(
                premiere.nomBailleur ?: stringResource(R.string.monlot_proprietaire_sans_compte),
                premiere.bailleurEmail, premiere.bailleurTelephone, R.string.monlot_votre_proprietaire,
            ),
            siennes.map { it.bail }, { parBail.getValue(it.id).lot },
            SurChaqueBail(historique) { bail ->
                val location = parBail.getValue(bail.id)
                CaracteristiquesDuLot(location.lot)
                PlanDuLot(bail.lotId, niveaux)
                BadgesDuBail(bail, BadgesDesBaux.Lus(mapOf(bail.id to location.badges)), gestes = null, vide = R.string.monlot_aucun_badge_confie)
            },
        )
    }
}

/** Le bail en cours d'une installation d'avant le contrat 4.5.0 (`/bailleur/mon-bail`). */
@Composable
private fun CarteDuBail(bail: BailDuLocataire) {
    val apres = buildList {
        add(stringResource(R.string.monlot_entree) to entreeLue(bail.dateEntree, bail.entreeConnue))
        if (bail.dateSortiePrevue != null) add(stringResource(R.string.monlot_sortie_prevue) to FormatsDuSite.dateCourte(bail.dateSortiePrevue))
    }
    CarteLot(
        bail.lot,
        avant = listOf(stringResource(R.string.monlot_batiment) to (bail.lot.batimentNom ?: FormatsDuSite.TIRET)),
        complement = { PastilleTeinte(LibellesMonLot.statutBail(bail.statut), compacte = true) },
    ) {
        apres.forEach { (libelle, valeur) -> LigneFiche(libelle, valeur) }
        if (bail.nomBailleur != FormatsDuSite.TIRET) {
            HorizontalDivider(color = LocalCouleurs.current.border)
            Coordonnees(bail.bailleurEmail, listOfNotNull(bail.bailleurTelephone), stringResource(R.string.monlot_proprietaire, bail.nomBailleur))
        }
    }
}
