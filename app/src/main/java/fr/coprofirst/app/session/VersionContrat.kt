// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER

/**
 * La version du contrat d'API servie par une installation (`version_contrat` de
 * GET /config), lue par ses trois nombres. Illisible ou absente : `null` — l'app ne
 * devine pas une version.
 */
data class VersionContrat(val majeure: Int, val mineure: Int, val correctif: Int) : Comparable<VersionContrat> {
    override fun compareTo(other: VersionContrat): Int =
        compareValuesBy(this, other, { it.majeure }, { it.mineure }, { it.correctif })

    override fun toString(): String = "$majeure.$mineure.$correctif"

    companion object {
        private val FORME = Regex("""(\d+)\.(\d+)\.(\d+)""")

        fun lire(texte: String?): VersionContrat? {
            val trouve = texte?.trim()?.let { FORME.matchEntire(it) } ?: return null
            val (a, b, c) = trouve.destructured
            return runCatching { VersionContrat(a.toInt(), b.toInt(), c.toInt()) }.getOrNull()
        }

        /**
         * Le contrat sur lequel le client est généré : le plancher (client-api). Une PORTE de
         * version (une constante ici, lue par `Installation.sert`) ne vit qu'au-dessus de lui :
         * le plancher qui l'atteint la rend morte, on la retire. La modération (2.9.0) et le
         * relais des push (2.10.0) y sont depuis v3.121.2 (#311) : `Installation.sertLePlancher` ;
         * l'agenda d'une affaire (2.15.0) et le registre du Fil (2.17.0), depuis v3.130.1 (#409).
         */
        val PLANCHER: VersionContrat = requireNotNull(lire(VERSION_CONTRAT_PLANCHER))

        /** La TV du compte, appairée depuis le profil (coprofirst#3182, v3.131.0) : `/televisions` (#431). */
        val TELEVISIONS = VersionContrat(2, 18, 0)

        /**
         * La mesure par jeton d'appareil (coprofirst#3195, #434) : `POST /telemetry/collect`
         * rattache le lot de la montre à son compte et y applique le refus du profil. En dessous,
         * le serveur ignore le jeton et compterait la montre en ANONYME, refus compris : la montre
         * n'envoie rien (`MessageLiaison.Liaison.mesure`). Le contrat 2.19.0 inventorie
         * l'admission de `JetonAppareil` sur la collecte (coprofirst#3196), comme la porte de
         * l'iOS ; tant qu'aucune installation ne le sert, la porte reste FERMÉE.
         */
        val MESURE_PAR_JETON = VersionContrat(2, 19, 0)
    }
}
