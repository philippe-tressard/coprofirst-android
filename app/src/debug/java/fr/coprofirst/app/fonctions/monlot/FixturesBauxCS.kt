// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

/**
 * Les baux du conseil (coprofirst#3934, coprofirst#3936, coprofirst#3935, coprofirst#3956, #664, #670, #667), en JSON comme
 * `FixturesMonLot` : la personne de chaque bail (`locataire_cle`) le droit du conseil sur ses badges,
 * si sa personne a déjà son message de bienvenue, et une entrée que personne ne connaît (8). Leur bailleur (coprofirst#4364) : deux
 * pour Camille, personne ne connaît celui de Sacha. Tout est inventé.
 */
object FixturesBauxCS {
    /** Les mêmes baux, le 6 quitté d'avance (coprofirst#4132, #734) : il court encore, sa sortie enregistrée au 31/03/2099. */
    val AVEC_UNE_SORTIE: String get() = BAUX.replaceFirst(""""date_sortie_reelle": null, "statut": "actif"""", """"date_sortie_reelle": "2099-03-31", "statut": "en_cours_sortie"""")

    /**
     * GET /bailleur/baux-du-conseil → `[BailArrivantOut]` : une personne sur deux lots (6 et 7, saisie identique), son
     * homonyme (8 : même nom, un autre courriel), et un locataire inscrit chez un bailleur (9), dont le conseil lit les badges.
     */
    const val BAUX = """
        [
          {"id": 6, "lot_id": 15, "bailleur_id": null, "locataire_id": null, "locataire_nom": "Exemple",
           "locataire_prenom": "Camille", "locataire_email": "arrivant@exemple.test", "locataire_telephone": null,
           "locataire_nom_affiche": "Camille EXEMPLE", "bailleur_nom_affiche": "Dominique FICTIF", "locataire_cle": "nom:camille exemple", "acces_par_le_conseil": true,
           "bienvenue_publiee": false, "date_entree": "2026-12-01", "date_sortie_prevue": null, "date_sortie_reelle": null, "statut": "actif",
           "notes": null, "cree_le": "2026-12-01T10:00:00Z", "mis_a_jour_le": "2026-12-01T10:00:00Z", "objets": []},
          {"id": 7, "lot_id": 450, "bailleur_id": null, "locataire_id": null, "locataire_nom": "Exemple",
           "locataire_prenom": "Camille", "locataire_email": "arrivant@exemple.test", "locataire_telephone": null,
           "locataire_nom_affiche": "Camille EXEMPLE", "bailleur_nom_affiche": "Dominique FICTIF", "locataire_cle": "nom:camille exemple", "acces_par_le_conseil": true,
           "bienvenue_publiee": false, "date_entree": "2026-12-01", "date_sortie_prevue": null, "date_sortie_reelle": null, "statut": "actif",
           "notes": null, "cree_le": "2026-12-01T10:00:00Z", "mis_a_jour_le": "2026-12-01T10:00:00Z", "objets": []},
          {"id": 8, "lot_id": 417, "bailleur_id": null, "locataire_id": null, "locataire_nom": "Exemple",
           "locataire_prenom": "Camille", "locataire_email": "homonyme@exemple.test", "locataire_telephone": null,
           "locataire_nom_affiche": "Camille EXEMPLE", "bailleur_nom_affiche": "Marc FICTIF", "locataire_cle": "nom:camille exemple", "acces_par_le_conseil": true,
           "bienvenue_publiee": false, "date_entree": "2026-12-03", "date_entree_connue": false, "date_sortie_prevue": null, "date_sortie_reelle": null, "statut": "actif",
           "notes": null, "cree_le": "2026-12-01T10:00:00Z", "mis_a_jour_le": "2026-12-01T10:00:00Z", "objets": []},
          {"id": 9, "lot_id": 32, "bailleur_id": 70, "locataire_id": 81, "locataire_nom": null,
           "locataire_prenom": null, "locataire_email": null, "locataire_telephone": null,
           "locataire_nom_affiche": "Sacha MODÈLE", "bailleur_nom_affiche": "", "locataire_cle": "compte:81", "acces_par_le_conseil": false,
           "bienvenue_publiee": true, "date_entree": "2026-12-01", "date_sortie_prevue": null, "date_sortie_reelle": null, "statut": "actif",
           "notes": null, "cree_le": "2026-12-01T10:00:00Z", "mis_a_jour_le": "2026-12-01T10:00:00Z", "objets": []}
        ]
    """

    /**
     * GET /bailleur/arrivants/{id}/acces → `[AccesOut]` : un Vigik recommandé, une télécommande déjà remise au bail 6 — du
     * même numéro que le Vigik, la famille seule les distingue —, un Vigik perdu, que le serveur refuse. Puis deux lots
     * voisins (#667) : au 417, un Vigik chez le locataire qu'aucun bail n'a remis ; au 32, celui d'un copropriétaire inscrit.
     */
    const val BADGES = """
        [
          {"id": 5, "code": "A4F21C15", "type": "vigik", "lot_id": 15, "lot_type": "appartement", "lot_libelle_type": "Appartement",
           "lot_label": "Logement 21 (lot 15)", "statut": "actif", "chez_locataire": false, "bail_id": null, "eligible_transfert": true,
           "recommande": true, "motif_non_eligible": null, "cree_le": "2025-01-10T09:00:00Z"},
          {"id": 5, "code": "TC-0015", "type": "telecommande", "lot_id": 15, "lot_type": "appartement", "lot_libelle_type": "Appartement",
           "lot_label": "Logement 21 (lot 15)", "statut": "actif", "chez_locataire": true, "bail_id": 6, "eligible_transfert": true,
           "recommande": false, "motif_non_eligible": null, "cree_le": "2025-01-10T09:00:00Z"},
          {"id": 8, "code": "A4F21C16", "type": "vigik", "lot_id": 15, "lot_type": "appartement", "lot_libelle_type": "Appartement",
           "lot_label": "Logement 21 (lot 15)", "statut": "perdu", "chez_locataire": false, "bail_id": null, "eligible_transfert": false,
           "recommande": false, "motif_non_eligible": "Accès inactif", "cree_le": "2025-01-10T09:00:00Z"},
          {"id": 12, "code": "A4F21C20", "type": "vigik", "lot_id": 417, "lot_type": "appartement", "lot_libelle_type": "Appartement",
           "lot_label": "Local à vélos (lot 417)", "statut": "actif", "chez_locataire": true, "bail_id": null, "eligible_transfert": true,
           "recommande": false, "motif_non_eligible": null, "cree_le": "2025-01-10T09:00:00Z"},
          {"id": 14, "code": "A4F21C32", "type": "vigik", "lot_id": 32, "lot_type": "appartement", "lot_libelle_type": "Appartement",
           "lot_label": "Logement 32 (lot 32)", "statut": "actif", "chez_locataire": false, "bail_id": null, "eligible_transfert": true,
           "recommande": false, "motif_non_eligible": null, "cree_le": "2025-01-10T09:00:00Z"}
        ]
    """

    /** GET /bailleur/arrivants/{id}/acces/historique → `[RemiseAccesOut]`, le plus récent d'abord. */
    const val HISTORIQUE = """
        [
          {"type": "telecommande", "code": "TC-0015", "geste": "remis", "auteur": "Dominique FICTIF", "le": "2026-12-02T09:30:00Z"},
          {"type": "vigik", "code": "A4F21C15", "geste": "rendu", "auteur": "Dominique FICTIF", "le": "2026-11-30T18:00:00Z"},
          {"type": "vigik", "code": "A4F21C15", "geste": "rendu", "auteur": null, "le": "2026-10-31T18:00:00Z"}
        ]
    """
}
