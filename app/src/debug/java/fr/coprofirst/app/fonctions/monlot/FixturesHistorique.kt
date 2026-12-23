// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

/** L'historique d'un bail et les baux du locataire (contrat 4.5.0, coprofirst#3974, #676). */
object FixturesHistorique {
    /** GET …/{id}/historique → `[GesteBailOut]`, le plus récent d'abord ; un retour à la fin du bail n'a pas d'auteur. */
    const val GESTES = """
        [
          {"texte": "Vigik A4F21C15 rendu à la fin du bail", "precisions": [], "auteur": null, "le": "2026-12-02T09:30:00Z"},
          {"texte": "Bail modifié", "precisions": ["Sortie prévue : 30/11/2026 → 31/12/2026"], "auteur": "Dominique FICTIF",
           "le": "2026-11-30T18:00:00Z"}
        ]
    """

    /** GET …-supprimes, …-supprimees → `[BailSupprimeOut]`. */
    const val SUPPRIMES = """
        [
          {"bail_id": 9, "lot_nom": "Place 50 (lot 490)", "supprime_le": "2026-10-04T08:00:00Z",
           "historique": [{"texte": "Bail supprimé", "precisions": [], "auteur": "Dominique FICTIF", "le": "2026-10-04T08:00:00Z"}]}
        ]
    """

    /**
     * GET /bailleur/mes-locations → `[LocationOut]` : deux lots d'un même propriétaire, un troisième dont le propriétaire n'a
     * pas de compte (clé vide), et un bail terminé.
     */
    const val LOCATIONS = """
        [
          {"id": 3, "lot_id": 15, "lot_numero": "15", "lot_nom": "Logement 21 (lot 15)", "lot_type": "appartement", "lot_type_appartement": "T3",
           "lot_libelle_type_complet": "Appartement – T3", "lot_etage": 2, "lot_etage_libelle": "2ème", "lot_superficie": 64.5,
           "lot_batiment_nom": "Bât. A", "bailleur_cle": "u70", "bailleur_nom": "", "bailleur_prenom": "", "bailleur_nom_affiche": "Sacha EXEMPLE",
           "bailleur_email": "bailleur@exemple.test", "bailleur_telephone": null, "date_entree": "2025-09-01", "date_sortie_prevue": null,
           "date_sortie_reelle": null, "statut": "actif", "acces": [
             {"id": 13, "code": "9B0E33D1", "type": "vigik", "lot_id": 15, "statut": "actif", "chez_locataire": true, "bail_id": 3,
              "cree_le": "2025-01-10T09:00:00Z"}], "objets": [
             {"id": 1, "bail_id": 3, "type": "cle", "libelle": "Clé de la porte palière", "quantite": 2, "reference": null,
              "statut": "en_possession", "remis_le": "2025-09-01", "rendu_le": null, "cree_le": "2025-09-01T10:00:00Z"}]},
          {"id": 5, "lot_id": 450, "lot_numero": "450", "lot_nom": "Place 5 & 6 (lot 450)", "lot_type": "appartement", "lot_type_appartement": "T3",
           "lot_libelle_type_complet": "Appartement – T3", "lot_etage": 2, "lot_etage_libelle": "2ème", "lot_superficie": 64.5,
           "lot_batiment_nom": "Bât. A", "bailleur_cle": "u70", "bailleur_nom": "", "bailleur_prenom": "", "bailleur_nom_affiche": "Sacha EXEMPLE",
           "bailleur_email": "bailleur@exemple.test", "bailleur_telephone": null, "date_entree": "2025-09-01", "date_sortie_prevue": null,
           "date_sortie_reelle": null, "statut": "actif", "acces": [], "objets": []},
          {"id": 6, "lot_id": 417, "lot_numero": "417", "lot_nom": "Local à vélos (lot 417)", "lot_type": "appartement", "lot_type_appartement": "T3",
           "lot_libelle_type_complet": "Appartement – T3", "lot_etage": 2, "lot_etage_libelle": "2ème", "lot_superficie": 64.5,
           "lot_batiment_nom": "Bât. A", "bailleur_cle": "", "bailleur_nom": "", "bailleur_prenom": "", "bailleur_nom_affiche": "",
           "bailleur_email": null, "bailleur_telephone": null, "date_entree": "2025-09-01", "date_sortie_prevue": null,
           "date_sortie_reelle": null, "statut": "actif", "acces": [], "objets": []},
          {"id": 2, "lot_id": 15, "lot_numero": "15", "lot_nom": "Logement 21 (lot 15)", "lot_type": "appartement", "lot_type_appartement": "T3",
           "lot_libelle_type_complet": "Appartement – T3", "lot_etage": 2, "lot_etage_libelle": "2ème", "lot_superficie": 64.5,
           "lot_batiment_nom": "Bât. A", "bailleur_cle": "u70", "bailleur_nom": "", "bailleur_prenom": "", "bailleur_nom_affiche": "Sacha EXEMPLE",
           "bailleur_email": "bailleur@exemple.test", "bailleur_telephone": null, "date_entree": "2025-09-01", "date_sortie_prevue": null,
           "date_sortie_reelle": "2025-07-02", "statut": "termine", "acces": [], "objets": []}
        ]
    """
}
