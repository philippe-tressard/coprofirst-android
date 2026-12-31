// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import fr.coprofirst.app.session.audience.CheminDuSite

/**
 * Le chemin d'un lien du site → l'écran qu'il vise dans la résidence (#147), comme
 * `LienUniversel` de l'iOS. L'hôte, la résidence et sa connexion sont l'affaire de l'entrée
 * (#7, `ParcoursEntree.suivreLien`) ; ici, seulement le chemin :
 *
 * | Chemin | Destination |
 * |---|---|
 * | `/` | le fil |
 * | `/tickets/<id>` (`#msg-N` ignoré) | la fiche de l'affaire |
 * | `/actualites[/…]` | la page des affaires (« les actualités sont des affaires », coprofirst) |
 * | `/auth/connexion` | `null` : la connexion, que l'entrée montre |
 * | la route d'une page du menu | cette page (table GÉNÉRÉE `PagesParDefaut`, jamais une liste écrite ici) |
 * | la route d'un onglet (`/espace-cs/materiel#objet-12`, le QR code d'une étiquette, #816) | cet onglet, et ce que nomme l'ancre |
 * | tout autre chemin | le fil |
 *
 * ⚠️ Divergence déclarée : l'iOS ouvre un chemin inconnu dans le navigateur (`.navigateur`) ;
 * l'Android revient au fil, comme le demande #147. L'ancre d'un message (`#msg-N`) n'est pas
 * suivie, comme l'iOS, qui la lit sans faire défiler la fiche jusqu'à lui.
 */
object LienDuSite {
    /** Le fil : là où revient un lien qui ne vise rien que l'app porte. */
    val FIL = Destination.Page(LibellesBarre.ID_FIL)

    private const val NATURE_AFFAIRE = "affaire"
    private const val NATURE_SONDAGE = "sondage"

    /** Où se lisent les documents de la résidence : la page et l'onglet de `pages.ts`. */
    private const val PAGE_RESIDENCE = "residence"
    private const val ONGLET_FICHE = "fiche"

    fun destination(chemin: String): Destination? {
        val segments = segments(chemin)
        // La route des affaires (`/tickets`, celle d'une affaire `/tickets/<id>`) : la table générée.
        val affaires = CheminDuSite.affaires
        return when {
            segments.isEmpty() -> FIL
            affaires != null && segments.size == 2 && "/" + segments.first() == affaires ->
                segments[1].toIntOrNull()?.let { Destination.Element(NATURE_AFFAIRE, it.toString()) } ?: FIL
            segments.first() == "actualites" -> affaires?.let(::page) ?: FIL
            segments == listOf("auth", "connexion") -> null
            else -> pageOuOnglet(segments, chemin) ?: FIL
        }
    }

    /**
     * Ce qu'ouvre une alerte de la cloche (#701) : son `lien` servi, un chemin du site (`/tickets/34`,
     * `/annonces#annonce-12`, `/espace-cs/reporting`…), comme `Destination.deLAlerte` de l'iOS. `null` : sans
     * lien, ou l'app n'en a pas l'écran — la carte déplie alors son texte, sans revenir au fil. Un lien servi
     * ne sort jamais de la résidence : une adresse entière ou un `//hôte` n'ouvre rien.
     *
     * ⚠️ Divergence déclarée : un sondage ouvre sa fiche, les idées, les petites annonces et les avis leur
     * onglet, le compte son Profil ; l'iOS ouvre la Communauté ou déplie le texte. Ici, la porte connaît les
     * fiches par leur nature (#85) et chaque onglet par son adresse sur le site (`OngletsDuSite.routes`).
     */
    fun deLAlerte(lien: String?): Destination? {
        if (lien == null || !lien.startsWith("/") || lien.startsWith("//")) return null
        val segments = segments(lien)
        val premiere = "/" + (segments.firstOrNull() ?: return null)
        val id = segments.getOrNull(1)?.toIntOrNull()?.takeIf { segments.size == 2 }
        return when {
            id != null && CheminDuSite.affaire(id) == "$premiere/$id" -> Destination.Element(NATURE_AFFAIRE, id.toString())
            id != null && CheminDuSite.sondage(id) == "$premiere/$id" -> Destination.Element(NATURE_SONDAGE, id.toString())
            premiere == CheminDuSite.PROFIL -> Destination.Page(PagesDePlus.profil.id)
            else -> pageOuOnglet(segments, lien) ?: page(premiere)
        }
    }

    /** La page du menu à cette adresse, sinon l'onglet qui la porte, et ce que `lien` y nomme. */
    private fun pageOuOnglet(segments: List<String>, lien: String): Destination.Page? =
        ("/" + segments.joinToString("/")).let { page(it)?.surUnDocument(lien) ?: onglet(it)?.sur(lien) }

    /** `/residence#doc-12`, `#diag-3` (#840) : la Fiche reçoit ce que l'ancre nomme, et ouvre la rubrique qui le porte. */
    private fun Destination.Page.surUnDocument(lien: String): Destination.Page =
        lien.substringAfter('#', "").takeIf { id == PAGE_RESIDENCE && (documentVise(it) ?: rapportVise(it)) != null }?.let { copy(onglet = ONGLET_FICHE, sous = it) } ?: this

    /**
     * Ce que nomme l'ancre (`#objet-12`, #814 ; `#demande-acces-7`, #812) : l'onglet le reçoit à la place d'un sous-onglet, et le
     * retrouve par `objetVise` ou `demandeVisee`.
     */
    private fun Destination.Page.sur(lien: String): Destination.Page =
        lien.substringAfter('#', "").takeIf { sous == null && (objetVise(it) ?: demandeVisee(it)) != null }?.let { copy(sous = it) } ?: this

    /** L'identifiant de l'objet visé dans son onglet ; `null` : `sous` nomme autre chose, ou rien. */
    fun objetVise(sous: String?): Int? = numero(sous, "objet-")

    /** Le document, ou le rapport de diagnostic, visé dans la Fiche de la résidence (#840). */
    fun documentVise(sous: String?): Int? = numero(sous, "doc-")

    fun rapportVise(sous: String?): Int? = numero(sous, "diag-")

    /** Celui de la demande de badge visée (#812). */
    fun demandeVisee(sous: String?): Int? = numero(sous, ANCRE_D_UNE_DEMANDE)

    /** L'ancre d'une demande de badge, celle du site. */
    fun ancreDeDemande(demande: Int): String = ANCRE_D_UNE_DEMANDE + demande

    private const val ANCRE_D_UNE_DEMANDE = "demande-acces-"

    private fun numero(sous: String?, prefixe: String): Int? =
        sous?.takeIf { it.startsWith(prefixe) }?.removePrefix(prefixe)?.takeIf { n -> n.all { it in '0'..'9' } }?.toIntOrNull()

    private fun segments(chemin: String): List<String> =
        chemin.substringBefore('#').substringBefore('?').split('/').filter { it.isNotEmpty() }

    /** L'onglet qui porte cette adresse : `/annonces` est un onglet de la Communauté, `/mon-lot/location/archives` un sous-onglet (#770). */
    private fun onglet(route: String): Destination.Page? = OngletsDuSite.routes.firstNotNullOfOrNull { (page, routes) ->
        routes.entries.firstOrNull { it.value == route }?.let { Destination.Page(page, it.key) }
    } ?: OngletsDuSite.sousOnglets[route]

    private fun page(route: String): Destination.Page? =
        PagesParDefaut.toutes.firstOrNull { it.route == route }?.let { Destination.Page(it.id) }
}
