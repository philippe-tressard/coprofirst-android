// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

/** Rendre un lot, retirer un locataire sans bail, commenter un bail (coprofirst#4055, #716). */
object FixturesRetours {
    /**
     * GET /bailleur/mes-lots-a-rendre → `[LotARendre]` : son seul logement ne se rend pas, la place louée par bail et la cave
     * louée sans bail se rendent.
     */
    const val A_RENDRE = """
        [
          {"lot_id": 15, "bail_id": 3, "peut_rendre": false,
           "refus": "C'est votre seul logement : pour votre départ, voyez avec votre propriétaire ou le conseil syndical"},
          {"lot_id": 417, "bail_id": null, "peut_rendre": true, "refus": null},
          {"lot_id": 450, "bail_id": 5, "peut_rendre": true, "refus": null}
        ]
    """

    /** GET /bailleur/mes-lots-a-rendre → `[LotARendre]` : un seul lot loué, qui ne se rend pas. */
    const val SEUL_LOT = """
        [{"lot_id": 15, "bail_id": 3, "peut_rendre": false,
          "refus": "C'est votre seul lot : pour votre départ, voyez avec votre propriétaire ou le conseil syndical"}]
    """

    /** GET /bailleur/locataires-sans-bail → `[LocataireSansBail]`. */
    const val SANS_BAIL = """
        [{"lot_id": 417, "lot_nom": "Local à vélos (lot 417)", "locataire_id": 83, "locataire_nom_affiche": "Alix FICTIF"}]
    """

    /** GET …/lots-rendus, …/lots-rendus-du-conseil → `[LotSansBailOut]` : le locataire y est nommé. */
    const val RENDUS = """
        [{"cle": "490:83", "lot_id": 490, "lot_nom": "Place 50 (lot 490)", "locataire": "Alix FICTIF", "le": "2026-12-20T10:00:00Z",
          "historique": [{"texte": "Lot rendu par le locataire", "precisions": ["Motif : lot jamais remis au locataire"],
                          "auteur": "Alix FICTIF", "le": "2026-12-20T10:00:00Z", "commentaire": "Je n'ai jamais eu la télécommande."}]}]
    """
}
