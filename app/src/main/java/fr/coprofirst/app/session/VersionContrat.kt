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
         * d'un dossier (3.17.0) au plan des lots (4.12.0) et à « Ma fiche » (4.14.0), depuis v4.38.0 (#639).
         * Une nouveauté que le contrat ne date pas
         * (un fichier du site) a sa porte LOGICIELLE (`Installation.sertLeLogiciel`, #485), qui se lit
         * comme celles-ci : trois nombres ; elle ne meurt PAS quand `PLANCHER` l'atteint (il se mesure sur le
         * contrat, et peut dépasser le logiciel d'une installation, #631) mais quand le logiciel servi le plus
         * ancien l'atteint : `concordance.py --plancher` le mesure. Le manuel anglais (3.147.0) est au plancher v3.149.3 (#471) :
         * aucune porte logicielle ne reste.
         */
        val PLANCHER: VersionContrat = requireNotNull(lire(VERSION_CONTRAT_PLANCHER))

        /**
         * La dernière alerte ⚡ lue par le téléphone, app fermée, avec un jeton à lui
         * (`POST /appareils/{abonnement}/jeton-lecture`, `GET /appareils/avertissement`), et les
         * pastilles de la cloche (coprofirst#4053, #701) : v4.42.0, le premier publié qui les sert.
         */
        val ALERTE_DETAILLEE = VersionContrat(4, 17, 0)

        /** Rendre un lot, retirer un locataire sans bail, commenter un bail (coprofirst#4055, #716) : servis depuis v4.43.0. */
        val LOTS_RENDUS = VersionContrat(4, 18, 0)

        /** La session ouverte par le navigateur, contre le code qu'il rapporte (coprofirst#3905, #698) : servie depuis v4.45.0. */
        val CONNEXION_APP = VersionContrat(4, 20, 0)

        /** Le compte où la case e-mail « Des autres bâtiments » a un effet, dit par le serveur (coprofirst#4133, #733) : depuis v4.46.2. */
        val COURRIEL_AUTRES_BATIMENTS = VersionContrat(4, 21, 0)

        /** Un départ enregistré d'avance garde les accès jusqu'au jour dit, et s'annule (coprofirst#4132, #734) : depuis v4.47.0. */
        val SORTIE_ANNULABLE = VersionContrat(4, 23, 0)

        /** L'arrivée ou l'achat déclaré par une personne, lu et complété par le conseil (coprofirst#4130, #737) : depuis v4.52.0. */
        val ARRIVEE_DECLAREE = VersionContrat(4, 28, 0)
    }
}
