// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.AccesAdminOut
import fr.coprofirst.api.modeles.AccesFiche
import fr.coprofirst.api.modeles.StatutAcces
import fr.coprofirst.api.routes.AccesApi
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.acces.lue
import fr.coprofirst.app.commun.constats.ConstatServi
import fr.coprofirst.app.commun.constats.lu
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Ce que l'onglet « Badges & télécommandes » demande à la résidence, comme l'iOS
 * (`ServiceBadgesCS`) : le parc de la copropriété, badges Vigik et télécommandes confondus —
 * un RÉFÉRENTIEL qu'on consulte —, et ses écarts aux règles de la copropriété (`ConstatsBadges.svelte`).
 * Le serveur refuse ces routes à qui n'est pas du conseil.
 */
interface ServiceBadges {
    /** GET /acces/admin/vigiks et /acces/admin/telecommandes. */
    suspend fun parc(): List<AccesDuParc>

    /** GET /acces/admin/constats-badges : les badges dont l'accès diffère de ce que leurs lots justifient. */
    suspend fun constatsBadges(): List<ConstatServi>

    /**
     * GET /acces/admin/constats-telecommandes : les télécommandes qui s'écartent de leurs accès fixes
     * (contrat 3.14.0, au plancher depuis v3.158.1 : sans porte).
     */
    suspend fun constatsTelecommandes(): List<ConstatServi>
}

class ServiceBadgesApi(private val session: SessionOuverte) : ServiceBadges {
    override suspend fun parc(): List<AccesDuParc> = coroutineScope {
        val vigiks = async { session.appeler { b, c -> AccesApi(b, c).getAccesAdminVigiks() } }
        val telecommandes = async { session.appeler { b, c -> AccesApi(b, c).getAccesAdminTelecommandes() } }
        vigiks.await().map { it.lu(TypeAcces.Vigik) } + telecommandes.await().map { it.lu(TypeAcces.Telecommande) }
    }

    override suspend fun constatsBadges(): List<ConstatServi> =
        session.appeler { b, c -> AccesApi(b, c).getAccesAdminConstatsBadges() }.map { it.lu() }

    override suspend fun constatsTelecommandes(): List<ConstatServi> =
        session.appeler { b, c -> AccesApi(b, c).getAccesAdminConstatsTelecommandes() }.map { it.lu() }
}

/** Un badge ou une télécommande de la copropriété (`AccesAdminOut`). */
data class AccesDuParc(
    val type: TypeAcces,
    val numero: Int,
    val code: String,
    val porteurNom: String,
    /**
     * Le rang du porteur affiché, nom PUIS prénom, comparable entre Vigik et télécommandes : le
     * tri « par porteur » le lit seul, jamais `porteurNom` (qui commence par le prénom). Il se lit
     * parmi toutes les personnes connues, et seul le stock reste en fin (coprofirst#3607, #593).
     */
    val porteurRang: Int,
    /** À qui est la ligne (`porteur_cle`, contrat 4.55.0) : opaque, elle ne sert qu'à grouper ; `null` : l'installation ne la sert pas. */
    val porteurCle: String? = null,
    val lotLibelle: String? = null,
    val statut: String,
    val chezLocataire: Boolean = false,
    /** Le locataire du bail qui l'a en main, inscrit ou non (`locataire_nom`, coprofirst#3958, #668) ; `null` : pas nommé. */
    val locataireNom: String? = null,
    /** Ce qu'il ouvre, nommé par le serveur (`perimetre_libelle`) ; `""` : rien à dire. */
    val perimetreLibelle: String = "",
    /** Le porteur nommé n'a pas de compte (`porteur_sans_compte`) : la pastille « Sans compte ». */
    val porteurSansCompte: Boolean = false,
    /**
     * Le porteur est un prestataire du carnet d'entretien (`prestataire_id`, #607) :
     * `porteurNom` est son nom, et la pastille « Prestataire » le dit.
     */
    val prestataire: Boolean = false,
    /**
     * Une exception décidée par le conseil (`exception_cs`) : ce que l'accès ouvre
     * s'écarte exprès de la règle de la copropriété — la pastille « Exception CS ».
     */
    val exceptionCs: Boolean = false,
    /**
     * Le commentaire du conseil (`commentaire`), lu par lui seul : la vue du porteur
     * ne le sert pas. Vide ou blanc : `null`.
     */
    val commentaire: String? = null,
    /**
     * La personne extérieure à qui le lot l'a confié (`personne_exterieure`,
     * coprofirst#3777) : ni compte ni fiche du carnet.
     */
    val personneExterieure: PersonneExterieure? = null,
    /** La dernière modification (`modifie_le`), et qui l'a faite (`modifie_par_nom`), au conseil seul ; `null` : le serveur ne le sait pas. */
    val modifieLe: String? = null,
    val modifiePar: String? = null,
    /** Le type nommé par le serveur (`type_libelle` d'une fiche) ; `null` : celui de la table générée. */
    val libelleType: String? = null,
    /** La note que le conseil adresse à l'occupant (`note_occupant`), dite dans SA fiche (#696) ; la fiche du conseil n'en dit rien. */
    val noteOccupant: String? = null,
    /** Libre, au conseil (`lot_id`, `porteur_id` et `prestataire_id` vides, en service) : il compte dans le stock (`BadgesCopropriete.svelte`, #812). */
    val enStock: Boolean = false,
    /** L'accès tel que le serveur le sert : sa correction en part (#821). `null` : lu d'une fiche, il se corrige dans le parc. */
    val servi: AccesAdminOut? = null,
) {
    /** Le type à montrer. */
    val typeLu: String get() = libelleType?.takeIf { it.isNotBlank() } ?: type.libelle

    /** L'identifiant d'une ligne, et son repère : `vigik-1`, `telecommande-3`. */
    val id: String get() = "${type.code}-$numero"

    /** Ce que l'accès ouvre, à montrer : le lieu servi, `null` s'il est vide. */
    val lieu: String? get() = perimetreLibelle.takeIf { it.isNotBlank() }
}

/**
 * La liste montrée : le type retenu (`null` : tous), le stock seul si on l'a demandé, la recherche sur ce que la ligne
 * affiche (code, porteur, lot), puis l'ordre « par porteur » du site — le rang servi, seul.
 */
fun List<AccesDuParc>.filtrer(type: TypeAcces?, recherche: String, enStock: Boolean = false): List<AccesDuParc> =
    filter { (!enStock || it.enStock) && (type == null || it.type == type) && Recherche.contientTousLesMots(listOf(it.code, it.porteurNom, it.lotLibelle), recherche) }
        .sortedBy { it.porteurRang }

internal fun AccesAdminOut.lu(type: TypeAcces) = AccesDuParc(
    type, id, code, porteurNom, porteurRang, porteurCle?.nulSiVide(), lotLibelle = lotLibelle, statut = statut.value, chezLocataire = chezLocataire,
    perimetreLibelle = perimetreLibelle, porteurSansCompte = porteurSansCompte == true,
    prestataire = prestataireId != null, exceptionCs = exceptionCs == true, commentaire = commentaire?.nulSiVide(),
    personneExterieure = personneExterieure?.lue(), locataireNom = locataireNom,
    modifieLe = modifieLe?.toString(), modifiePar = modifieParNom?.nulSiVide(),
    enStock = lotId == null && porteurId == null && prestataireId == null && statut == StatutAcces.ACTIF, servi = this,
)

/**
 * Le badge d'une fiche du conseil (`AccesFiche`, #661) : la vue du parc. Une famille que l'app ne connaît pas garde
 * le libellé que le serveur sert (`libelleType`) ; son `type` ne sert alors qu'au repère de la carte.
 */
internal fun AccesFiche.lu() = AccesDuParc(
    TypeAcces.entries.firstOrNull { it.code == typeAcces } ?: TypeAcces.Vigik, id, code, porteurNom, porteurRang,
    lotLibelle = lotLibelle, statut = statut.value, chezLocataire = chezLocataire, perimetreLibelle = perimetreLibelle,
    porteurSansCompte = porteurSansCompte == true, prestataire = prestataireId != null, exceptionCs = exceptionCs == true,
    commentaire = commentaire?.nulSiVide(), personneExterieure = personneExterieure?.lue(),
    libelleType = typeLibelle, locataireNom = locataireNom,
    modifieLe = modifieLe?.toString(), modifiePar = modifieParNom?.nulSiVide(),
)
