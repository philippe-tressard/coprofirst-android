// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.AccesOut
import fr.coprofirst.api.modeles.AccesPorteur
import fr.coprofirst.api.modeles.BailLocataireOut
import fr.coprofirst.api.modeles.BailArrivantOut
import fr.coprofirst.api.modeles.BailOut
import fr.coprofirst.api.modeles.LocationOut
import fr.coprofirst.api.modeles.LotRead
import fr.coprofirst.api.modeles.ObjetOut
import fr.coprofirst.api.modeles.ObjetRecuOut
import fr.coprofirst.api.modeles.StatutBail
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.acces.lue
import fr.coprofirst.app.commun.constats.ConstatServi
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.session.ErreurService
import java.time.LocalDate

/*
 * Ce que « Mes lots & accès » affiche, lu des types GÉNÉRÉS (`LotRead`, `AccesPorteur`,
 * `BailOut`…) par UN branchement chacun (`lu()`) — le même pour le service réel et pour
 * les réponses de test, comme l'iOS (`LotDuCompte.init(_:)`). La famille d'un accès est
 * commune : `TypeAcces` (commun/acces).
 */

/** Un lot du compte (`LotRead`, lu dans `/lots/mes-lots`). */
data class LotDuCompte(
    val id: Int,
    val numero: String,
    val type: String? = null,
    val typeAppartement: String? = null,
    val etage: Int? = null,
    val superficie: Double? = null,
    val batimentNom: String? = null,
    /** Mon lien au lot : `locataire` pour un lot que je LOUE. */
    val typeLien: String? = null,
    /** La porte ou la place, ce que le résident dit (« 5 & 6 »). */
    val numeroUsage: String? = null,
    /** Le nom que les résidents emploient (« Local à vélos »), saisi par la copropriété : il ne se traduit pas (coprofirst#3959, #672). */
    val nomCourant: String? = null,
    /** La mention de l'état descriptif (« Remise »), qui fait foi (coprofirst#3959, #672). */
    val designationReglement: String? = null,
    val perimetres: List<PerimetreDuLot> = emptyList(),
    val alertes: List<ConstatServi> = emptyList(),
    /** « Appartement – T3 », « 2ème » : les libellés que l'API calcule. */
    val libelleTypeComplet: String? = null,
    /**
     * « Place 50 (lot 490) », « Local à vélos (lot 12) » : le nom SERVI (`nom_du_lot`, `lot_nom` d'un bail), dans la langue
     * du lecteur — la porte ou la place d'abord, le numéro de l'acte ensuite (coprofirst#3975, #675). `null` : une
     * installation d'avant `VersionContrat.NOM_DU_LOT`, dont le nom porte le numéro de l'acte à la place de la porte.
     */
    val nom: String? = null,
    /** « Logement », « Cave », « Parking » (`libelle_nature`, coprofirst#3955, #667). */
    val libelleNature: String? = null,
    val etageLibelle: String? = null,
) {
    val loue: Boolean get() = typeLien == "locataire"

    /**
     * Le lot et son bâtiment, en tête de sa carte (`lotSitue`, `nom-lot.ts`) : « Bât. 1 / Logement 321 (lot 312) »,
     * « Place 50 (lot 490) » sans bâtiment. Le nom ne se recompose jamais ici ; sans lui, « Bât. 1 / 312 ».
     *
     * Divergence déclarée (d'étape, coprofirst-ios#783) : d'une installation d'avant `VersionContrat.NOM_DU_LOT`, l'iOS
     * affiche encore le nom servi, qui y dit le numéro de l'acte (« Place 490 »).
     */
    val intitule: String
        get() = if (nom == null) "${batimentNom ?: FormatsDuSite.TIRET} / $numero" else listOfNotNull(batimentNom, nom).joinToString(" / ")

    /**
     * Le lot dans une liste ou un choix, sans ses caractéristiques à côté : son intitulé, qui dit déjà ce qu'il est ; sans nom
     * servi, son nom courant ou sa nature à la suite — « Bât. 1 / 312 · Logement ».
     */
    val designation: String
        get() = if (nom == null) intitule + Separateur.point + (nomCourant ?: servi(libelleNature) ?: typeLu) else intitule

    /** Le type : le libellé servi (`libelle_type_complet`), sinon la donnée brute — `lotTypeLabel` n'est jamais recopié. */
    val typeLu: String
        get() = servi(libelleTypeComplet)
            ?: listOfNotNull(type, typeAppartement).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { FormatsDuSite.TIRET }

    /** L'étage : le libellé servi (`etage_libelle`), sinon le nombre brut — `etageLabel` n'est jamais recopié. */
    val etageLu: String? get() = servi(etageLibelle) ?: etage?.toString()

    /** Les périmètres d'une relation (`situe_dans`, `desservi_par`), réunis ; `null` s'il n'y en a pas. */
    fun perimetres(relation: String): String? =
        perimetres.filter { it.relation == relation }.map { it.libelle }.takeIf { it.isNotEmpty() }?.joinToString(", ")
}

/** Un libellé servi : vide, il n'est pas servi (le contrat le donne `""` par défaut). */
private fun servi(libelle: String?): String? = libelle?.takeIf { it.isNotEmpty() }

data class PerimetreDuLot(val libelle: String, val relation: String)

/** Un badge ou une télécommande (`AccesPorteur` ou `AccesOut`). */
data class AccesDetenu(
    val id: Int,
    val code: String,
    val statut: String,
    /** `vigik` ou `telecommande` — celui de la ROUTE qui l'a servi (`AccesPorteur` ne le porte pas), ou celui d'`AccesOut`. */
    val type: String,
    override val chezLocataire: Boolean = false,
    override val bailId: Int? = null,
    /** La personne extérieure qui l'a en main (`personne_exterieure`, contrat 3.18.0), lue par les copropriétaires du lot. */
    val personneExterieure: PersonneExterieure? = null,
    /** Le lecteur peut le confier, corriger la fiche ou le reprendre (`peut_confier` servi, contrat 3.18.0). */
    val peutConfier: Boolean = false,
    /** Le lot, nommé par le serveur dans la langue de la requête (`lot_libelle`, « Logement 12 ») ; `null` : aucun. */
    val lotLibelle: String? = null,
    /** Ce nom dit la porte ou la place ; sinon le numéro de l'acte, et l'écran le dit (`nomDeLot`, #692). */
    val lotParLaPorte: Boolean = false,
    /**
     * La note que le conseil écrit POUR l'occupant (`note_occupant`, coprofirst#3849), sans ses blancs ;
     * `null` : aucune, ou une installation plus ancienne. Le `commentaire` du conseil n'est jamais lu ici.
     */
    val noteOccupant: String? = null,
    /** La dernière modification (`modifie_le`, coprofirst#3849), ISO ; sans son auteur, qui reste au conseil. */
    val modifieLe: String? = null,
    override val lotId: Int? = null,
    override val repriseSansBail: Boolean = false,
) : BadgeDUnLot {
    /**
     * « Confier » s'offre (`confiable` de `MesAcces.svelte`) : le serveur le permet, et le badge est
     * en main — ni perdu, ni chez le locataire.
     */
    val confiable: Boolean get() = peutConfier && statut != DonneesAcces.STATUT_PERDU && !chezLocataire
}

/** Un bail (`BailOut`). */
data class Bail(
    val id: Int,
    val lotId: Int,
    val statut: String,
    val locataireId: Int? = null,
    val locatairePrenom: String? = null,
    val locataireNom: String? = null,
    val locataireEmail: String? = null,
    val locataireTelephone: String? = null,
    val dateEntree: String,
    val dateSortiePrevue: String? = null,
    val dateSortieReelle: String? = null,
    val notes: String? = null,
    val objets: List<ObjetRemis> = emptyList(),
    /** `locataire_nom_affiche` servi. */
    val locataireNomServi: String? = null,
    /** Le bail d'un arrivant que le conseil a saisi (`bailleur_id` absent, #636) : personne n'a de badge à lui confier. */
    val sansBailleur: Boolean = false,
    /** La personne du locataire (`locataire_cle`, contrat 3.33.0, coprofirst#3936) ; `null` : une installation plus ancienne. */
    val personne: String? = null,
    /** Le conseil décide des badges de ce bail (`acces_par_le_conseil`) : aucun copropriétaire n'est inscrit sur le lot. */
    val accesParLeConseil: Boolean = false,
    /** La personne a déjà son message de bienvenue, du conseil ou le sien (`bienvenue_publiee`, coprofirst#3935, #670). */
    val bienvenuePubliee: Boolean = false,
    /** La personne est entrée depuis deux mois ou plus, jugé par le SERVEUR sur tous ses baux (`arrivee_ancienne`, coprofirst#3973, #679). */
    val arriveeAncienne: Boolean = false,
    /** Faux : personne ne connaît la date d'entrée, et `dateEntree` porte le jour de la SAISIE (`date_entree_connue`, coprofirst#3956, #667). */
    val entreeConnue: Boolean = true,
) {
    /**
     * `bailEnCours`, `front/src/lib/bail.ts`. Un statut que l'app ne connaît pas (#424) reste avec
     * les baux en cours : il ne sort ni des lots loués ni de la vue par locataire (#446).
     */
    val enCours: Boolean
        get() = statut == "actif" || statut == "en_cours_sortie" ||
            StatutBail.entries.none { it != StatutBail.UNKNOWN_DEFAULT_OPEN_API && it.value == statut }
    val termine: Boolean get() = statut == "termine"
    val nomLocataire: String get() = FormatsDuSite.nomServi(locataireNomServi)

    /** Le jour d'entrée, `null` si personne ne le connaît : jamais le jour de la saisie. */
    val entree: LocalDate? get() = if (entreeConnue) runCatching { LocalDate.parse(dateEntree) }.getOrNull() else null

    /**
     * Le regroupement du site (`parPersonne`) : la clé SERVIE, qui réunit les baux d'un même compte ou d'un même nom —
     * jamais recalculée ici. Sans elle, un même compte, ou ce bail seul (`ext_<id>`).
     */
    val cleLocataire: String get() = personne ?: locataireId?.toString() ?: "ext_$id"
}

/** Un objet remis au locataire (`ObjetOut`). */
data class ObjetRemis(
    val id: Int,
    val type: String,
    val libelle: String,
    val quantite: Int,
    val reference: String?,
    val statut: String,
    val remisLe: String?,
    val renduLe: String?,
)

/** Le bail vu du locataire (`BailLocataireOut`). */
data class BailDuLocataire(
    val id: Int,
    val statut: String,
    val lot: LotDuCompte,
    val dateEntree: String,
    val dateSortiePrevue: String?,
    val bailleurEmail: String?,
    val bailleurTelephone: String?,
    /** `bailleur_nom_affiche` servi, sinon prénom et nom. */
    val nomBailleur: String,
    val entreeConnue: Boolean = true,
)

/**
 * Un bail vu de son locataire, en cours ou terminé (`LocationOut`, contrat 4.5.0, coprofirst#3974, #676) : le bail commun,
 * sans notes, son lot, les badges confiés, et son propriétaire.
 */
data class Location(
    val bail: Bail,
    val lot: LotDuCompte,
    /** Les baux de même clé forment une carte ; vide sans bailleur inscrit. */
    val bailleurCle: String,
    /** `bailleur_nom_affiche` ; `null` : le propriétaire n'a pas de compte. */
    val nomBailleur: String?,
    val bailleurEmail: String?,
    val bailleurTelephone: String?,
    val badges: List<BadgeDuBail>,
)

/** Les baux du locataire : « je n'ai pas pu lire » n'est jamais « aucun bail ». */
sealed interface LocationsLues {
    /** Une installation plus ancienne : seul le bail en cours se lit (`BailDuLocataire`). */
    data object NonServies : LocationsLues
    data class Illisibles(val erreur: ErreurService) : LocationsLues
    data class Lues(val locations: List<Location>) : LocationsLues {
        val enCours: List<Location> get() = locations.filter { it.bail.enCours }
        val termines: List<Location> get() = locations.filter { it.bail.termine }
    }
}

/** Une demande d'accès (`CommandeAccesCreate`). */
data class DemandeAcces(
    val type: TypeAcces = TypeAcces.Vigik,
    val lotId: Int? = null,
    val quantite: Int = 1,
    val motif: String = "",
)

// ── Lus des types générés : le MÊME branchement pour le service réel et les tests ──

/** `parLaPorte` : l'installation nomme un lot par sa porte ou sa place (`VersionContrat.NOM_DU_LOT`) ; sinon son nom ne se lit pas. */
fun LotRead.lu(parLaPorte: Boolean = false) = LotDuCompte(
    id = id, numero = numero, type = type, typeAppartement = typeAppartement, etage = etage,
    superficie = superficie?.toDouble(), batimentNom = batimentNom, typeLien = typeLien, numeroUsage = numeroUsage,
    nomCourant = nomCourant?.nulSiVide(), designationReglement = designationReglement?.nulSiVide(),
    perimetres = perimetres.orEmpty().map { PerimetreDuLot(it.libelle, it.relation) },
    // Ce que le propriétaire doit savoir de son lot : le constat commun, sans ce qu'il cite (le lot même).
    alertes = alertes.orEmpty().map { ConstatServi(it.code, it.gravite, it.message) },
    libelleTypeComplet = libelleTypeComplet, nom = nomDuLot?.takeIf { parLaPorte }?.nulSiVide(), libelleNature = libelleNature, etageLibelle = etageLibelle,
)

/**
 * Un accès DÉTENU (`/acces/mes-vigiks`, `/acces/mes-telecommandes`) : son type est celui de la route.
 * Le geste « Confier » ne s'offre qu'à une installation qui sert sa route (`geste`, la porte de version) ; de même pour
 * `repriseSansBail`.
 */
fun AccesPorteur.lu(type: TypeAcces, geste: Boolean = false, repriseSansBail: Boolean = false, parLaPorte: Boolean = false) = AccesDetenu(
    id, code, statut.value, type.code, chezLocataire, bailId, personneExterieure?.lue(), geste && peutConfier == true,
    lotLibelle = lotLibelle?.takeIf { it.isNotBlank() }, lotParLaPorte = parLaPorte,
    noteOccupant = noteOccupant?.trim()?.takeIf { it.isNotEmpty() },
    modifieLe = modifieLe?.toString(),
    lotId = lotId, repriseSansBail = repriseSansBail,
)

/** Un accès CONFIÉ par un bailleur (`AccesOut`, qui porte son type). */
fun AccesOut.lu() = AccesDetenu(id, code, statut.value, type, chezLocataire, bailId)

fun BailOut.lu() = BailServi(
    id, lotId, statut.value, locataireId, locatairePrenom, locataireNom, locataireEmail, locataireTelephone,
    dateEntree, dateSortiePrevue, dateSortieReelle, notes, objets.orEmpty(), locataireNomAffiche, sansBailleur = false,
    personne = locataireCle, accesParLeConseil = false, entreeConnue = dateEntreeConnue != false,
).lu()

/** Un bail de la liste du conseil (`BailArrivantOut`, #636) : le même, dont le bailleur peut manquer. */
fun BailArrivantOut.lu() = BailServi(
    id, lotId, statut.value, locataireId, locatairePrenom, locataireNom, locataireEmail, locataireTelephone,
    dateEntree, dateSortiePrevue, dateSortieReelle, notes, objets.orEmpty(), locataireNomAffiche, sansBailleur = bailleurId == null,
    personne = locataireCle, accesParLeConseil = accesParLeConseil == true, entreeConnue = dateEntreeConnue != false,
).lu().copy(bienvenuePubliee = bienvenuePubliee == true, arriveeAncienne = arriveeAncienne == true)

/** Ce que `BailOut` et `BailArrivantOut` disent pareil : un seul branchement vers `Bail`. */
private class BailServi(
    val id: Int,
    val lotId: Int,
    val statut: String,
    val locataireId: Int?,
    val locatairePrenom: String?,
    val locataireNom: String?,
    val locataireEmail: String?,
    val locataireTelephone: String?,
    val dateEntree: LocalDate,
    val dateSortiePrevue: LocalDate?,
    val dateSortieReelle: LocalDate?,
    val notes: String?,
    val objets: List<ObjetOut>,
    val locataireNomAffiche: String,
    val sansBailleur: Boolean,
    val personne: String?,
    val accesParLeConseil: Boolean,
    val entreeConnue: Boolean,
) {
    fun lu() = Bail(
        id = id, lotId = lotId, statut = statut, locataireId = locataireId, locatairePrenom = locatairePrenom,
        locataireNom = locataireNom, locataireEmail = locataireEmail, locataireTelephone = locataireTelephone,
        dateEntree = dateEntree.toString(), dateSortiePrevue = dateSortiePrevue?.toString(),
        dateSortieReelle = dateSortieReelle?.toString(), notes = notes, objets = objets.map { it.lu() },
        locataireNomServi = locataireNomAffiche, sansBailleur = sansBailleur,
        personne = personne, accesParLeConseil = accesParLeConseil, entreeConnue = entreeConnue,
    )
}

fun ObjetOut.lu() = ObjetRemis(
    id, type.value, libelle, quantite, reference, statut.value, remisLe?.toString(), renduLe?.toString(),
)

/** Le même objet, lu par son locataire : sans les notes du bailleur. */
fun ObjetRecuOut.lu() = ObjetRemis(
    id, type.value, libelle, quantite, reference, statut.value, remisLe?.toString(), renduLe?.toString(),
)

/** Le lot que son locataire lit dans le bail : il se lit comme un lot du compte. */
private fun lotLoue(
    id: Int, numero: String?, type: String?, typeAppartement: String?, etage: Int?, superficie: Number?,
    batiment: String?, typeComplet: String?, nom: String?, etageLibelle: String?,
) = LotDuCompte(
    id = id, numero = numero ?: FormatsDuSite.TIRET, type = type, typeAppartement = typeAppartement, etage = etage,
    superficie = superficie?.toDouble(), batimentNom = batiment, libelleTypeComplet = typeComplet, nom = nom?.nulSiVide(), etageLibelle = etageLibelle,
)

fun LocationOut.lu() = Location(
    bail = Bail(
        id = id, lotId = lotId, statut = statut.value, dateEntree = dateEntree.toString(), dateSortiePrevue = dateSortiePrevue?.toString(),
        dateSortieReelle = dateSortieReelle?.toString(), objets = objets.orEmpty().map { it.lu() }, entreeConnue = dateEntreeConnue != false,
    ),
    lot = lotLoue(lotId, lotNumero, lotType, lotTypeAppartement, lotEtage, lotSuperficie, lotBatimentNom, lotLibelleTypeComplet, lotNom, lotEtageLibelle),
    bailleurCle = bailleurCle.orEmpty(),
    nomBailleur = bailleurNomAffiche.nulSiVide(),
    bailleurEmail = bailleurEmail,
    bailleurTelephone = bailleurTelephone,
    badges = acces.orEmpty().map { it.duBail(repriseSansBail = true) },
)

/** Le bail servi : son lot se lit comme un lot du compte (l'étage en clair compris). */
fun BailLocataireOut.lu() = BailDuLocataire(
    id = id,
    statut = statut.value,
    lot = lotLoue(lotId, lotNumero, lotType, lotTypeAppartement, lotEtage, lotSuperficie, lotBatimentNom, lotLibelleTypeComplet, lotNom, lotEtageLibelle),
    dateEntree = dateEntree.toString(),
    dateSortiePrevue = dateSortiePrevue?.toString(),
    bailleurEmail = bailleurEmail,
    bailleurTelephone = bailleurTelephone,
    nomBailleur = FormatsDuSite.nomServi(bailleurNomAffiche),
    entreeConnue = dateEntreeConnue != false,
)
