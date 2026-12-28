// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session.audience

import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat

/** Cette installation compte-t-elle sans le nom qui répond « Non » (coprofirst#4287, #769) ? Le texte de la question en dépend, et ce qui part avec la réponse. */
val Installation.mesureAnonyme: Boolean get() = sert(VersionContrat.MESURE_ANONYME)

/**
 * Ce que le compte a répondu à la question de la mesure d'audience (coprofirst#4226, #757) : la seule lecture de
 * `opt_out_telemetrie`, de `telemetrie_a_demander` et de `telemetrie_muette`, pour l'envoi, le Profil, la fenêtre d'ouverture et la montre.
 */
enum class ReponseMesure {
    OUI,

    /** « Non » sur une installation qui n'enregistre alors plus rien. */
    NON,

    /** « Non, anonyme » (#769) : les pages partent, et le serveur les compte par jour, sans le compte. */
    ANONYME,

    /** Un « Non » d'avant ce texte, qui promettait que plus rien n'est mesuré : rien ne part, et le choix se redemande. */
    MUETTE,

    /** Pas encore répondu : les pages partent, et le serveur les compte sans le compte. */
    AUCUNE,
    ;

    /** Seul un « Non » qui promettait de ne plus rien mesurer coupe l'envoi. */
    val refusee: Boolean get() = this == NON || this == MUETTE

    /** La réponse à cocher : « Oui » vrai, « Non » faux ; `null`, aucune des deux. */
    val accepte: Boolean?
        get() = when (this) {
            OUI -> true
            NON, ANONYME -> false
            MUETTE, AUCUNE -> null
        }

    companion object {
        /** `anonyme` : la réponse est donnée au texte qui annonce le comptage sans le nom. */
        fun de(accepte: Boolean, anonyme: Boolean): ReponseMesure = when {
            accepte -> OUI
            anonyme -> ANONYME
            else -> NON
        }

        /**
         * D'après GET /auth/me ; `null` : le compte ne le dit pas. Sans réponse, le serveur sert aussi « refus » — pour les
         * apps d'avant la question : `telemetrie_a_demander` se lit donc en premier. Une installation plus
         * ancienne ne sert pas `telemetrie_muette`, et absent il se lit faux : c'est `installation` qui dit ce que vaut son « Non ».
         */
        fun lue(moi: UserRead, installation: Installation): ReponseMesure? = when {
            moi.telemetrieADemander == true -> AUCUNE
            moi.telemetrieMuette == true -> MUETTE
            else -> moi.optOutTelemetrie?.let { refus -> de(accepte = !refus, installation.mesureAnonyme) }
        }
    }
}
