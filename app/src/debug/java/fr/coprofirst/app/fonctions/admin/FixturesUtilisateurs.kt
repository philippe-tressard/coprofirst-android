// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.admin

/** Des comptes inventés, à la forme des routes : aucun nom réel. */
object FixturesUtilisateurs {
    /** Un compte de GET /admin/utilisateurs → `UtilisateurAdminRead`. */
    const val CAMILLE = """{"id": 11, "prenom": "Camille", "nom": "Exemple", "nom_affiche": "Camille EXEMPLE",
      "nom_aide_affiche": "", "est_moderateur": true, "email": "camille@exemple.test",
      "statut": "copropriétaire_résident", "role": "propriétaire", "roles": ["propriétaire", "conseil_syndical", "admin"],
      "actif": true, "email_verifie": true, "batiment_nom": "Bâtiment A", "has_lots": true, "has_tc": false,
      "has_vigik": true, "has_bail": false, "etiquettes": {"loti": "ok", "tc": "manque", "vigik": "ok", "bail": "sans_objet"},
      "onboarding_complete": true, "onboarding_etape": 4, "preferences_notifications": "{}",
      "communaute_ban_jusqu_au": "2026-12-05T10:00:00Z", "communaute_banni": true,
      "gestes_roles": {"conseil_syndical": "retirer", "admin": null, "operateur": "ajouter"},
      "derniere_connexion": "2026-11-09T18:20:00Z", "cree_le": "2025-03-02T10:00:00Z"}"""

    /** Le compte rendu par un geste de la fiche → `UserRead`. */
    const val USER = """{"id": 11, "prenom": "Camille", "nom": "Exemple", "email": "camille@exemple.test",
      "statut": "copropriétaire_résident", "role": "propriétaire", "actif": true, "onboarding_complete": true,
      "onboarding_etape": 4, "preferences_notifications": "{}", "cree_le": "2025-03-02T10:00:00Z",
      "nom_affiche": "Camille EXEMPLE", "nom_aide_affiche": "", "communaute_banni": true}"""

    /** Un compte qui a changé de nom (`ancien_nom`), et ce que le serveur dit des rôles à donner sous preuve (contrat 4.34.0, #758). */
    val NOM_CHANGE = CAMILLE
        .replaceFirst("{", """{"ancien_nom": "Camille FICTIF", """)
        .replace(""""admin": null, "operateur": "ajouter"}""", """"admin": "ajouter", "operateur": "ajouter", "sous_preuve": ["admin", "operateur"]}""")
}
