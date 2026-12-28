// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session.audience

import fr.coprofirst.api.modeles.UserRead

/**
 * Ce que le compte a répondu à la question de la mesure d'audience (coprofirst#4226, #757) : la seule lecture de
 * `opt_out_telemetrie` et de `telemetrie_a_demander`, pour l'envoi, le Profil, la fenêtre d'ouverture et la montre.
 */
enum class ReponseMesure {
    OUI,
    NON,

    /** Pas encore répondu : les pages partent, et le serveur les compte sans le compte. */
    AUCUNE,
    ;

    /** Seul un « Non » coupe l'envoi. */
    val refusee: Boolean get() = this == NON

    companion object {
        fun de(accepte: Boolean): ReponseMesure = if (accepte) OUI else NON

        /**
         * D'après GET /auth/me ; `null` : le compte ne le dit pas. Sans réponse, le serveur sert aussi « refus » — pour les
         * apps d'avant la question : `telemetrie_a_demander` se lit donc en premier. Absent d'une installation plus
         * ancienne (contrat < 4.32.0), il laisse le refus du Profil seul.
         */
        fun lue(moi: UserRead): ReponseMesure? =
            if (moi.telemetrieADemander == true) AUCUNE else moi.optOutTelemetrie?.let { refus -> de(accepte = !refus) }
    }
}
