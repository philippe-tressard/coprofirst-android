// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.texte.Separateur
import kotlinx.coroutines.launch

/**
 * Un locataire dans la liste des baux (`SectionPersonneBaux.svelte`, coprofirst#4364) : le bandeau qui plie sa section — son nom, son
 * bailleur (au conseil), ses lots, l'état de son bail —, et dedans de quoi le joindre, puis un bloc par lot, un seul ouvert.
 *
 * Divergence déclarée : commenter et « Terminer » s'ouvrent en feuille, qu'aucun repli n'atteint — il n'y a ni saisie à préserver ni
 * confirmation à désarmer sous la section.
 */
@Composable
internal fun SectionDeBaux(
    groupe: GroupesDeBaux.Groupe,
    ouverte: Boolean,
    basculer: () -> Unit,
    lot: (Bail) -> LotDuCompte?,
    pose: SurChaqueBail,
    conseil: Boolean,
    sousLaTete: @Composable () -> Unit = {},
) {
    val premier = groupe.baux.first()
    val couleurs = LocalCouleurs.current
    val bailleurs = if (conseil) BauxEnListe.bailleurs(groupe.baux) else null
    val precision = listOfNotNull(
        bailleurs?.let { phraseDesBailleurs(it.noms) },
        groupe.baux.size.takeIf { it > 1 }?.let { pluralStringResource(R.plurals.monlot_nombre_de_lots, it, it) },
    ).joinToString(Separateur.point)
    // Replié n'est pas détruit : le lot ouvert et ce qu'on y avait déplié sont là quand on rouvre.
    val garde = rememberSaveableStateHolder()
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EnTeteQuiSeMontre(ouverte, premier.nomLocataire, basculer, ReperesMonLot.personneDuBail(premier.id)) {
                Text(
                    premier.nomLocataire,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = couleurs.text,
                    modifier = Modifier.semantics { heading() },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    PastilleTeinte(LibellesMonLot.statutBail(premier.statut))
                    if (precision.isNotEmpty()) Sourd(precision)
                }
            }
            if (!ouverte) return@Column
            garde.SaveableStateProvider(premier.id) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Coordonnees(premier.locataireEmail, listOfNotNull(premier.locataireTelephone))
                    sousLaTete()
                    UnLotALaFois(groupe.baux, lot, pose, bailleurs?.parLot == true)
                }
            }
        }
    }
}

/** Les lots d'une personne, un bloc ouvert à la fois ; un lot unique s'ouvre sans geste. */
@Composable
private fun UnLotALaFois(baux: List<Bail>, lot: (Bail) -> LotDuCompte?, pose: SurChaqueBail, parLot: Boolean) {
    var choisi by rememberSaveable { mutableStateOf<Int?>(null) }
    val ouvert = ouvertOuSeul(baux, choisi) { bail, id -> bail.id == id }?.id
    val etats = rememberSaveableStateHolder()
    baux.forEach { bail ->
        key(bail.id) {
            HorizontalDivider(color = LocalCouleurs.current.border)
            val basculer = { choisi = if (ouvert == bail.id) REPLIE else bail.id }
            BlocDeBail(bail, lot(bail), baux.size > 1, pose, ouvert == bail.id, basculer, parLot) {
                etats.SaveableStateProvider(bail.id) { CorpsDuBail(bail, pose) }
            }
        }
    }
}

/** Un bail, sous la personne : son lot, qui le plie ; le bailleur, quand les lots de la personne n'ont pas tous le même. */
@Composable
private fun BlocDeBail(
    bail: Bail,
    lot: LotDuCompte?,
    plusieurs: Boolean,
    pose: SurChaqueBail,
    ouvert: Boolean,
    basculer: () -> Unit,
    parLot: Boolean,
    corps: @Composable () -> Unit,
) {
    val designation = lot?.designation() ?: stringResource(R.string.monlot_lot)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EnTeteQuiSeMontre(ouvert, designation, basculer, ReperesMonLot.lotDuBail(bail.id)) {
            TeteDuBail(bail, designation, plusieurs)
            if (parLot) Sourd(phraseDesBailleurs(listOfNotNull(bail.bailleurNom?.takeIf { it.isNotEmpty() })))
        }
        if (ouvert) corps()
    }
}

/** Le bailleur, ou les bailleurs, en une phrase. Un nom qui manque se DIT : une ligne vide se lirait comme un oubli de l'écran. */
@Composable
private fun phraseDesBailleurs(noms: List<String>): String = when (noms.size) {
    0 -> stringResource(R.string.monlot_bailleur_non_renseigne)
    1 -> stringResource(R.string.monlot_bailleur_nomme, noms.first())
    else -> stringResource(R.string.monlot_bailleurs_nommes, noms.joinToString(", "))
}

/**
 * L'en-tête d'un bloc de l'accordéon (`EnTeteDepliable`) : l'ouvrir replie le voisin, et tout remonte — le haut du bloc qu'on vient de
 * toucher revient à l'écran s'il en est sorti (`enVueApresRendu`). Le contenu se montre sans animation : le repli du voisin, animé,
 * déplacerait le bloc pendant qu'on le ramène.
 */
@Composable
private fun EnTeteQuiSeMontre(ouvert: Boolean, action: String, basculer: () -> Unit, repere: String, contenu: @Composable () -> Unit) {
    val ancre = remember { BringIntoViewRequester() }
    val portee = rememberCoroutineScope()
    EnTeteDepliable(
        ouvert, action,
        {
            basculer()
            if (!ouvert) {
                portee.launch {
                    withFrameNanos { }
                    ancre.bringIntoView()
                }
            }
        },
        Modifier.bringIntoViewRequester(ancre).testTag(repere),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { contenu() }
    }
}
