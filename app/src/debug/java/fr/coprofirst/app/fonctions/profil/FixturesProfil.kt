// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

/**
 * Ce qu'une résidence sert à l'écran Profil, en JSON, à la forme des routes — pour les
 * tests JVM et d'interface (variante de mise au point seulement, jamais livrée). Les dates
 * sont SANS fuseau, comme le serveur les sert (#44). Les
 * conséquences sont celles que la démo sert en v3.126.10 (réécrites par coprofirst#3134),
 * relevées à l'écran le 28/11/2026 (#394), comme l'iOS (coprofirst-ios#407). Identité fictive.
 */
object FixturesProfil {
    /** GET /auth/me → `UserRead`. */
    const val MOI = """{
      "id": 7, "nom": "Exemple", "prenom": "Camille", "email": "camille@exemple.test",
      "statut": "copropriétaire_résident", "role": "conseil_syndical", "roles": ["propriétaire", "conseil_syndical"],
      "acces_menu": ["tous", "resident", "cs", "cs-ou-aidant"],
      "actif": true, "onboarding_complete": true, "onboarding_etape": 0,
      "preferences_notifications": "{\"autres_batiments_mail\": true}", "restreindre_a_mes_batiments": false,
      "cree_le": "2026-03-02T10:00:00Z", "nom_affiche": "Camille EXEMPLE", "nom_aide_affiche": "",
      "telephone": "+33 6 39 98 00 00", "batiment_nom": "Bât. A", "libelle_logement": "Bât. A, T3, 2ème",
      "derniere_connexion": "2026-11-14T18:30:00Z", "opt_out_telemetrie": false, "est_moderateur": true
    }"""

    /** GET /auth/demande-suppression, sans demande en cours → `EtatDemandeSuppression`. */
    const val ETAT_SANS_DEMANDE = """{
      "delai_annonce_jours": 30,
      "consequences": [
        "Votre compte et vos données personnelles sont effacés : profil, liens à vos lots, demandes de badge et de modification, notifications, sessions et appareils, petites annonces, avis, délégations et mandats, baux de vos lots, signalements et masques, historique de navigation.",
        "Les badges d'accès restent attachés à leur lot : seul le lien à votre nom est retiré.",
        "Ce que vous avez écrit ou publié dans la vie collective de la résidence — dossiers et leurs messages, consultations et votes, idées et soutiens, réponses dans les échanges, documents et rapports, règles de la résidence, annonces du hall, questions au règlement, évaluations des prestataires — reste, sans votre nom : il est attribué à « Ancien résident ».",
        "L'effacement est définitif. Vous pouvez retirer votre demande tant que l'administration ne l'a pas traitée.",
        "L'administration de la résidence la traite sous 30 jours au plus."
      ]
    }"""

    /** POST /auth/demande-suppression, la demande ouverte → `DemandeSuppressionRead`. */
    const val DEMANDE = """{"id": 1, "statut": "ouverte", "cree_le": "2026-11-12T09:00:00Z", "traitee_le": null, "delai_annonce_jours": 30}"""

    /** GET /auth/demande-suppression, la demande en cours → `EtatDemandeSuppression`. */
    const val ETAT_AVEC_DEMANDE = """{"delai_annonce_jours": 30, "consequences": [], "demande": $DEMANDE}"""

    /** GET /auth/demande-suppression?effacement_immediat=true, contrat 4.39.0 (#772) → `EtatDemandeSuppression`. */
    const val ETAT_IMMEDIAT = """{
      "delai_annonce_jours": 30,
      "consequences": [
        "La suppression est prise en compte immédiatement, sans retour arrière.",
        "Les badges d'accès restent attachés à leur lot : seul le lien à votre nom est retiré."
      ],
      "raisons": [
        {"code": "vente", "libelle": "Vente"}, {"code": "depart_locataire", "libelle": "Départ du locataire"},
        {"code": "autre", "libelle": "Autre"}
      ]
    }"""

    /** POST /auth/demande-suppression, le compte effacé → `DemandeSuppressionRead`. */
    const val COMPTE_EFFACE =
        """{"id": 1, "statut": "traitee", "cree_le": "2026-12-28T09:00:00Z", "traitee_le": "2026-12-28T09:00:00Z", "compte_efface": true}"""

    /** Le même geste en démonstration, qui garde le compte → `DemandeSuppressionRead`. */
    const val COMPTE_CONSERVE =
        """{"id": 1, "statut": "traitee", "cree_le": "2026-12-28T09:00:00Z", "traitee_le": "2026-12-28T09:00:00Z", "compte_efface": false}"""

    /** Le refus du serveur pour un mot de passe faux (400) → erreur. */
    const val MOT_DE_PASSE_INCORRECT = """{"detail": "Mot de passe incorrect."}"""
}

/**
 * Les publics du menu qu'un compte simulé reçoit (`acces_menu` de GET /auth/me, #333), tels que
 * le serveur les sert (coprofirst v3.124.0, `acces_du_menu`) : une page s'affiche si son public en
 * est. Pour les tests qui posent des droits à la main, compte par compte, comme l'iOS.
 */
object AccesSimules {
    /** Un résident (propriétaire, locataire) : les pages de tous et la Communauté. */
    val RESIDENT = setOf("tous", "resident")

    /** Un membre du conseil syndical : en plus, ses outils et les délégations. */
    val CONSEIL = setOf("tous", "resident", "cs", "cs-ou-aidant")

    /** Un administrateur qui a un lot : en plus des pages d'un résident, Admin. */
    val ADMINISTRATEUR = setOf("tous", "resident", "admin")

    /** Le compte technique (administrateur ou opérateur seul) : Admin seulement. */
    val TECHNIQUE = setOf("admin")

    /** Un proche aidant : les pages de tous et les délégations, sans la Communauté. */
    val AIDANT = setOf("tous", "cs-ou-aidant")
}
