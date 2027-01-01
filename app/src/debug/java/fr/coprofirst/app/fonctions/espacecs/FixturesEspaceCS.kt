// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

/**
 * Les réponses du serveur pour l'Espace CS, en JSON, telles que les routes les renvoient —
 * servies par un serveur local aux tests JVM et d'interface, lues par le client GÉNÉRÉ puis
 * par le MÊME branchement que l'app (`lu()`), comme l'iOS (`FixturesComptesCS`,
 * `FixturesBadgesCS`). Un champ requis qui manque fait échouer le décodeur généré.
 *
 * Tout est inventé : aucun nom de personne réelle, des adresses `exemple.test`. Dans le
 * build de débogage seulement.
 */
object FixturesEspaceCS {
    private fun compte(id: Int, prenom: String, nom: String, statut: String, role: String, cree: String, extra: String = "", aide: String = "") = """
        {"id": $id, "prenom": "$prenom", "nom": "$nom", "email": "${prenom.lowercase()}@exemple.test", "actif": false,
         "nom_affiche": "$prenom ${nom.uppercase()}", "nom_aide_affiche": "$aide", "est_moderateur": false,
         "role": "$role", "statut": "$statut", "cree_le": "$cree", "onboarding_complete": false,
         "onboarding_etape": 1, "preferences_notifications": "{}"$extra}
    """.trimIndent()

    /** GET /admin/comptes-en-attente → `[UserRead]`. Le 503 est un aidant, avec son aidé. */
    val COMPTES = "[" + listOf(
        compte(501, "Camille", "Exemple", "copropriétaire_résident", "propriétaire", "2026-11-06T08:00:00Z", """, "batiment_nom": "Bâtiment A""""),
        compte(502, "Dominique", "Fictif", "locataire", "résident", "2026-11-07T08:00:00Z", """, "batiment_nom": "Bâtiment B""""),
        compte(503, "Alix", "Modèle", "aidant", "externe", "2026-11-08T07:00:00Z", """, "prenom_aide": "Claude", "nom_aide": "Fictif"""", aide = "Claude FICTIF"),
    ).joinToString(",") + "]"

    /** GET /admin/commandes-acces → `[CommandeAccesEnAttente]`. */
    const val COMMANDES = """
        [
          {"id": 71, "user_id": 31, "lot_id": 12, "type": "vigik", "quantite": 2, "statut": "en_attente",
           "demandeur_nom": "Sacha Exemple", "lot": "Lot 12 — appartement", "batiment": "Bâtiment A",
           "cree_le": "2026-11-03T10:00:00Z"},
          {"id": 72, "user_id": 32, "lot_id": 104, "type": "telecommande", "quantite": 1, "statut": "en_attente",
           "demandeur_nom": "Morgan Fictif", "lot": "Lot 104 — parking", "batiment": null,
           "cree_le": "2026-11-07T15:00:00Z"}
        ]
    """

    /**
     * POST /admin/comptes/{id}/traiter → `CompteTraiteResult`. Le 502 n'est pas dans
     * l'import : l'avertissement du serveur, que l'app montre tel quel.
     */
    fun traite(id: Int, valider: Boolean): String {
        val annonce = when {
            !valider -> "null"
            id == 502 -> """{"ton": "warning", "texte": "Compte activé. ⚠️ Aucun lot trouvé dans l'import."}"""
            else -> """{"ton": "success", "texte": "Compte activé — 1 lot rattaché."}"""
        }
        return """{"user": ${compte(id, "Compte", "Traite", "copropriétaire_résident", "propriétaire", "2026-11-06T08:00:00Z")}, "annonce": $annonce}"""
    }

    /** POST /admin/utilisateurs/{id}/accueil-arrivant → `AccueilArrivantResultat`. `groupe` : `null`, une installation plus ancienne. */
    fun accueil(groupe: String?) = """{"ok": true, "notifications_envoyees": 2, "email_syndic": true, "ticket_suivi": null,
        "annonce_publiee": true, "consignes_transmises": true${groupe?.let { ""","groupe": "$it"""" }.orEmpty()}}"""

    /** POST /admin/commandes-acces/{id}/traiter → `CommandeTraitee`. */
    fun commandeTraitee(accepter: Boolean) = """{"statut": "${if (accepter) "acceptee" else "refusee"}"}"""

    /**
     * GET /acces/admin/vigiks → `[AccesAdminOut]`. Les rangs suivent le NOM : « Basile
     * Fictif » (rang 1) passe avant « Alix Exemple » (rang 2) bien que son prénom vienne après.
     * Le rang se lit parmi toutes les personnes connues (coprofirst#3607, #593) : « Désiré Modèle », nommé par le fichier des lots, n'a pas de compte
     * (`porteur_sans_compte`) et se range par son nom ; le stock prend le rang qui suit le dernier.
     * Au contrat 3.14.0 (coprofirst#3702, #607) : le 4521 est une exception du conseil, commentée ; le
     * 7731 est détenu par un prestataire, sans lot ni compte. Au 3.40.0 (coprofirst#3958, #668), le 417D5927 nomme son locataire.
     */
    const val VIGIKS = """
        [
          {"id": 1, "code": "4521", "porteur_id": 21, "porteur_nom": "Alix Exemple", "porteur_rang": 2,
           "lot_id": 12, "lot_libelle": "Logement 12", "perimetre_cible": ["copropriete", "bat_a"],
           "perimetre_libelle": "Bât. A", "statut": "actif", "chez_locataire": false,
           "cree_le": "2026-02-10T09:00:00Z", "exception_cs": true,
           "modifie_le": "2026-12-18T10:30:00Z", "modifie_par_nom": "Céleste Inventé",
           "commentaire": "Ouvre aussi le bât. B : décision du conseil du 12 mars."},
          {"id": 2, "code": "417D5927", "porteur_id": 22, "porteur_nom": "Basile Fictif", "porteur_rang": 1,
           "lot_id": 21, "lot_libelle": "Logement 21", "perimetre_cible": ["copropriete", "bat_b"],
           "perimetre_libelle": "Bât. B", "statut": "perdu", "chez_locataire": true, "locataire_nom": "Camille EXEMPLE",
           "cree_le": "2026-03-02T09:00:00Z"},
          {"id": 6, "code": "5806", "porteur_id": null, "porteur_nom": "Désiré Modèle", "porteur_rang": 3,
           "porteur_sans_compte": true, "lot_id": 31, "lot_libelle": "Logement 31",
           "perimetre_cible": ["copropriete", "bat_a"], "perimetre_libelle": "Bât. A", "statut": "actif",
           "chez_locataire": false, "cree_le": "2026-06-11T09:00:00Z"},
          {"id": 4, "code": "7731", "porteur_id": null, "porteur_nom": "Céleste Inventé", "porteur_rang": 4,
           "prestataire_id": 7, "lot_id": null, "lot_libelle": null, "perimetre_cible": [], "perimetre_libelle": "", "statut": "suspendu",
           "chez_locataire": false, "cree_le": "2025-12-01T09:00:00Z", "modifie_le": "2026-11-05T08:00:00Z", "modifie_par_nom": "  "}
        ]
    """

    /** GET /acces/admin/vigiks → `[AccesAdminOut]` : le badge d'une seconde « Alix Exemple », au même rang (coprofirst#4424, #841). */
    const val HOMONYME = """
        [{"id": 9, "code": "9009", "porteur_id": 29, "porteur_nom": "Alix Exemple", "porteur_rang": 2,
          "lot_id": 41, "lot_libelle": "Logement 41", "perimetre_cible": [], "perimetre_libelle": "", "statut": "actif",
          "chez_locataire": false, "cree_le": "2026-07-01T09:00:00Z"}]
    """

    /**
     * GET /acces/admin/telecommandes → `[AccesAdminOut]` ; la 5 n'a pas de porteur nommé (le serveur sert un tiret) : son lot l'a
     * confiée à une personne extérieure (contrat 3.18.0, coprofirst#3777), ni compte ni fiche du carnet.
     */
    const val TELECOMMANDES = """
        [
          {"id": 3, "code": "TC-0042", "porteur_id": 21, "porteur_nom": "Alix Exemple", "porteur_rang": 2,
           "lot_id": 104, "lot_libelle": "Place 104", "perimetre_cible": ["parking"],
           "perimetre_libelle": "Parking", "statut": "actif", "chez_locataire": false,
           "cree_le": "2026-04-18T09:00:00Z", "exception_cs": false, "commentaire": "   "},
          {"id": 5, "code": "TC-0007", "porteur_id": null, "porteur_nom": "—", "porteur_rang": 5,
           "lot_id": 105, "lot_libelle": "Place 105", "perimetre_cible": ["parking"],
           "perimetre_libelle": "Parking", "statut": "actif", "chez_locataire": false,
           "cree_le": "2026-05-09T09:00:00Z", "personne_exterieure": {"id": 2, "fonction": "Aide à domicile",
           "nom": "Firmin FICTIF", "telephone": null, "courriel": "firmin@exemple.test"}, "peut_confier": true}
        ]
    """

    /**
     * GET /acces/admin/constats-badges → `[Constat]`, l'information avant l'avertissement : l'écran
     * range ce qui bloque d'abord. Quatorze lots cités : tous se montrent, comme l'iOS.
     */
    const val CONSTATS_BADGES = """
        [
          {"code": "badge_exception", "gravite": "information",
           "message": "Badge en exception décidée par le conseil syndical : ce qu'il ouvre n'est pas jugé.", "lots": ["12"]},
          {"code": "badge_exces", "gravite": "avertissement",
           "message": "Badge qui ouvre un bâtiment qu'aucun de ses lots ne justifie.",
           "lots": ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "13", "14", "15"]}
        ]
    """

    /**
     * GET /acces/admin/constats-telecommandes → `[Constat]` (contrat 3.14.0) : un lot et une
     * télécommande de prestataire sans lot, citée parmi les `objets` (contrat 3.15.0, #609) ; puis
     * un constat qui ne cite qu'une télécommande sans lot.
     */
    const val CONSTATS_TELECOMMANDES = """
        [
          {"code": "tc_sans_acces_fixe", "gravite": "avertissement",
           "message": "Télécommande active qui n'ouvre pas tous les accès fixes des télécommandes.",
           "lots": ["105"], "objets": ["télécommande TC-0003"]},
          {"code": "tc_prestataire_archive", "gravite": "avertissement",
           "message": "Télécommande active d'un prestataire archivé au carnet d'entretien : télécommande à reprendre ?",
           "lots": [], "objets": ["télécommande TC-0011"]}
        ]
    """

    /** Le premier identifiant des badges d'un grand parc (#539) : `vigik-1000` et suivants. */
    const val PREMIER_DU_GRAND_PARC = 1000

    /**
     * GET /acces/admin/vigiks d'un grand parc (#539) : `n` badges actifs sous un même nom, au rang de leur ordre, puis [SUIVANTS]
     * porteurs d'un badge chacun — de quoi remplir l'écran sous celui qui suit le premier.
     */
    fun grandParc(n: Int): String = (0 until n + SUIVANTS).joinToString(",", "[", "]") { i ->
        val id = PREMIER_DU_GRAND_PARC + i
        val nom = if (i < n) "Alix Exemple" else "Basile Fictif ${i - n + 1}"
        """{"id": $id, "code": "G$id", "porteur_id": $id, "porteur_nom": "$nom", "porteur_rang": $i,
           "lot_id": null, "lot_libelle": null, "perimetre_cible": [], "perimetre_libelle": "", "statut": "actif",
           "chez_locataire": false, "cree_le": "2026-02-10T09:00:00Z"}"""
    }

    private const val SUIVANTS = 20
}
