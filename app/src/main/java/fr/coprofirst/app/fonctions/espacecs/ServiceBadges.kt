// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.AccesAdminOut
import fr.coprofirst.api.routes.AccesApi
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Ce que l'onglet « Badges & télécommandes » demande à la résidence, comme l'iOS
 * (`ServiceBadgesCS`) : le parc de la copropriété, badges Vigik et télécommandes confondus —
 * un RÉFÉRENTIEL qu'on consulte. Le serveur refuse ces routes à qui n'est pas du conseil.
 */
interface ServiceBadges {
    /** GET /acces/admin/vigiks et /acces/admin/telecommandes. */
    suspend fun parc(): List<AccesDuParc>
}

class ServiceBadgesApi(private val session: SessionOuverte) : ServiceBadges {
    override suspend fun parc(): List<AccesDuParc> = coroutineScope {
        val ditSansCompte = session.installation.sert(VersionContrat.SANS_COMPTE)
        val vigiks = async { session.appeler { b, c -> AccesApi(b, c).getAccesAdminVigiks() } }
        val telecommandes = async { session.appeler { b, c -> AccesApi(b, c).getAccesAdminTelecommandes() } }
        vigiks.await().map { it.lu(TypeAcces.Vigik, ditSansCompte) } + telecommandes.await().map { it.lu(TypeAcces.Telecommande, ditSansCompte) }
    }
}

/** Un badge ou une télécommande de la copropriété (`AccesAdminOut`). */
data class AccesDuParc(
    val type: TypeAcces,
    val numero: Int,
    val code: String,
    val porteurNom: String,
    /**
     * Le rang du porteur affiché, nom PUIS prénom, comparable entre Vigik et télécommandes : le
     * tri « par porteur » le lit seul, jamais `porteurNom` (qui commence par le prénom). Toute ligne
     * sans compte suit les comptes dès le plancher ; au contrat 3.10.0, il se lit parmi toutes les
     * personnes connues, et seul le stock reste en fin (coprofirst#3607, #593).
     */
    val porteurRang: Int,
    val lotLibelle: String? = null,
    val statut: String,
    val chezLocataire: Boolean = false,
    /** Ce qu'il ouvre, nommé par le serveur (`perimetre_libelle`) ; `""` : rien à dire. */
    val perimetreLibelle: String = "",
    /** Le porteur nommé n'a pas de compte (`porteur_sans_compte`, contrat 3.10.0) : la pastille « Sans compte ». */
    val porteurSansCompte: Boolean = false,
) {
    /** L'identifiant d'une ligne, et son repère : `vigik-1`, `telecommande-3`. */
    val id: String get() = "${type.code}-$numero"

    /** Ce que l'accès ouvre, à montrer : le lieu servi, `null` s'il est vide. */
    val lieu: String? get() = perimetreLibelle.takeIf { it.isNotBlank() }
}

/**
 * La liste montrée : le type retenu (`null` : tous), la recherche sur ce que la ligne
 * affiche (code, porteur, lot), puis l'ordre « par porteur » du site — le rang servi, seul.
 */
fun List<AccesDuParc>.filtrer(type: TypeAcces?, recherche: String): List<AccesDuParc> =
    filter { (type == null || it.type == type) && Recherche.contientTousLesMots(listOf(it.code, it.porteurNom, it.lotLibelle), recherche) }
        .sortedBy { it.porteurRang }

/** `ditSansCompte` : l'installation sert `porteur_sans_compte` (`VersionContrat.SANS_COMPTE`) ; sinon, il s'ignore. */
internal fun AccesAdminOut.lu(type: TypeAcces, ditSansCompte: Boolean) = AccesDuParc(
    type, id, code, porteurNom, porteurRang, lotLibelle = lotLibelle, statut = statut.value, chezLocataire = chezLocataire,
    perimetreLibelle = perimetreLibelle, porteurSansCompte = ditSansCompte && porteurSansCompte == true,
)
