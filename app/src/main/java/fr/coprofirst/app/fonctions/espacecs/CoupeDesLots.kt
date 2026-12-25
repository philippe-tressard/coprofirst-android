// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.cliquable
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.pieces.AvisOuverture
import fr.coprofirst.app.commun.pieces.MosaiquePhotos
import fr.coprofirst.app.commun.pieces.rememberOuverture
import fr.coprofirst.app.commun.plan.BlocDeCoupe
import fr.coprofirst.app.commun.plan.CaseDeLot
import fr.coprofirst.app.commun.plan.Coupe
import fr.coprofirst.app.commun.plan.RangeeDeCoupe
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.fonctions.monlot.Sourd
import fr.coprofirst.app.session.SessionOuverte

/** Le rang, parmi les blocs de la coupe, de celui qui porte ce lot ; un lot que rien ne situe est au dernier. */
internal fun Coupe.rangDuBloc(lot: Int): Int {
    val blocs = batiments + sousSols
    return blocs.indexOfFirst { bloc -> bloc.rangees.any { rangee -> rangee.lots.any { it.id == lot } } }.takeIf { it >= 0 } ?: blocs.size
}

/** Le lot à montrer à l'ouverture de la coupe ; `fait` : il est à l'écran, on n'y revient plus. */
internal class LotAAmener(val lot: Int, val fait: () -> Unit)

/**
 * Le schéma en coupe (`CoupeLots.svelte`, coprofirst#3855, #660) : un bloc par bâtiment, du plus haut étage au
 * rez-de-chaussée, puis les sous-sols par circulation, puis ce que rien ne situe. L'API range ; l'app rend.
 *
 * `allumes` : les lots retrouvés, ou demandés ; `amener` : celui à montrer à l'ouverture.
 */
internal fun LazyListScope.coupeDesLots(coupe: Coupe, allumes: Set<Int>, amener: LotAAmener?, session: SessionOuverte, fiche: (Int) -> Unit) {
    blocDOnglet("coupe-intro") { Sourd(stringResource(R.string.plan_coupe_intro)) }
    coupe.batiments.forEach { bloc ->
        blocDOnglet(bloc.cle) { UnBloc(bloc, R.string.plan_etage_non_renseigne, allumes, amener, session, fiche) }
    }
    coupe.sousSols.forEach { bloc ->
        blocDOnglet(bloc.cle) { UnBloc(bloc, R.string.plan_sans_circulation, allumes, amener, session, fiche) }
    }
    if (coupe.nonSitues.isNotEmpty()) {
        blocDOnglet("non-situes") {
            Carte {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Intertitre(stringResource(R.string.plan_non_situes), ecartAuDessus = 0.dp)
                    Sourd(stringResource(R.string.plan_non_situes_aide))
                    Cases(coupe.nonSitues, allumes, amener, null, {}, fiche)
                }
            }
        }
    }
}

/** Un bâtiment ou un sous-sol, et les photos du lieu qu'on a demandées : le sous-sol, ou une de ses places. */
@Composable
private fun UnBloc(bloc: BlocDeCoupe, sansLibelle: Int, allumes: Set<Int>, amener: LotAAmener?, session: SessionOuverte, fiche: (Int) -> Unit) = Carte {
    var lieu by rememberSaveable(bloc.cle) { mutableStateOf<String?>(null) }
    val basculer = { demande: String -> lieu = demande.takeIf { it != lieu } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Intertitre(bloc.libelle, ecartAuDessus = 0.dp)
        if (bloc.photos.isNotEmpty()) {
            val annonce = stringResource(R.string.plan_voir_photos, bloc.libelle)
            Pastille(
                pluralStringResource(R.plurals.pieces_photos, bloc.photos.size, bloc.photos.size),
                retenue = lieu == bloc.cle,
                modifier = Modifier.testTag(ReperesPlan.photos(bloc.cle)).semantics { contentDescription = annonce },
            ) { basculer(bloc.cle) }
            if (lieu == bloc.cle) PhotosDuLieu(bloc.photos, session)
        }
        bloc.rangees.forEach { rangee -> UneRangee(rangee, sansLibelle, allumes, amener, lieu, basculer, session, fiche) }
    }
}

@Composable
private fun UneRangee(
    rangee: RangeeDeCoupe,
    sansLibelle: Int,
    allumes: Set<Int>,
    amener: LotAAmener?,
    lieu: String?,
    basculer: (String) -> Unit,
    session: SessionOuverte,
    fiche: (Int) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Libelle(rangee.libelle.ifBlank { stringResource(sansLibelle) })
    Cases(rangee.lots, allumes, amener, lieu, basculer, fiche)
    rangee.lots.firstOrNull { it.id.toString() == lieu }?.let { PhotosDuLieu(it.photos, session) }
}

@Composable
private fun Cases(lots: List<CaseDeLot>, allumes: Set<Int>, amener: LotAAmener?, lieu: String?, basculer: (String) -> Unit, fiche: (Int) -> Unit) = FlowCapsules(espace = 8.dp) {
    lots.forEach { lot ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            UneCase(lot, lot.id in allumes, amener?.takeIf { it.lot == lot.id }) { fiche(lot.id) }
            if (lot.photos.isNotEmpty()) {
                val cle = lot.id.toString()
                IconButton({ basculer(cle) }, Modifier.testTag(ReperesPlan.photos(cle)).semantics { selected = cle == lieu }) {
                    Icon(Icons.Outlined.PhotoCamera, stringResource(R.string.plan_voir_photos, lot.nom), tint = LocalCouleurs.current.primary)
                }
            }
        }
    }
}

/** Une case : la porte ou la place si elle est connue, sinon le numéro d'acte ; elle ouvre la fiche du lot. */
@Composable
private fun UneCase(lot: CaseDeLot, allume: Boolean, amener: LotAAmener?, ouvrir: () -> Unit) {
    val couleurs = LocalCouleurs.current
    val forme = RoundedCornerShape(Mise.rayon)
    // Le nom dit déjà la porte, sauf quand un nom courant l'y remplace.
    val nom = if (lot.nomCourant != null && lot.usage != null) stringResource(R.string.plan_case_nom_et_porte, lot.nom, lot.usage) else lot.nom
    val encre = if (allume) couleurs.surAccent else couleurs.text
    val demandeur = remember { BringIntoViewRequester() }
    if (amener != null) {
        LaunchedEffect(lot.id) {
            demandeur.bringIntoView()
            amener.fait()
        }
    }
    Box(
        Modifier
            .bringIntoViewRequester(demandeur)
            .clip(forme)
            .background(if (allume) couleurs.accentPlein else couleurs.surface)
            .border(1.dp, if (allume) couleurs.text else couleurs.border, forme)
            .cliquable(stringResource(R.string.fiches_ouvrir), ouvrir)
            .testTag(ReperesPlan.case(lot.id))
            .semantics(mergeDescendants = true) {
                contentDescription = nom
                selected = allume
            }
            .widthIn(min = 64.dp)
            .heightIn(min = Mise.cible)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(lot.usage ?: lot.numero, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = encre)
            Text(
                if (lot.usage != null) stringResource(R.string.plan_case_lot, lot.numero) else lot.nature,
                style = MaterialTheme.typography.labelSmall,
                color = if (allume) encre else couleurs.textMuted,
            )
        }
    }
}

/** Les photos d'un lieu, en mosaïque : la photo touchée s'ouvre en grand (`Ouverture`). */
@Composable
private fun PhotosDuLieu(photos: List<String>, session: SessionOuverte) {
    val ouverture = rememberOuverture(session)
    MosaiquePhotos(photos, session, 160.dp, ouverture.enCours) { rang -> ouverture.piece(photos[rang]) }
    AvisOuverture(ouverture)
}
