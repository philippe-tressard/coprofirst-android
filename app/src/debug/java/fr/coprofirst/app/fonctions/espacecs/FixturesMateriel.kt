// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

/** Des clés et du matériel inventés (#814), à la forme des routes. */
object FixturesMateriel {
    /**
     * GET /materiel → `[ObjetRead]`, les fiches archivées comprises (`MaterielSimule` les sépare) : une clé à sa place (1), trois
     * exemplaires dont un chez une entreprise, en retard (2), une tondeuse en panne (3), une échelle à vérifier (4), une clé archivée (5).
     */
    const val OBJETS = """[
      {"id": 1, "nature": "cle", "repere": "C-04", "libelle": "Toit du bâtiment 2", "rangement": "Boîte à clés, crochet 4",
       "quantite": 1, "perdus": 0, "disponibles": 1, "etat": "disponible", "a_verifier": false, "en_panne": false, "archivee": false,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "Bâtiment 2", "note": "Clé plate", "sorties": []},
      {"id": 2, "nature": "cle", "repere": "C-05", "libelle": "Local technique", "rangement": "Boîte à clés, crochet 5",
       "quantite": 3, "perdus": 0, "disponibles": 2, "etat": "disponible", "a_verifier": false, "en_panne": false, "archivee": false,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "", "sorties": [
         {"id": 51, "genre": "prestataire", "nom": "Ascenseurs du Parc (fictif)", "pris_le": "2026-12-01T09:00:00Z", "moi": false,
          "retour_prevu": "2026-12-10", "en_retard": true, "telephone": "01 99 00 00 01", "saisi_par_nom": "Alix DEMO"}]},
      {"id": 3, "nature": "materiel", "repere": "M-02", "libelle": "Tondeuse", "rangement": "Local vélos",
       "quantite": 1, "perdus": 0, "disponibles": 1, "etat": "en_panne", "a_verifier": false, "en_panne": true, "archivee": false,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "", "sorties": []},
      {"id": 4, "nature": "materiel", "repere": "M-03", "libelle": "Échelle", "rangement": "Local vélos",
       "quantite": 1, "perdus": 0, "disponibles": 1, "etat": "disponible", "a_verifier": true, "en_panne": false, "archivee": false,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "", "sorties": []},
      {"id": 5, "nature": "cle", "repere": "C-01", "libelle": "Ancienne cave", "rangement": "Tiroir du bureau",
       "quantite": 1, "perdus": 0, "disponibles": 1, "etat": "disponible", "a_verifier": false, "en_panne": false, "archivee": true,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "", "sorties": []}
    ]"""

    /** GET /prestataires → `[PrestataireRead]` : le second n'est plus au carnet. */
    const val PRESTATAIRES = """[
      {"id": 21, "nom": "Ascenseurs du Parc (fictif)", "specialite": "ascenseur", "actif": true, "telephones": []},
      {"id": 22, "nom": "Eaux de la Ville (fictif)", "specialite": "eau", "actif": false, "archivee": true, "telephones": []}
    ]"""

    /** Une fiche ou un exemplaire que le serveur ne connaît pas (404) → erreur. */
    const val INCONNU = """{"detail": "Clé ou matériel introuvable"}"""
}
