// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.acces

import fr.coprofirst.api.modeles.AccesAdminBody
import fr.coprofirst.api.modeles.AccesAdminOut
import fr.coprofirst.api.modeles.PersonneExterieureBody
import fr.coprofirst.api.modeles.StatutAcces
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.lue
import fr.coprofirst.app.commun.perimetres.ArbreDesPerimetres
import fr.coprofirst.app.commun.perimetres.ChoixDePerimetres
import fr.coprofirst.app.fonctions.monlot.Bail
import java.io.Serializable

/** Qui détient un badge : un lot ou un résident, une personne extérieure, un prestataire — ou personne, il est en stock (coprofirst#4370). */
internal enum class Detenteur { Lot, Personne, Prestataire, Stock }

/** Ce qui délie, à la correction : absent, le serveur ne changerait rien. À l'enregistrement, « aucun » est une clé absente. */
private const val DELIE = 0

/**
 * La saisie d'un accès du parc (`saisie-acces.ts`, #821) : vierge ([nouvelle], #855), ou reprise de ce que le serveur sert, puis rendue en
 * corps de requête. Le détenteur choisi écarte les autres : un badge de prestataire part sans lot ni porteur, un badge de lot délie le prestataire.
 */
internal data class SaisieAcces(
    val code: String,
    val detenteur: Detenteur,
    val lot: Int?,
    val porteur: Int?,
    /** Le bail dont le LOCATAIRE l'a en main, inscrit ou non — exclusif du porteur (coprofirst#3958). */
    val bail: Int?,
    /** Il était chez le locataire : le quitter le lui reprend. */
    val avaitBail: Boolean,
    val prestataire: Int?,
    val personne: PersonneExterieure,
    /** Une personne extérieure l'avait : la quitter efface sa fiche. */
    val avaitPersonne: Boolean,
    /** Ce qu'il ouvre ; vide : « on ne sait pas », jamais « toute la copropriété ». */
    val perimetres: Set<String>,
    val statut: String,
    val exceptionCs: Boolean,
    val commentaire: String,
    val noteOccupant: String,
    /** Le numéro du dossier (TK-…) dont le geste relève. */
    val dossier: String = "",
    /** Un accès que le parc n'a pas encore : rien à délier, et aucun stock où le remettre — on y entre par « Ajouter au stock ». */
    val nouvel: Boolean = false,
) : Serializable {
    /** Qui peut le détenir. */
    val detenteurs: List<Detenteur> get() = Detenteur.entries.filterNot { nouvel && it == Detenteur.Stock }

    /** Un code, et un détenteur selon le choix. */
    val incomplete: Boolean
        get() = code.isBlank() || when (detenteur) {
            Detenteur.Stock -> false
            Detenteur.Prestataire -> prestataire == null
            Detenteur.Personne -> lot == null || personne.incomplete
            Detenteur.Lot -> lot == null && porteur == null
        }

    /** Ce locataire l'a en main ; sans lot choisi, le sien devient celui du badge. */
    fun confierAuLocataire(chez: Bail) = copy(bail = chez.id, porteur = null, lot = lot ?: chez.lotId)

    /** Ce compte l'a en main ; `null` : personne de connu. */
    fun confierAuCompte(compte: Int?) = copy(bail = null, porteur = compte)

    /** Un autre lot : le locataire de l'ancien ne l'a plus, et un compte locataire du nouveau l'a par son bail. */
    fun changerDeLot(lot: Int?, baux: List<Bail>): SaisieAcces {
        val ailleurs = lot != null && baux.any { it.id == bail && it.lotId != lot }
        val suivie = copy(lot = lot, bail = bail.takeUnless { ailleurs })
        val sien = if (lot == null || suivie.porteur == null) null else suivie.locatairesProposes(baux).firstOrNull { it.locataireId == suivie.porteur }
        return sien?.let(suivie::confierAuLocataire) ?: suivie
    }

    /** Ceux du lot choisi, ou de tous les baux en cours ; celui qui l'a déjà y reste, même d'un autre lot. */
    fun locatairesProposes(baux: List<Bail>): List<Bail> = baux.filter { it.id == bail || it.proposable(lot) }

    /**
     * Une porte touchée : la règle de tout sélecteur de lieux ([ChoixDePerimetres]), à ceci près que rien ne s'y choisit d'office. Vidée,
     * la liste le reste : une télécommande n'ouvre pas « toute la copropriété ».
     */
    fun basculer(porte: String, arbre: ArbreDesPerimetres): SaisieAcces {
        val defaut = arbre.defaut?.code
        if (porte == defaut) return copy(perimetres = if (porte in perimetres) perimetres - porte else perimetres + porte)
        return copy(perimetres = ChoixDePerimetres(perimetres).basculer(porte, arbre).codes.takeUnless { it == setOfNotNull(defaut) }.orEmpty())
    }

    /** Le corps envoyé : `0` délie à la correction, un texte vide efface, une liste vide de périmètres se dit. */
    fun corps(): AccesAdminBody {
        val chez = bail.takeIf { detenteur == Detenteur.Lot }
        val delie = DELIE.takeUnless { nouvel }
        return AccesAdminBody(
            code = code.trim(),
            porteurId = when {
                detenteur == Detenteur.Stock -> delie
                detenteur != Detenteur.Lot || chez != null -> null
                else -> porteur ?: delie
            },
            bailId = chez ?: DELIE.takeIf { avaitBail },
            lotId = lot.takeIf { detenteur == Detenteur.Lot || detenteur == Detenteur.Personne } ?: delie,
            prestataireId = prestataire.takeIf { detenteur == Detenteur.Prestataire } ?: delie,
            personneExterieure = personne.takeIf { detenteur == Detenteur.Personne }?.saisie()
                ?.let { PersonneExterieureBody(it.fonction, it.nom, it.telephone, it.courriel) },
            sansPersonneExterieure = avaitPersonne && detenteur != Detenteur.Personne,
            perimetreCible = perimetres.toList(),
            // Un état né après cette version reste celui du serveur.
            statut = StatutAcces.entries.firstOrNull { it != StatutAcces.UNKNOWN_DEFAULT_OPEN_API && it.value == statut },
            ticketNumero = dossier.trim().ifEmpty { null },
            exceptionCs = exceptionCs,
            commentaire = commentaire.trim(),
            noteOccupant = noteOccupant.trim(),
        )
    }

    companion object {
        /** La longueur du commentaire et de la note, au serveur (`maxLength` d'`AccesAdminBody`) : `SaisieAccesTest` l'y relit. */
        const val TEXTE_MAX = 1000

        /** « Enregistrer un accès » : actif, à un lot ou à un résident qui restent à dire (`saisieVierge`). */
        fun nouvelle() = SaisieAcces(
            code = "", detenteur = Detenteur.Lot, lot = null, porteur = null, bail = null, avaitBail = false, prestataire = null,
            personne = PersonneExterieure("", ""), avaitPersonne = false, perimetres = emptySet(), statut = StatutAcces.ACTIF.value,
            exceptionCs = false, commentaire = "", noteOccupant = "", nouvel = true,
        )

        fun de(servi: AccesAdminOut, baux: List<Bail>): SaisieAcces {
            val bail = servi.bailDuBadge(baux)
            val personne = servi.personneExterieure?.lue()
            return SaisieAcces(
                code = servi.code,
                detenteur = when {
                    servi.prestataireId != null -> Detenteur.Prestataire
                    personne != null -> Detenteur.Personne
                    servi.lotId == null && servi.porteurId == null && bail == null -> Detenteur.Stock
                    else -> Detenteur.Lot
                },
                lot = servi.lotId,
                porteur = servi.porteurId.takeIf { bail == null },
                bail = bail,
                avaitBail = servi.bailId != null || (bail != null && servi.chezLocataire),
                prestataire = servi.prestataireId,
                personne = personne?.aCorriger ?: PersonneExterieure("", ""),
                avaitPersonne = personne != null,
                perimetres = servi.perimetreCible.orEmpty().toSet(),
                statut = servi.statut.value,
                exceptionCs = servi.exceptionCs == true,
                commentaire = servi.commentaire.orEmpty(),
                noteOccupant = servi.noteOccupant.orEmpty(),
            )
        }

        /** Le bail de qui l'a déjà : le sien, ou — remis sans bail — celui du lot, si le badge n'est pas au nom d'un autre compte. */
        private fun AccesAdminOut.bailDuBadge(baux: List<Bail>): Int? {
            if (bailId != null) return bailId
            val sonLot = lotId ?: return null
            return baux.filter { it.proposable(sonLot) }.firstOrNull { if (porteurId != null) it.locataireId == porteurId else chezLocataire }?.id
        }

        private fun Bail.proposable(lot: Int?) = enCours && !locataireNomServi.isNullOrBlank() && (lot == null || lotId == lot)
    }
}
