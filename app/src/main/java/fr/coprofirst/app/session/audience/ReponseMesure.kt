// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session.audience

import fr.coprofirst.api.modeles.UserRead

/**
 * Ce que le compte a répondu à la question de la mesure d'audience (coprofirst#4226, #757) : la seule lecture de
 * `opt_out_telemetrie`, de `telemetrie_a_demander` et de `telemetrie_muette`, pour l'envoi, le Profil, la fenêtre d'ouverture et la montre.
 */
enum class ReponseMesure {
    OUI,

    /** « Non, anonyme » (#769) : les pages partent, et le serveur les compte par jour, sans le compte. */
    ANONYME,

    /** Un « Non » d'avant ce texte, qui promettait que plus rien n'est mesuré : rien ne part, et le choix se redemande. */
    MUETTE,

    /** Pas encore répondu : les pages partent, et le serveur les compte sans le compte. */
    AUCUNE,
    ;

    /** Seul un « Non » qui promettait de ne plus rien mesurer coupe l'envoi. */
    val refusee: Boolean get() = this == MUETTE

    /** La réponse à cocher : « Oui » vrai, « Non » faux ; `null`, aucune des deux. */
    val accepte: Boolean?
        get() = when (this) {
            OUI -> true
            ANONYME -> false
            MUETTE, AUCUNE -> null
        }

    companion object {
        fun de(accepte: Boolean): ReponseMesure = if (accepte) OUI else ANONYME

        /**
         * D'après GET /auth/me ; `null` : le compte ne le dit pas. Sans réponse, le serveur sert aussi « refus » — pour les
         * apps d'avant la question : `telemetrie_a_demander` se lit donc en premier.
         */
        fun lue(moi: UserRead): ReponseMesure? = when {
            moi.telemetrieADemander == true -> AUCUNE
            moi.telemetrieMuette == true -> MUETTE
            else -> moi.optOutTelemetrie?.let { refus -> de(accepte = !refus) }
        }
    }
}
