// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.acces

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.CommandeAccesCreate.Raison
import fr.coprofirst.api.modeles.DemandeLigne
import fr.coprofirst.api.modeles.StatutCommande
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.ReplisServis

/**
 * Les mots d'une demande de badge ou de télécommande (`demandes-acces.ts`, #812), dits de même à qui la fait et au conseil qui la
 * traite. Les étapes, leur ordre et le suivi viennent du serveur : rien ici ne les recalcule.
 */
object DemandesDeBadge {
    /** Le commentaire du demandeur, celui du conseil et le motif d'un refus, à la longueur du serveur. */
    const val COMMENTAIRE_MAX = 1000

    /** Pourquoi on demande un badge, dans l'ordre du site. */
    val raisons: List<Pair<Raison, Int>> = listOf(
        Raison.PERTE to R.string.demandes_perte, Raison.VOL to R.string.demandes_vol, Raison.SUPPLEMENTAIRE to R.string.demandes_supplementaire,
    )

    /** « 2 × Badge Vigik » : ce qui est demandé, nommé par le serveur. */
    fun objet(quantite: Int, type: String): String = if (quantite > 1) "${FormatsDuSite.nombre(quantite)} × $type" else type
}

/** Le motif servi (`raison`) ; une demande d'avant les motifs n'en a pas. */
@Composable
fun raisonDite(code: String?): String {
    @StringRes val connue = DemandesDeBadge.raisons.firstOrNull { it.first.value == code }?.second
    return when {
        code == null -> stringResource(R.string.arrivee_non_precise)
        connue == null -> ReplisServis.VALEUR
        else -> stringResource(connue)
    }
}

/** Où en est une demande, en un mot et sa teinte (`etatDemande`) ; le serveur dit l'étape et le nombre d'étapes. */
@Composable
fun EtatDeDemande(demande: DemandeLigne, modifier: Modifier = Modifier) {
    val (libelle, teinte) = when {
        demande.statut == StatutCommande.REFUSEE -> stringResource(R.string.demandes_refusee) to "badge-red"
        demande.statut == StatutCommande.ACCEPTEE -> stringResource(R.string.demandes_terminee) to "badge-green"
        demande.statut != StatutCommande.EN_ATTENTE -> ReplisServis.ETAT to "badge-gray"
        demande.enAttenteDeStock == true -> stringResource(R.string.demandes_attente_stock) to "badge-orange"
        demande.rang <= 1 -> stringResource(R.string.demandes_nouvelle) to "badge-blue"
        else -> etapeDite(demande.rang, demande.total) to "badge-blue"
    }
    PastilleTeinte(libelle, teinte, modifier, compacte = true)
}

/** « Étape 3 sur 6 ». */
@Composable
fun etapeDite(rang: Int, total: Int): String = stringResource(R.string.demandes_etape, FormatsDuSite.nombre(rang), FormatsDuSite.nombre(total))
