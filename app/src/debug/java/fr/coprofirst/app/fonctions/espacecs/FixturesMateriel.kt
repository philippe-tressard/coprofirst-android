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
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "Bâtiment 2", "rangement_lieu": "", "note": "Clé plate", "sorties": []},
      {"id": 2, "nature": "cle", "repere": "C-05", "libelle": "Local technique", "rangement": "Boîte à clés, crochet 5",
       "quantite": 3, "perdus": 0, "disponibles": 2, "etat": "disponible", "a_verifier": false, "en_panne": false, "archivee": false,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "", "rangement_lieu": "", "sorties": [
         {"id": 51, "genre": "prestataire", "nom": "Ascenseurs du Parc (fictif)", "pris_le": "2026-12-01T09:00:00Z", "moi": false,
          "retour_prevu": "2026-12-10", "en_retard": true, "telephone": "01 99 00 00 01", "saisi_par_nom": "Alix DEMO"}]},
      {"id": 3, "nature": "materiel", "repere": "M-02", "libelle": "Tondeuse", "rangement": "Local vélos",
       "quantite": 1, "perdus": 0, "disponibles": 1, "etat": "en_panne", "a_verifier": false, "en_panne": true, "archivee": false,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "", "rangement_lieu": "", "sorties": []},
      {"id": 4, "nature": "materiel", "repere": "M-03", "libelle": "Échelle", "rangement": "Local vélos",
       "quantite": 1, "perdus": 0, "disponibles": 1, "etat": "disponible", "a_verifier": true, "en_panne": false, "archivee": false,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "", "rangement_lieu": "", "sorties": []},
      {"id": 5, "nature": "cle", "repere": "C-01", "libelle": "Ancienne cave", "rangement": "Tiroir du bureau",
       "quantite": 1, "perdus": 0, "disponibles": 1, "etat": "disponible", "a_verifier": false, "en_panne": false, "archivee": true,
       "cree_le": "2026-11-02T09:00:00Z", "ouvre_libelle": "", "rangement_lieu": "", "sorties": []}
    ]"""

    /** GET /materiel/{id} → `ObjetRead` : un stock de deux cents ampoules (6), plus que les quatre-vingt-dix-neuf d'une clé (coprofirst#4415). */
    private const val AMPOULES = """{"id": 6, "nature": "consommable", "repere": "S-01", "libelle": "Ampoule E27", "rangement": "Local technique",
       "quantite": 200, "perdus": 0, "disponibles": 200, "etat": "disponible", "a_verifier": true, "en_panne": false, "archivee": false,
       "cree_le": "2026-12-31T09:00:00Z", "ouvre_libelle": "", "rangement_lieu": "", "sorties": []}"""

    /**
     * Les fiches de tous les jours, et une (6) dont cette version ne connaît ni le type ni l'état (#831) : une installation plus récente
     * les a ajoutés. Hors du contrat d'ici, donc dérivée et non écrite.
     */
    val AVEC_UN_TYPE_INCONNU = OBJETS.trimEnd().removeSuffix("]") + ", " +
        AMPOULES.replace("\"consommable\"", "\"vehicule\"").replace("\"disponible\"", "\"immobilise\"") + "]"

    /** Les fiches de tous les jours, et un stock (6) dont il reste [reste] pièces. */
    fun avecUnStock(reste: Int) = OBJETS.trimEnd().removeSuffix("]") + ", " + AMPOULES.replace("200", "$reste") + "]"

    /** GET /prestataires → `[PrestataireRead]` : le second n'est plus au carnet. */
    const val PRESTATAIRES = """[
      {"id": 21, "nom": "Ascenseurs du Parc (fictif)", "specialite": "ascenseur", "actif": true, "telephones": []},
      {"id": 22, "nom": "Eaux de la Ville (fictif)", "specialite": "eau", "actif": false, "archivee": true, "telephones": []}
    ]"""

    /** Plus rien à prendre dans un stock (409) → erreur. */
    const val EPUISE = """{"detail": "Le stock est épuisé : rafraîchissez la page."}"""

    /** Une fiche ou un exemplaire que le serveur ne connaît pas (404) → erreur. */
    const val INCONNU = """{"detail": "Clé ou matériel introuvable"}"""
}
