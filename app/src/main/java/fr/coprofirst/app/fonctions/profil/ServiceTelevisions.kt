// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import fr.coprofirst.api.modeles.TelevisionDemandee
import fr.coprofirst.api.modeles.TelevisionLue
import fr.coprofirst.api.routes.TelevisionsApi
import fr.coprofirst.app.fonctions.espacecs.CodeCourt
import fr.coprofirst.app.session.SessionOuverte
import java.time.Instant

/**
 * Profil › Mes TV (#431, serveur coprofirst#3182, contrat 2.18.0), comme l'iOS
 * (`ServiceTelevisions`, coprofirst-ios#443) : les TV du compte connecté, quel que soit son
 * profil — confirmer le code qu'affiche la TV, voir ses TV, les retirer. Lui seul les voit ;
 * le conseil ne les voit pas.
 *
 * Au-dessus du plancher : ces routes, greffées au client (`GREFFES` de contrat/plancher.env),
 * ne s'appellent que derrière `Installation.sert(VersionContrat.TELEVISIONS)`.
 *
 * 🔴 Se déconnecter du téléphone NE RETIRE PAS la TV (décision du 29/11/2026) : aucune de ces
 * routes n'est appelée par la sortie — l'inverse de la montre (`LiaisonsMontre`).
 */
interface ServiceTelevisions {
    /** GET /televisions : les TV du compte, la plus récente d'abord (le serveur trie). */
    suspend fun televisions(): List<TelevisionDuCompte>

    /** POST /televisions : le code affiché par la TV et son nom. Rend le nom qu'elle portera ; un code inconnu rend la phrase du serveur. */
    suspend fun appairer(saisie: SaisieTelevision): String

    /** DELETE /televisions/{id} : son jeton cesse aussitôt de servir. */
    suspend fun retirer(id: Int)
}

class ServiceTelevisionsApi(private val session: SessionOuverte) : ServiceTelevisions {
    override suspend fun televisions() = session.appeler { b, c -> TelevisionsApi(b, c).getTelevisions().map(TelevisionDuCompte::depuis) }

    override suspend fun appairer(saisie: SaisieTelevision) = session.appeler { b, c ->
        TelevisionsApi(b, c).postTelevisions(TelevisionDemandee(codeCourt = saisie.lettres, nom = saisie.nomSaisi)).nom
    }

    override suspend fun retirer(id: Int) {
        session.appeler { b, c -> TelevisionsApi(b, c).deleteTelevisionsTelevisionId(id) }
    }
}

/** Une TV du compte (`TelevisionLue`) — jamais son jeton. */
data class TelevisionDuCompte(
    val id: Int,
    val nom: String,
    val creeLe: Instant,
    /** La dernière lecture — `null` tant qu'elle n'a rien lu. */
    val vuLe: Instant?,
    /** Sans lecture d'ici là, elle se retire seule (échéance glissante, 30 jours). */
    val expireLe: Instant,
) {
    companion object {
        fun depuis(t: TelevisionLue) = TelevisionDuCompte(t.id, t.nom, t.creeLe.toInstant(), t.vuLe?.toInstant(), t.expireLe.toInstant())
    }
}

/** La saisie de « Appairer une TV » (`MesTelevisions.svelte`) : le code et le nom. */
data class SaisieTelevision(
    /** Le code tel que la TV l'affiche (`BCDF-GHJK`) : tiret, espaces et casse libres. */
    val code: String = "",
    val nom: String = "",
) {
    val lettres: String get() = CodeCourt.lettres(code)

    val nomSaisi: String get() = nom.trim()

    /** La règle `complet` du site : huit lettres et un nom. */
    val complete: Boolean get() = lettres.length == CodeCourt.LONGUEUR && nomSaisi.isNotEmpty()

    companion object {
        /** La plus longue saisie d'un nom que le serveur accepte (`TelevisionDemandee.nom`, `maxLength`). */
        const val NOM_MAX = 80
    }
}
