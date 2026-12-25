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
         * télécommandes (3.14.0, coprofirst#3702), depuis v3.158.1 (#603).
         * Une nouveauté que le contrat ne date pas
         * (un fichier du site) a sa porte LOGICIELLE (`Installation.sertLeLogiciel`, #485), qui se lit
         * comme celles-ci : trois nombres ; elle ne meurt PAS quand `PLANCHER` l'atteint (il se mesure sur le
         * contrat, et peut dépasser le logiciel d'une installation, #631) mais quand le logiciel servi le plus
         * ancien l'atteint : `concordance.py --plancher` le mesure. Le manuel anglais (3.147.0) est au plancher v3.149.3 (#471) :
         * aucune porte logicielle ne reste.
         */
        val PLANCHER: VersionContrat = requireNotNull(lire(VERSION_CONTRAT_PLANCHER))

        /**
         * La proposition de reclassement d'un dossier Bug et sa décision (`GET` et `POST
         * /tickets/{id}/reclassement`, coprofirst#3733, v4.6.0, contrat 3.17.0 — le premier publié
         * qui les sert) : greffées au-dessus du plancher, mortes quand `PLANCHER` l'atteint.
         */
        val RECLASSEMENT = VersionContrat(3, 17, 0)

        /**
         * Un badge du lot confié à une personne extérieure (`PUT` et `DELETE
         * /acces/{type_cle}/{objet_id}/personne-exterieure`, `personne_exterieure` et `peut_confier`
         * d'`AccesPorteur`, coprofirst#3777, contrat 3.18.0) : greffés au-dessus du plancher, morts
         * quand `PLANCHER` l'atteint. Une installation plus ancienne ne sert ni la personne ni le
         * geste : rien ne s'affiche, rien ne s'offre.
         */
        val PERSONNE_EXTERIEURE = VersionContrat(3, 18, 0)

        /**
         * Le conseil enregistre le locataire qui emménage (3.19.0, v4.9.0, coprofirst#3778, #636) :
         * `/bailleur/baux-du-conseil`, qui sert aussi les baux SANS bailleur, et `/bailleur/arrivants*`.
         */
        val ARRIVANTS = VersionContrat(3, 19, 0)

        /**
         * Se connecter avec une passkey (`POST /auth/passkeys/connexion/defi` et `…/connexion`,
         * coprofirst#3775, v4.10.0, contrat 3.20.0 — le premier publié qui les sert, #638).
         */
        val PASSKEYS = VersionContrat(3, 20, 0)

        /**
         * Les fiches du conseil (`GET /admin/fiches/recherche`, `…/personnes/{id}`, `…/lots/{id}`, coprofirst#3780,
         * #661) : v4.25.0, contrat 3.36.0, le premier publié qui sert `occupants`. Les fiches existent depuis v4.11.0,
         * avec le seul `occupant`, dont le retrait est annoncé : lues là, elles tairaient qui occupe un lot.
         */
        val FICHES = VersionContrat(3, 36, 0)

        /**
         * Les badges du lot d'un bail, que le conseil remet ou reprend, et leur historique
         * (`/bailleur/arrivants/{id}/acces`, `…/remettre-acces`, `…/rendre-acces`, `…/acces/historique`, coprofirst#3934,
         * #664) : v4.25.0, contrat 3.36.0, le premier publié qui les sert. Le bailleur aussi (#681) : ses routes sont plus
         * anciennes, mais l'historique de ses badges (`/bailleur/baux/{id}/acces/historique`) est né là.
         */
        val BADGES_DU_BAIL = VersionContrat(3, 36, 0)

        /**
         * Le message de bienvenue que le conseil publie pour un locataire (`/bailleur/arrivants/{id}/bienvenue`,
         * coprofirst#3935, #670) : né au contrat 3.37.0, que la v4.27.0 publie en 3.38.0, le premier qui le sert.
         */
        val BIENVENUE = VersionContrat(3, 38, 0)

        /**
         * Les badges sous chaque bail, lus en une fois (`/bailleur/acces-des-baux`, `/bailleur/acces-des-baux-du-conseil`,
         * coprofirst#3955), et la date d'entrée facultative, qui se complète à la correction (coprofirst#3956, #667) :
         * nés au contrat 3.39.0, que la v4.28.0 publie en 3.41.0. Avant lui, le serveur exige la date à la création, l'ignore à la correction, et refuse de
         * reprendre un badge « chez le locataire » qu'aucun bail n'a remis.
         */
        val BADGES_SOUS_BAIL = VersionContrat(3, 39, 0)

        /**
         * Un lot nommé par sa porte ou sa place, puis son numéro : « Place 50 (lot 490) » (coprofirst#3975, contrat 4.4.0,
         * #675). `nom_du_lot` est servi depuis toujours, mais disait avant « Place 490 », le numéro de l'acte, que personne ne
         * lit au sol : c'est la version qui dit lequel des deux on lit, le champ ne le dit pas.
         */
        val NOM_DU_LOT = VersionContrat(4, 4, 0)

        /**
         * L'historique d'un bail, lu par le bailleur, le conseil et le locataire (`…/{id}/historique`, `…-supprimes…`), et tous les
         * baux du locataire (`/bailleur/mes-locations`) : coprofirst#3974, contrat 4.5.0, #676. Avant lui, le locataire ne lit que
         * son bail en cours (`/bailleur/mon-bail`).
         */
        val HISTORIQUE_DU_BAIL = VersionContrat(4, 5, 0)

        /**
         * « Ma fiche », la fiche de chacun lue par lui-même, et son PDF (`GET /ma-fiche`, `/ma-fiche/pdf`, coprofirst#4026,
         * #696) : v4.38.0, contrat 4.14.0, le premier publié qui les sert.
         */
        val MA_FICHE = VersionContrat(4, 14, 0)

        /**
         * Le plan des lots en lecture (`/plan`, `/plan/niveaux*`, `/plan/mes-niveaux`, `/lots/schema-coupe`, coprofirst#3931,
         * #660) : v4.37.0, contrat 4.12.0. Les routes sont plus anciennes (4.6.0), mais sans `partagee` le dessin donnait une
         * cave de plusieurs lots pour l'emplacement d'un seul ; de 4.12.0 à 4.14.0, seules les photos de la coupe s'ajoutent.
         */
        val PLAN_DES_LOTS = VersionContrat(4, 12, 0)
    }
}
