// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Typo
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.NoteEnCarte
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.plan.NiveauDessine
import fr.coprofirst.app.commun.plan.PlanDuLot
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.commun.rememberChargement

/** Où en est la lecture des étages dessinés de mes lots (#660) ; `null` : ceux d'un bail terminé, que l'app ne situe pas. */
internal typealias EtagesDeMesLots = EtatChargement<List<NiveauDessine>>?

/**
 * L'onglet « Mes lots » : la vue dépend de ce que l'on est, comme le site
 * (`mon-lot/+page.svelte`) et l'iOS — locataire, bailleur, ou la vue de tous les autres.
 */
@Composable
fun OngletLots(donnees: DonneesMonLot, service: ServiceMonLot, relecture: Int, avis: AvisDuGeste, recharger: () -> Unit) {
    // Lus à part : un plan qui tarde ou qui échoue ne retient pas les lots.
    val niveaux = rememberChargement(service.plan::mesNiveaux, relecture).etat
    val droits = donnees.droits
    when {
        donnees.lots.isEmpty() && !droits.locataire -> NoteEnCarte(
            stringResource(R.string.monlot_aucun_lot_detail),
            stringResource(R.string.monlot_aucun_lot),
            Icons.Outlined.Home,
        )
        droits.locataire -> LotsDuLocataire(donnees, service, niveaux, avis, recharger)
        droits.bailleur -> LotsDuBailleur(donnees, service.retours, niveaux, avis, recharger)
        else -> {
            LotsStandard(donnees.lots, niveaux)
            // Un copropriétaire résident n'a pas la gestion locative : l'avis « lot rendu » le ramène ici (#716).
            if (droits.coproprietaire) LotsRendus(service.historiqueDuBailleur, donnees)
        }
    }
}

/** Vue standard : un sélecteur de lot s'il y en a plusieurs, puis sa carte. */
@Composable
private fun LotsStandard(lots: List<LotDuCompte>, niveaux: EtagesDeMesLots) {
    var choisi by rememberSaveable { mutableStateOf<Int?>(null) }
    val selection = lots.firstOrNull { it.id == choisi } ?: lots.firstOrNull()
    ChoixDuLot(lots, selection, ReperesMonLot::lot) { choisi = it }
    ChargesSurLeSite()
    if (selection != null) {
        AnimatedContent(selection, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "lot") { lot ->
            Carte {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        lot.intitule(),
                        style = Typo.titre(MaterialTheme.typography.titleLarge),
                        color = LocalCouleurs.current.text,
                        modifier = Modifier.semantics { heading() },
                    )
                    CaracteristiquesDuLot(
                        lot,
                        avant = listOf(
                            stringResource(R.string.monlot_lot) to lot.numero,
                            stringResource(R.string.monlot_batiment) to (lot.batimentNom ?: FormatsDuSite.TIRET),
                        ),
                    )
                    PlanDuLot(lot.id, niveaux)
                }
            }
        }
    }
}

/** « Lot affiché » : une pastille par lot, s'il y en a plusieurs. */
@Composable
private fun ChoixDuLot(lots: List<LotDuCompte>, selection: LotDuCompte?, repere: (Int) -> String, choisir: (Int) -> Unit) {
    if (lots.size < 2) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Libelle(stringResource(R.string.monlot_lot_affiche))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lots.forEach { lot ->
                Pastille(lot.designation(), retenue = lot.id == selection?.id, modifier = Modifier.testTag(repere(lot.id))) { choisir(lot.id) }
            }
        }
    }
}

/** Le plan des lots du bailleur, un à la fois, sous leurs cartes : seuls ceux qui sont dessinés se choisissent. */
@Composable
private fun PlanDesLotsPossedes(lots: List<LotDuCompte>, niveaux: EtagesDeMesLots) {
    val dessines = (niveaux as? EtatChargement.Pret)?.valeur.orEmpty().flatMap { it.lots }.toSet()
    val situes = lots.filter { it.id in dessines }
    var choisi by rememberSaveable { mutableStateOf<Int?>(null) }
    val selection = situes.firstOrNull { it.id == choisi } ?: situes.firstOrNull()
    if (selection == null && niveaux !is EtatChargement.Echec) return
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ChoixDuLot(situes, selection, ReperesPlan::lot) { choisi = it }
            PlanDuLot(selection?.id ?: 0, niveaux)
        }
    }
}

/**
 * Vue bailleur (`LotsBailleur.svelte`) : ses lots, occupés ou vacants, et ses locataires. Ses baux illisibles, elle le dit et
 * montre les lots sans rien affirmer de leur occupation (#712, coprofirst#4067). Un locataire rattaché sans bail occupe le lot,
 * et se retire (coprofirst#4055, #716).
 */
@Composable
private fun LotsDuBailleur(donnees: DonneesMonLot, service: ServiceRetours, niveaux: EtagesDeMesLots, avis: AvisDuGeste, recharger: () -> Unit) {
    val lots = donnees.lots
    val bauxActifs = donnees.bauxActifs
    val erreurRattaches = donnees.retours?.erreur
    val occupationLue = donnees.erreurBaux == null && erreurRattaches == null
    var aRetirer by remember { mutableStateOf<LocataireRattache?>(null) }
    fun bailDu(lot: LotDuCompte) = bauxActifs.firstOrNull { it.lotId == lot.id }
    fun rattachesA(lot: LotDuCompte) = donnees.retours?.rattaches.orEmpty().filter { it.lotId == lot.id }
    fun occupe(lot: LotDuCompte) = bailDu(lot) != null || rattachesA(lot).isNotEmpty()
    val vacants = if (occupationLue) lots.filterNot(::occupe) else emptyList()
    val couleurs = LocalCouleurs.current
    donnees.erreurBaux?.let { LectureImpossible(R.string.monlot_erreur_baux, it) }
    erreurRattaches?.let { LectureImpossible(R.string.monlot_erreur_rattaches, it) }
    ChargesSurLeSite()
    Intertitre(stringResource(R.string.monlot_lots_possedes, lots.size))
    lots.forEach { lot ->
        val bail = bailDu(lot)
        CarteLot(
            lot,
            complement = {
                if (occupe(lot)) {
                    PastilleTeinte(stringResource(R.string.monlot_occupe), "badge-green", compacte = true)
                } else if (occupationLue) {
                    PastilleTeinte(stringResource(R.string.monlot_vacant), "badge-gray", compacte = true)
                }
            },
        ) {
            if (bail != null) Occupant(bail.nomLocataire)
            rattachesA(lot).forEach { rattache ->
                Occupant(stringResource(R.string.monlot_sans_bail, rattache.nom)) {
                    BoutonDeGeste(stringResource(R.string.monlot_retirer), ReperesMonLot.retirer(rattache.lotId, rattache.locataireId)) { aRetirer = rattache }
                }
            }
        }
    }
    PlanDesLotsPossedes(lots, niveaux)
    val groupes = GroupesDeBaux.parLocataire(bauxActifs)
    if (groupes.isNotEmpty()) {
        Intertitre(stringResource(R.string.monlot_locataires, groupes.size))
        groupes.forEach { CarteLocataire(it, lots) }
    }
    if (vacants.isNotEmpty()) {
        Intertitre(stringResource(R.string.monlot_lots_vacants, vacants.size))
        Text(stringResource(R.string.monlot_lots_vacants_aide), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
    }
    aRetirer?.let { FeuilleRetirer(it, service, avis, fermer = { aRetirer = null }, retire = recharger) }
}

/** Qui occupe un lot, et ce qu'on peut y faire, à sa droite. */
@Composable
private fun Occupant(nom: String, geste: @Composable () -> Unit = {}) {
    val couleurs = LocalCouleurs.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Person, contentDescription = null, tint = couleurs.textMuted)
        Text(nom, style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted, modifier = Modifier.weight(1f))
        geste()
    }
}

/** « Depuis le … · Sortie prévue … » : quatre phrases entières, une entrée inconnue se dit. */
@Composable
private fun periodeDuBail(bail: Bail): String {
    val entree = FormatsDuSite.dateCourte(bail.dateEntree)
    val sortie = bail.dateSortiePrevue?.let(FormatsDuSite::dateCourte)
    return when {
        sortie == null -> if (bail.entreeConnue) stringResource(R.string.monlot_depuis, entree) else stringResource(R.string.monlot_depuis_inconnue)
        bail.entreeConnue -> stringResource(R.string.monlot_depuis_sortie, entree, sortie)
        else -> stringResource(R.string.monlot_depuis_inconnue_sortie, sortie)
    }
}

/** Un locataire et ses baux, dans la vue du bailleur. */
@Composable
private fun CarteLocataire(groupe: GroupesDeBaux.Groupe, lots: List<LotDuCompte>) {
    val premier = groupe.baux.first()
    val couleurs = LocalCouleurs.current
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "👤 ${premier.nomLocataire}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = couleurs.text,
                    modifier = Modifier.weight(1f),
                )
                PastilleTeinte(LibellesMonLot.statutBail(premier.statut), compacte = true)
            }
            Coordonnees(premier.locataireEmail, listOfNotNull(premier.locataireTelephone))
            groupe.baux.forEach { bail ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    lots.firstOrNull { it.id == bail.lotId }?.let { lot ->
                        Text(lot.designation(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    }
                    Text(
                        periodeDuBail(bail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = couleurs.textMuted,
                    )
                }
            }
        }
    }
}
