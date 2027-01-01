// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.acces

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.CommandeAccesCreate.Raison
import fr.coprofirst.api.modeles.PrixType
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Choix
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.EnteteRequis
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.formats.FormatsDuSite

/** Les repères des champs d'une demande de badge (#812, #826) ; l'app iOS prend les mêmes (coprofirst-ios#908). */
object ReperesDemandeAcces {
    const val LOT = "acces.demande.lot"
    fun raison(code: String) = "acces.demande.raison.$code"
    const val COMMENTAIRE = "acces.demande.commentaire"
    const val FACTURATION = "acces.demande.facturation"
}

/** La quantité qu'une demande admet (le pas de l'iOS). */
private val QUANTITES = 1..5

/** « Type d'accès » : l'une des deux familles. */
@Composable
fun ChoixTypeAcces(type: TypeAcces, choisir: (TypeAcces) -> Unit) {
    Libelle(stringResource(R.string.monlot_type_d_acces))
    Column(Modifier.selectableGroup()) {
        TypeAcces.entries.forEach { t -> Choix(t.libelle, t == type) { choisir(t) } }
    }
}

/**
 * Quoi, pour quel lot, combien (`ChampsDemandeAcces.svelte`) : les mêmes champs pour le résident qui demande et pour le conseil qui
 * saisit en son nom (#826). `lots` : ceux du demandeur, et leur nom ; `requis` : le lot se marque tant qu'il manque.
 */
@Composable
fun ObjetDeLaDemande(
    type: TypeAcces,
    choisirType: (TypeAcces) -> Unit,
    lots: List<Pair<Int, String>>,
    lot: Int?,
    choisirLot: (Int) -> Unit,
    quantite: Int,
    changerQuantite: (Int) -> Unit,
    requis: Boolean = true,
) {
    ChoixTypeAcces(type, choisirType)
    if (requis) EnteteRequis(stringResource(R.string.monlot_lot_concerne), vide = lot == null) else Libelle(stringResource(R.string.monlot_lot_concerne))
    Column(Modifier.selectableGroup().testTag(ReperesDemandeAcces.LOT)) {
        lots.forEach { (id, nom) -> Choix(nom, lot == id) { choisirLot(id) } }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.monlot_quantite), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = { changerQuantite(quantite - 1) }, enabled = quantite > QUANTITES.first) {
            Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.monlot_moins))
        }
        Text(FormatsDuSite.nombre(quantite), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { changerQuantite(quantite + 1) }, enabled = quantite < QUANTITES.last) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.monlot_plus))
        }
    }
}

/** Qui lit le commentaire d'une demande : son libellé, son aide, et un exemple. */
class CommentaireDeDemande(@param:StringRes val libelle: Int, @param:StringRes val aide: Int, @param:StringRes val exemple: Int? = null)

/** Pourquoi, et une précision : le motif est requis ; le commentaire change de lecteurs selon qui l'écrit. */
@Composable
fun MotifEtCommentaire(raison: Raison?, choisir: (Raison) -> Unit, champ: CommentaireDeDemande, commentaire: String, ecrire: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EnteteRequis(stringResource(R.string.monlot_motif), vide = raison == null)
        FlowCapsules(Modifier.selectableGroup(), espace = 8.dp) {
            DemandesDeBadge.raisons.forEach { (valeur, libelle) ->
                Pastille(stringResource(libelle), raison == valeur, Modifier.testTag(ReperesDemandeAcces.raison(valeur.value)), role = Role.RadioButton) { choisir(valeur) }
            }
        }
    }
    OutlinedTextField(
        value = commentaire,
        onValueChange = { ecrire(it.take(DemandesDeBadge.COMMENTAIRE_MAX)) },
        label = { Text(stringResource(champ.libelle)) },
        placeholder = champ.exemple?.let { { Text(stringResource(it)) } },
        supportingText = { Text(stringResource(champ.aide)) },
        minLines = 2,
        maxLines = 6,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().testTag(ReperesDemandeAcces.COMMENTAIRE),
    )
}

/** Ce que le syndic facturera, et à qui ; `centimes` : `null` quand aucun prix n'est réglé. */
data class Facturation(val auBailleur: Boolean, val centimes: Int?) {
    companion object {
        /** À dire avant d'envoyer. Sans prix réglé, rien à annoncer au propriétaire ; pour un locataire, si : son bailleur paiera. */
        fun annoncee(prix: List<PrixType>, auBailleur: Boolean, type: TypeAcces, quantite: Int): Facturation? {
            val centimes = prix.firstOrNull { it.type == type.code }?.prixCentimes?.let { it * quantite }
            return Facturation(auBailleur, centimes).takeIf { auBailleur || centimes != null }
        }
    }
}

/** À qui l'annonce parle : au demandeur (« Votre bailleur… »), ou au conseil qui saisit pour lui (« Son bailleur… »). */
class PhrasesDeFacturation(
    @param:StringRes val aLui: Int,
    @param:StringRes val bailleur: Int,
    @param:StringRes val bailleurMontant: Int,
    @param:StringRes val suiteBailleur: Int,
)

/** Ce que le syndic facturera, lu avant d'envoyer. Rien à annoncer, ou illisible : l'encart se tait — il n'annonce pas « gratuit ». */
@Composable
fun AnnonceDeFacturation(annonce: Facturation?, phrases: PhrasesDeFacturation) {
    if (annonce == null) return
    val montant = annonce.centimes?.let { FormatsDuSite.montant(it / 100.0) }
    EncartAvertissement(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.testTag(ReperesDemandeAcces.FACTURATION)) {
        val couleur = LocalCouleurs.current.warningTexte
        val titre = when {
            !annonce.auBailleur -> stringResource(phrases.aLui, montant.orEmpty())
            montant == null -> stringResource(phrases.bailleur)
            else -> stringResource(phrases.bailleurMontant, montant)
        }
        Note(titre, couleur = couleur, fort = true)
        if (annonce.auBailleur) Note(stringResource(phrases.suiteBailleur), couleur = couleur)
    }
}
