// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.NoteEnCarte
import fr.coprofirst.app.commun.constats.ListeDeConstats
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.session.ErreurService

/** La note qui tient la place du tableau des charges (calculé dans le front du site). */
@Composable
fun ChargesSurLeSite() = NoteEnCarte(stringResource(R.string.monlot_charges_sur_le_site), stringResource(R.string.monlot_charges))

/**
 * Les caractéristiques d'un lot (`CaracteristiquesLot.svelte`), dans l'ordre du site : ce
 * que la carte met avant, puis Type, Étage, Superficie, Porte ou place, Nom courant,
 * Désignation du règlement, Situé dans, Desservi par — puis ce que le propriétaire doit savoir.
 * Le nom courant et la désignation se taisent quand l'installation ne les sert pas (#672).
 */
@Composable
fun CaracteristiquesDuLot(lot: LotDuCompte, avant: List<Pair<String, String>> = emptyList()) {
    val lignes = avant.toMutableList()
    if (lot.type != null) lignes += stringResource(R.string.monlot_type) to lot.typeLu
    lot.etageLu?.let { lignes += stringResource(R.string.monlot_etage) to it }
    // Comme l'iOS : `fmtNombre` partout (« 64,5 m² »), le site écrivant ici la valeur brute (coprofirst#2507).
    lot.superficie?.let { lignes += stringResource(R.string.monlot_superficie) to stringResource(R.string.monlot_superficie_valeur, FormatsDuSite.nombre(it)) }
    lot.numeroUsage?.takeIf { it.isNotEmpty() }?.let { lignes += stringResource(R.string.monlot_porte_ou_place) to it }
    lot.nomCourant?.let { lignes += stringResource(R.string.monlot_nom_courant) to it }
    lot.designationReglement?.let { lignes += stringResource(R.string.monlot_designation_reglement) to it }
    lot.perimetres("situe_dans")?.let { lignes += stringResource(R.string.monlot_situe_dans) to it }
    lot.perimetres("desservi_par")?.let { lignes += stringResource(R.string.monlot_desservi_par) to it }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lignes.forEach { (libelle, valeur) -> LigneFiche(libelle, valeur) }
        // Les constats du lot (`ConstatsLots.svelte`), ce qui bloque d'abord : le rendu commun (`ListeDeConstats`).
        if (lot.alertes.isNotEmpty()) ListeDeConstats(lot.alertes, Modifier.padding(top = 4.dp))
    }
}

/** Une lecture de l'écran qui a échoué, à la place de ce qu'elle aurait montré : ce qui manque, puis la raison. */
@Composable
fun LectureImpossible(titre: Int, erreur: ErreurService) {
    Text(stringResource(titre), style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text)
    MessageErreur(erreur)
}

/** La date d'entrée d'un bail (`entreeDuBail`, `bail.ts`) : « non renseignée » quand personne ne la connaît (coprofirst#3956). */
@Composable
fun entreeLue(date: String, connue: Boolean, format: (String) -> String = FormatsDuSite::dateCourte): String =
    if (connue) format(date) else stringResource(R.string.monlot_entree_non_renseignee)

/** La tête d'une carte de « Mes lots & accès » : son titre, annoncé comme tel, et ce qui le complète à droite. */
@Composable
fun TeteDeCarte(titre: String, complement: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            titre,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = LocalCouleurs.current.text,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        complement()
    }
}

/** « Lot 312 » : un lot que le serveur ne nomme pas. */
@Composable
private fun LotDuCompte.parNumero(): String = pluralStringResource(R.plurals.constats_lots, 1, numero)

/** Le lot en tête de sa carte, dans la langue de l'écran. */
@Composable
fun LotDuCompte.intitule(): String = intitule(parNumero())

/** Le lot dans une liste ou un choix, dans la langue de l'écran. */
@Composable
fun LotDuCompte.designation(): String = designation(parNumero())

/** Une carte de lot : son intitulé (« Bât. A / Logement 21 (lot 15) »), un complément en tête, ses caractéristiques, un pied. */
@Composable
fun CarteLot(
    lot: LotDuCompte,
    avant: List<Pair<String, String>> = emptyList(),
    complement: @Composable () -> Unit = {},
    pied: @Composable () -> Unit = {},
) {
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TeteDeCarte(lot.intitule(), complement)
            CaracteristiquesDuLot(lot, avant)
            pied()
        }
    }
}

/** Un texte sourd : un état vide, une précision. */
@Composable
internal fun Sourd(texte: String) = Text(texte, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)

/** Le squelette d'une fiche ou d'une ligne de la recherche : une carte grisée. */
@Composable
internal fun SqueletteFiche() {
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.squelette_prenom_nom), style = MaterialTheme.typography.titleMedium)
            repeat(3) { LigneFiche(stringResource(R.string.squelette_libelle), stringResource(R.string.squelette_valeur)) }
        }
    }
}
