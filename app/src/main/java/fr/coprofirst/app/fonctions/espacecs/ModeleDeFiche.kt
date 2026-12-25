// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.AccesDeMaFiche
import fr.coprofirst.api.modeles.AccesFiche
import fr.coprofirst.api.modeles.AffaireFiche
import fr.coprofirst.api.modeles.BailFiche
import fr.coprofirst.api.modeles.CommandeFiche
import fr.coprofirst.api.modeles.CompteFiche
import fr.coprofirst.api.modeles.DelegationFiche
import fr.coprofirst.api.modeles.FichePersonne
import fr.coprofirst.api.modeles.LotDeLaPersonne
import fr.coprofirst.api.modeles.MaFiche
import fr.coprofirst.api.modeles.MandatFiche
import fr.coprofirst.api.modeles.Participation
import fr.coprofirst.api.modeles.PersonneLiee
import fr.coprofirst.api.modeles.PersonneNommee
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.texte.nulSiVide
import java.time.LocalDate
import java.time.OffsetDateTime

/*
 * Ce que l'écran d'une fiche montre, d'où qu'elle vienne : celle que lit le conseil (`FichePersonne`, `FicheLot`,
 * `FicheSansCompte`) et celle que chacun lit de lui-même (`MaFiche`, coprofirst#4026, #696). Le serveur les sert par deux
 * familles de types : la seconde ne porte ni la coordonnée d'un autre, ni un commentaire du conseil, ni « À vérifier », et
 * l'app garde cette séparation — le type du conseil n'est jamais rendu facultatif pour servir l'autre. Chaque famille a ici
 * sa lecture ; les sections, elles, ne s'écrivent qu'une fois.
 *
 * Un identifiant `null` n'ouvre rien : « Ma fiche » ne mène ni à la fiche d'un lot, ni à celle d'une autre personne.
 */

/** La fiche d'une personne inscrite. */
internal class FicheDUnePersonne(
    val compte: CompteFiche,
    val lots: List<LotDeFiche>,
    val baux: List<BailDeFiche>,
    val mandats: List<MandatDeFiche>,
    val delegations: List<DelegationDeFiche>,
    val acces: List<AccesDeFiche>,
    val dossiers: List<DossierDeFiche>,
    val participation: Participation,
    val commandes: List<CommandeFiche>,
    val demandeProfilEnAttente: Boolean,
)

internal class LotDeFiche(
    /** Le lot, à situer sur le plan ; `id`, lui, mène à sa fiche. */
    val lot: Int,
    val nom: String?,
    val id: Int?,
    val situation: String?,
    val lien: String?,
    val occupants: List<PersonneLiee>,
    val coproprietaires: List<PersonneLiee>,
)

internal class BailDeFiche(
    val lotNom: String?,
    val lotId: Int?,
    val statut: String,
    val locataire: PersonneLiee,
    val bailleur: PersonneLiee,
    val entree: LocalDate,
    val entreeConnue: Boolean,
    val sortie: LocalDate?,
    /** Les objets remis, puis les notes : une ligne chacun. */
    val remis: List<String>,
)

internal class MandatDeFiche(
    val lotNom: String?,
    val lotId: Int?,
    val actif: Boolean,
    val mandataire: PersonneLiee,
    val bailleur: PersonneLiee,
    val debut: LocalDate,
    val fin: LocalDate?,
)

internal class DelegationDeFiche(val statut: String?, val mandant: PersonneLiee, val aidant: PersonneLiee, val debut: LocalDate, val fin: LocalDate?)

/** Un accès, ses porteurs un par un et son lot, chacun vers sa fiche. */
internal class AccesDeFiche(val acces: AccesDuParc, val porteurs: List<PersonneLiee>, val lotId: Int?)

internal class DossierDeFiche(
    val id: Int,
    val numero: String,
    val titre: String,
    val etat: String?,
    val close: Boolean,
    val lotNom: String?,
    val creeLe: OffsetDateTime,
    val fermeLe: OffsetDateTime?,
    val auteur: PersonneLiee?,
)

// La fiche lue par le conseil.

internal fun FichePersonne.enFiche() = FicheDUnePersonne(
    compte, lots.orEmpty().map { it.enFiche() }, baux.orEmpty().map { it.enFiche() }, mandats.orEmpty().map { it.enFiche() },
    delegations.orEmpty().map { it.enFiche() }, acces.orEmpty().map { it.enFiche() }, affaires.orEmpty().map { it.enFiche() },
    participation ?: Participation(), commandes.orEmpty(), demandeProfilEnAttente == true,
)

internal fun LotDeLaPersonne.enFiche() = LotDeFiche(
    id, nomDuLot, id, jointsParPoint(libelleTypeComplet, batimentNom, etageLibelleComplet), typeLienLibelle?.nulSiVide(), occupants.orEmpty(), coproprietaires.orEmpty(),
)

internal fun BailFiche.enFiche() = BailDeFiche(
    lotNom, lotId, statut.value, locataire, bailleur, dateEntree, dateEntreeConnue != false, dateSortieReelle ?: dateSortiePrevue,
    objets.orEmpty().map { quantite(it.quantite, it.libelle) } + listOfNotNull(notes?.nulSiVide()),
)

internal fun MandatFiche.enFiche() = MandatDeFiche(lotNom, lotId, actif, mandataire, bailleur, dateDebut, dateFin)

private fun DelegationFiche.enFiche() =
    DelegationDeFiche(statutLibelle?.nulSiVide(), PersonneLiee(mandantNom, mandantId), PersonneLiee(aidantNom, aidantId), dateDebut, dateFin)

/**
 * Sans porteur nommé un par un (un stock, un prestataire, ou une installation d'avant le contrat 3.38.0), `porteur_nom` et
 * son seul lien (#666).
 */
internal fun AccesFiche.enFiche() = AccesDeFiche(lu(), porteurs.orEmpty().ifEmpty { listOf(PersonneLiee(porteurNom, porteurId)) }, lotId)

internal fun AffaireFiche.enFiche() = DossierDeFiche(
    id, numero, titre, etatLibelle?.nulSiVide(), close == true, lotNom?.nulSiVide(), creeLe, fermeLe,
    auteur?.takeIf { it.nom.isNotBlank() } ?: auteurNom?.nulSiVide()?.let { PersonneLiee(it) },
)

/**
 * La fiche que chacun lit de lui-même (#696) : des noms, sans rien qui mène à la fiche d'un lot ou d'une autre personne. La
 * note d'un accès est celle que le conseil ADRESSE à l'occupant (`note_occupant`) ; son commentaire ne se sert pas ici.
 */
internal fun MaFiche.enFiche() = FicheDUnePersonne(
    compte = compte,
    lots = lots.orEmpty().map {
        LotDeFiche(
            it.id, it.nomDuLot, null, jointsParPoint(it.libelleTypeComplet, it.batimentSituation, it.etageLibelleComplet), it.typeLienLibelle?.nulSiVide(),
            it.occupants.orEmpty().map(::nommee), it.coproprietaires.orEmpty().map(::nommee),
        )
    },
    baux = baux.orEmpty().map {
        BailDeFiche(
            it.lotNom, null, it.statut, nommee(it.locataire), nommee(it.bailleur), it.dateEntree, it.dateEntreeConnue != false,
            it.dateSortieReelle ?: it.dateSortiePrevue,
            it.objets.orEmpty().map { objet -> quantite(objet.quantite, objet.libelle) } + listOfNotNull(it.notes?.nulSiVide()),
        )
    },
    mandats = mandats.orEmpty().map { MandatDeFiche(it.lotNom, null, it.actif, nommee(it.mandataire), nommee(it.bailleur), it.dateDebut, it.dateFin) },
    delegations = delegations.orEmpty().map {
        DelegationDeFiche(it.statutLibelle?.nulSiVide(), PersonneLiee(it.mandantNom), PersonneLiee(it.aidantNom), it.dateDebut, it.dateFin)
    },
    acces = acces.orEmpty().map { AccesDeFiche(it.lu(), it.porteurs.orEmpty().map(::nommee).ifEmpty { listOf(PersonneLiee(it.porteurNom)) }, null) },
    dossiers = affaires.orEmpty().map {
        val auteur = nommee(it.auteur).takeIf { a -> a.nom.isNotBlank() }
        DossierDeFiche(it.id, it.numero, it.titre, it.etatLibelle?.nulSiVide(), it.close == true, it.lotNom?.nulSiVide(), it.creeLe, it.fermeLe, auteur)
    },
    participation = participation ?: Participation(),
    commandes = commandes.orEmpty(),
    demandeProfilEnAttente = demandeProfilEnAttente == true,
)

/** Un nom, sans compte dit ni coordonnée : c'est tout ce que « Ma fiche » sert d'un autre. */
private fun nommee(personne: PersonneNommee) = PersonneLiee(personne.nom)

private fun AccesDeMaFiche.lu() = AccesDuParc(
    TypeAcces.entries.firstOrNull { it.code == typeAcces } ?: TypeAcces.Vigik, id, code, porteurNom, porteurRang = 0,
    lotLibelle = lotLibelle, statut = statut, chezLocataire = chezLocataire == true, perimetreLibelle = perimetreLibelle.orEmpty(),
    personneExterieure = personneExterieure?.let { PersonneExterieure(it.fonction, it.nom) },
    libelleType = typeLibelle, locataireNom = locataireNom, noteOccupant = noteOccupant?.nulSiVide(),
)
