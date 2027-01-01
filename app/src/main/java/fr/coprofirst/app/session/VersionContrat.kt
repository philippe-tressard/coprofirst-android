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
         * les départs (4.30.0) et l'accord à la mesure d'audience (4.32.0), depuis v4.60.1 (#747) ;
         * des lots du nom (4.33.0) au stand-by d'un dossier (4.40.0) et à « À confirmer » (4.41.0), depuis v4.69.3 (#782).
         * Une nouveauté que le contrat ne date pas
         * (un fichier du site) a sa porte LOGICIELLE (`Installation.sertLeLogiciel`, #485), qui se lit
         * comme celles-ci : trois nombres ; elle ne meurt PAS quand `PLANCHER` l'atteint (il se mesure sur le
         * contrat, et peut dépasser le logiciel d'une installation, #631) mais quand le logiciel servi le plus
         * ancien l'atteint : `concordance.py --plancher` le mesure. Le manuel anglais (3.147.0) est au plancher v3.149.3 (#471) :
         * aucune porte logicielle ne reste.
         */
        val PLANCHER: VersionContrat = requireNotNull(lire(VERSION_CONTRAT_PLANCHER))

        /** Deux locataires sur un même lot et les locataires successifs, lus par le conseil (coprofirst#4323, #788). */
        val LOCATAIRES_DU_LOT = VersionContrat(4, 42, 0)

        /** Le message de bienvenue d'un compte au groupe, coché d'avance pour le conseil (coprofirst#4342, #795). */
        val BIENVENUE_AU_GROUPE = VersionContrat(4, 43, 0)

        /** Retirer sa photo de profil : DELETE /uploads/avatar (coprofirst#4351, #798). */
        val RETRAIT_DE_PHOTO = VersionContrat(4, 45, 0)

        /** Les clés et le matériel de la copropriété, tenus par le conseil (coprofirst#4362, #814). */
        val MATERIEL_ET_CLES = VersionContrat(4, 47, 0)

        /**
         * Une fiche de l'annuaire du conseil reliée à l'inscrit de ce prénom ET de ce nom (coprofirst#4368, #811). Servi depuis la v4.80.0
         * sans que le contrat change de numéro ; la v4.79.0 déclare le même (4.47.0) et relie par le nom seul : la porte attend le suivant.
         */
        val INSCRIT_PAR_PRENOM = VersionContrat(4, 48, 0)

        /** Les demandes de badge pas à pas, le stock et leurs réglages (coprofirst#4370). */
        val DEMANDES_DE_BADGE = VersionContrat(4, 48, 0)

        /** « Délier » une fiche de l'annuaire tient à l'enregistrement, et la fiche nomme l'inscrit lié (coprofirst#4386, #825). */
        val LIEN_RETIRE = VersionContrat(4, 51, 0)

        /** Le stock d'un consommable, parmi les clés et le matériel (coprofirst#4415, #831). */
        val CONSOMMABLES = VersionContrat(4, 54, 0)

        /** La recherche et le filtre des Courriels dossiers, sur les 90 jours conservés (coprofirst#4428, #833). */
        val RECHERCHE_DES_COURRIELS = VersionContrat(4, 55, 0)

        /** Le périmètre où se range une clé, un matériel ou un consommable (coprofirst#4435, #838). */
        val PERIMETRE_DU_RANGEMENT = VersionContrat(4, 56, 0)
    }
}
