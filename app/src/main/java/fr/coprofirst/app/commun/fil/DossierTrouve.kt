// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.fil

import androidx.annotation.StringRes
import fr.coprofirst.api.modeles.CorrespondanceAffaire
import fr.coprofirst.api.routes.TicketsApi
import fr.coprofirst.app.R
import fr.coprofirst.app.session.SessionOuverte
import java.time.Instant

/**
 * Un dossier que la recherche du serveur a trouvé (`CorrespondanceAffaire`) : où, et le passage — celui du site
 * (`ExtraitRecherche.svelte`). `ou` : `null` pour un endroit né après cette version, le passage se lit quand même.
 */
data class DossierTrouve(
    val id: Int,
    val ou: Endroit?,
    val passage: List<Morceau> = emptyList(),
    val date: Instant? = null,
    val auteur: String? = null,
) {
    /** Un bout du passage, en TEXTE ; `cherche` : l'un des mots cherchés. */
    data class Morceau(val texte: String, val cherche: Boolean)

    /** Où le mot se lit. `source` : ce qui DATE le passage — une suite ou un message a un moment et un auteur. */
    enum class Endroit(val code: String, @param:StringRes val phrase: Int, @param:StringRes val source: Int? = null) {
        Numero("numero", R.string.fil_trouve_numero),
        Titre("titre", R.string.fil_trouve_titre),
        Categorie("categorie", R.string.fil_trouve_categorie),
        Lieu("lieu", R.string.fil_trouve_lieu),
        Personne("personne", R.string.fil_trouve_personne),
        Prestataire("prestataire", R.string.fil_trouve_prestataire),
        Equipement("equipement", R.string.fil_trouve_equipement),
        Description("description", R.string.fil_trouve_description),
        Suite("suite", R.string.fil_trouve_suite, R.string.fil_trouve_suite_du),
        Message("message", R.string.fil_trouve_message, R.string.fil_trouve_message_du),
        PieceJointe("piece_jointe", R.string.fil_trouve_piece_jointe),
    }

    companion object {
        fun depuis(servi: CorrespondanceAffaire) = DossierTrouve(
            id = servi.ticketId,
            ou = Endroit.entries.firstOrNull { it.code == servi.ou },
            passage = servi.extrait.orEmpty().map { Morceau(it.texte, it.surligne) },
            date = servi.date?.toInstant(),
            auteur = servi.auteur?.takeIf { it.isNotBlank() },
        )
    }
}

/** GET /tickets/recherche : les dossiers trouvés, dans l'ordre du serveur, chacun une fois (sa première correspondance). */
suspend fun SessionOuverte.dossiersTrouves(terme: String): List<DossierTrouve> =
    appeler { base, client -> TicketsApi(base, client).getTicketsRecherche(terme) }.distinctBy { it.ticketId }.map(DossierTrouve::depuis)
