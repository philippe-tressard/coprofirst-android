// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session.audience

import fr.coprofirst.api.modeles.EvenementAudience
import fr.coprofirst.api.modeles.LotAudience

/**
 * LE lot de pages vues que l'app Android poste à `POST /telemetry/collect` (#29, coprofirst#2726),
 * écrit une fois pour le téléphone (`ServiceAudienceApi`, par sa session) et la montre
 * (`VuesDeLaMontre`, par son jeton, #434) : des pages, l'action d'une page vue, le canal
 * `android` et la CLASSE de l'appareil (#77) — ni identifiant, ni modèle, ni détail.
 *
 * Le canal ne s'écrit pas : il se choisit dans l'énumération générée ; la classe, dans
 * `AppareilAudience`, générée depuis la liste du serveur (`appareilsParCanal`).
 */
object LotDeVues {
    /** L'action d'une page vue — celle du site (`trackPageView`). */
    const val ACTION = "view"

    /**
     * La page peut-elle entrer dans un lot ? Vide ou plus longue que la borne du contrat
     * (`LimitesAudience.PAGE`), elle ferait refuser le lot ENTIER (422) : elle n'y entre pas.
     */
    fun admise(page: String?): Boolean =
        !page.isNullOrEmpty() && page.codePointCount(0, page.length) <= LimitesAudience.PAGE

    /** Le lot de `pages` — au plus `LimitesAudience.EVENEMENTS_PAR_LOT`, toutes admises. */
    fun de(pages: List<String>, appareil: AppareilAudience): LotAudience = LotAudience(
        events = pages.map { EvenementAudience(page = it, action = ACTION) },
        canal = LotAudience.Canal.ANDROID,
        appareil = appareil.code,
    )
}
