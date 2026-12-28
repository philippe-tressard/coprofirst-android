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
         * l'agenda d'une affaire (2.15.0) et le registre du Fil (2.17.0), depuis v3.130.1 (#409) ;
         * la TV du compte (2.18.0, #431) et la mesure par jeton de la montre (2.19.0, #434), depuis
         * v3.133.14 (#447) ; le nombre de documents d'un contrat (3.9.0, #577), depuis v3.153.2 (#471) ;
         * le porteur d'un badge sans compte (3.10.0, #593), depuis v3.155.0 (#471) ; le constat des
         * télécommandes (3.14.0, coprofirst#3702), depuis v3.158.1 (#603) ; du reclassement
         * d'un dossier (3.17.0) au plan des lots (4.12.0) et à « Ma fiche » (4.14.0), depuis v4.38.0 (#639) ;
         * de l'alerte détaillée (4.17.0) à l'arrivée déclarée (4.28.0), depuis v4.52.1 (#724) ;
         * les départs (4.30.0) et l'accord à la mesure d'audience (4.32.0), depuis v4.60.1 (#747).
         * Une nouveauté que le contrat ne date pas
         * (un fichier du site) a sa porte LOGICIELLE (`Installation.sertLeLogiciel`, #485), qui se lit
         * comme celles-ci : trois nombres ; elle ne meurt PAS quand `PLANCHER` l'atteint (il se mesure sur le
         * contrat, et peut dépasser le logiciel d'une installation, #631) mais quand le logiciel servi le plus
         * ancien l'atteint : `concordance.py --plancher` le mesure. Le manuel anglais (3.147.0) est au plancher v3.149.3 (#471) :
         * aucune porte logicielle ne reste.
         */
        val PLANCHER: VersionContrat = requireNotNull(lire(VERSION_CONTRAT_PLANCHER))

        /**
         * Les lots que le nom d'une personne ne suffit pas à lui attribuer (coprofirst#4231, #771) : servis depuis v4.61.0. Avant,
         * le serveur rattachait seul au nom de famille, et n'a rien à faire confirmer.
         */
        val LOTS_DU_NOM = VersionContrat(4, 33, 0)

        /**
         * Le serveur dit quand poser la question de la mesure d'audience, une seule fois et pas à la première venue, et retient
         * qu'on l'a fermée (coprofirst#4255) : servi depuis v4.63.0. Avant, elle se pose à chaque ouverture tant qu'elle est sans réponse —
         * `telemetrie_question_a_poser` absent se lit faux, et ne le dit pas.
         */
        val QUESTION_MESURE = VersionContrat(4, 37, 0)

        /**
         * « Non » compte sans le nom, la question se repose à qui avait répondu, et « Plus tard » la remet (coprofirst#4287, #769).
         * Avant, un « Non » arrête toute mesure : le texte et la réponse restent ceux d'alors.
         */
        val MESURE_ANONYME = VersionContrat(4, 38, 0)

        /**
         * Le compte s'efface aussitôt, à qui l'annonce (`effacement_immediat`, coprofirst#4291, #772). Avant, la suppression se
         * demande et l'administration la traite : l'écran reste celui d'alors, et rien n'annonce l'effacement au serveur.
         */
        val SUPPRESSION_IMMEDIATE = VersionContrat(4, 39, 0)

        /**
         * Un dossier se met en stand-by depuis une Suite (`stand_by`, coprofirst#4298, #778). Avant, le serveur ignorerait la
         * coche sans le dire : elle ne s'offre pas.
         */
        val STAND_BY = VersionContrat(4, 40, 0)
    }
}
