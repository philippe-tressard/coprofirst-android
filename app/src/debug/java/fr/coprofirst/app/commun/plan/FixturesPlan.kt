// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

/**
 * Le plan des lots tel que l'API le sert (coprofirst#3931, #660), en JSON, lu par le client GÉNÉRÉ et greffé. Une résidence
 * INVENTÉE, de rectangles : aucune géométrie d'une vraie copropriété n'entre dans ce dépôt. Dans le build de débogage seulement.
 *
 * Bâtiment A : un rez-de-chaussée (11), un troisième étage (12 et 13, l'escalier) ; bâtiment B : un rez-de-chaussée (21) ; un
 * sous-sol commun, dont une pièce réunit les caves 46 et 47. Le lot 45 n'est dessiné nulle part.
 */
object FixturesPlan {
    /** GET /plan/niveaux → `[NiveauResume]`. */
    const val NIVEAUX = """
        [
          {"id": 3, "batiment_id": 1, "batiment": "Bât. A", "etage": 3, "libelle": "3ème étage", "lots": [12, 13]},
          {"id": 1, "batiment_id": 1, "batiment": "Bât. A", "etage": 0, "libelle": "Rez-de-chaussée", "lots": [11]},
          {"id": 4, "batiment_id": 2, "batiment": "Bât. B", "etage": 0, "libelle": "Rez-de-chaussée", "lots": [21]},
          {"id": 9, "batiment_id": null, "batiment": "Commun", "etage": -1, "libelle": "Sous-sol 1", "lots": [46, 47, 52]}]
    """

    /** GET /plan/niveaux/1, au conseil : tous les lots ont leur nom → `NiveauPlan`. */
    const val REZ_DE_CHAUSSEE_A = """
        {"id": 1, "batiment_id": 1, "batiment": "Bât. A", "etage": 0, "libelle": "Rez-de-chaussée", "lots": [11], "cadre": [0, 0, 20, 12],
         "contours": [[[0, 0], [20, 0], [20, 12], [0, 12]]],
         "zones": [
            {"id": 11, "teinte": "logement", "libelle": "11", "centre": [4.0, 6.0], "points": [[0, 0], [8, 0], [8, 12], [0, 12]],
             "seuils": [[[3.5, 12], [4.5, 12]]], "lots": [{"id": 11, "nom_du_lot": "Logement 1 (lot 11)", "numero": "11", "nature": "appartement"}],
             "partagee": false, "nature": "lot", "portes": []},
            {"id": 90, "teinte": "escalier", "libelle": "", "centre": [10.0, 4.0], "points": [[8, 0], [12, 0], [12, 8], [8, 8]], "seuils": [[[9.5, 8], [10.5, 8]]],
             "lots": [], "partagee": false, "nature": "escalier", "portes": []}],
         "orientations": {"haut": "Rue des Essais", "droite": "", "bas": "Cour", "gauche": "Jardin"},
         "legende": [{"teinte": "logement", "libelle": "Logement"}, {"teinte": "escalier", "libelle": "Escalier"}], "revision": 3, "cadre_atelier": [0, 0, 20, 12]}
    """

    /** GET /plan/niveaux/3 → `NiveauPlan`. */
    const val TROISIEME_ETAGE_A = """
        {"id": 3, "batiment_id": 1, "batiment": "Bât. A", "etage": 3, "libelle": "3ème étage", "lots": [12, 13], "cadre": [0, 0, 20, 12],
         "contours": [[[0, 0], [20, 0], [20, 12], [0, 12]]],
         "zones": [
            {"id": 31, "teinte": "logement", "libelle": "31", "centre": [4.0, 6.0], "points": [[0, 0], [8, 0], [8, 12], [0, 12]],
             "seuils": [[[3.5, 12], [4.5, 12]]], "lots": [{"id": 12, "nom_du_lot": "Logement 31 (lot 12)", "numero": "12", "nature": "appartement"}],
             "partagee": false, "nature": "lot", "portes": []},
            {"id": 32, "teinte": "logement", "libelle": "32", "centre": [16.0, 6.0], "points": [[12, 0], [20, 0], [20, 12], [12, 12]],
             "seuils": [[[15.5, 12], [16.5, 12]]], "lots": [{"id": 13, "nom_du_lot": "Logement 32 (lot 13)", "numero": "13", "nature": "appartement"}],
             "partagee": false, "nature": "lot", "portes": []},
            {"id": 90, "teinte": "escalier", "libelle": "", "centre": [10.0, 4.0], "points": [[8, 0], [12, 0], [12, 8], [8, 8]], "seuils": [[[9.5, 8], [10.5, 8]]],
             "lots": [], "partagee": false, "nature": "escalier", "portes": []}],
         "orientations": {"haut": "Rue des Essais", "droite": "", "bas": "Cour", "gauche": "Jardin"},
         "legende": [{"teinte": "logement", "libelle": "Logement"}, {"teinte": "escalier", "libelle": "Escalier"}], "revision": 3, "cadre_atelier": [0, 0, 20, 12],
         "entrees": [{"depuis": [10, 13], "vers": [10, 12], "libelle": "Entrée", "a_ce_niveau": false}],
         "signes": [
            {"nature": "extincteur", "point": [9, 11], "angle": 0, "libelle": "Extincteur", "texte": ""},
            {"nature": "sortie_parking", "point": [11, 11], "angle": 90, "libelle": "Sortie", "texte": "Sortie"}],
         "legende_signes": [{"nature": "extincteur", "libelle": "Extincteur"}]}
    """

    /** GET /plan/niveaux/4 → `NiveauPlan`. */
    const val REZ_DE_CHAUSSEE_B = """
        {"id": 4, "batiment_id": 2, "batiment": "Bât. B", "etage": 0, "libelle": "Rez-de-chaussée", "lots": [21], "cadre": [0, 0, 20, 12],
         "contours": [[[0, 0], [20, 0], [20, 12], [0, 12]]],
         "zones": [
            {"id": 41, "teinte": "commerce", "libelle": "21", "centre": [10.0, 6.0], "points": [[0, 0], [20, 0], [20, 12], [0, 12]],
             "seuils": [[[9.5, 12], [10.5, 12]]], "lots": [{"id": 21, "nom_du_lot": "Local 1 (lot 21)", "numero": "21", "nature": "commerce"}], "partagee": false,
             "nature": "lot", "portes": []}],
         "orientations": {"haut": "Rue des Essais", "droite": "", "bas": "Cour", "gauche": "Jardin"},
         "legende": [{"teinte": "logement", "libelle": "Logement"}, {"teinte": "escalier", "libelle": "Escalier"}], "revision": 3, "cadre_atelier": [0, 0, 20, 12]}
    """

    /** GET /plan/niveaux/9, le sous-sol commun, une portion par bâtiment → `NiveauPlan`. */
    const val SOUS_SOL = """
        {"id": 9, "batiment_id": null, "batiment": "Commun", "etage": -1, "libelle": "Sous-sol 1", "lots": [46, 47, 52], "cadre": [0, 0, 40, 12],
         "contours": [[[0, 0], [40, 0], [40, 12], [0, 12]]],
         "zones": [
            {"id": 91, "teinte": "cave", "libelle": "46 · 47", "centre": [4.0, 6.0], "points": [[0, 0], [8, 0], [8, 12], [0, 12]],
             "seuils": [[[3.5, 12], [4.5, 12]]],
             "lots": [
                {"id": 46, "nom_du_lot": "Cave 46 (lot 46)", "numero": "46", "nature": "cave"},
                {"id": 47, "nom_du_lot": "Cave 47 (lot 47)", "numero": "47", "nature": "cave"}],
             "partagee": false, "nature": "lot", "portes": []},
            {"id": 92, "teinte": "parking", "libelle": "7", "centre": [34.0, 6.0], "points": [[30, 0], [38, 0], [38, 12], [30, 12]],
             "seuils": [[[33.5, 12], [34.5, 12]]], "lots": [{"id": 52, "nom_du_lot": "Place 7 (lot 52)", "numero": "52", "nature": "parking"}], "partagee": false,
             "nature": "lot", "portes": []}],
         "orientations": {"haut": "Rue des Essais", "droite": "", "bas": "Cour", "gauche": "Jardin"},
         "legende": [{"teinte": "logement", "libelle": "Logement"}, {"teinte": "escalier", "libelle": "Escalier"}], "revision": 3, "cadre_atelier": [0, 0, 40, 12],
         "portions": [
            {"batiment_id": 1, "batiment": "Bât. A", "cadre": [0, 0, 20, 12], "lots": [46, 47]},
            {"batiment_id": 2, "batiment": "Bât. B", "cadre": [20, 0, 20, 12], "lots": [52]}]}
    """

    /**
     * GET /plan/mes-niveaux : le 15 au 2e étage, le 12 au 3e, la cave 417 dans une pièce qui en réunit plusieurs ; les voisins
     * sont déjà muets, comme le serveur les sert → `[NiveauDeMesLots]`.
     */
    const val MES_NIVEAUX = """
        [
          {"id": 2, "batiment_id": 1, "batiment": "Bât. A", "etage": 2, "libelle": "2e étage", "lots": [15], "cadre": [0, 0, 20, 12],
           "contours": [[[0, 0], [20, 0], [20, 12], [0, 12]]],
           "zones": [
              {"id": 21, "teinte": "mon_lot", "libelle": "15", "centre": [4.0, 6.0], "points": [[0, 0], [8, 0], [8, 12], [0, 12]],
               "seuils": [[[3.5, 12], [4.5, 12]]], "lots": [{"id": 15, "nom_du_lot": "Logement 21 (lot 15)", "numero": "15", "nature": "appartement"}],
               "partagee": false},
              {"id": 22, "teinte": "autre_lot", "libelle": "", "centre": [16.0, 6.0], "points": [[12, 0], [20, 0], [20, 12], [12, 12]],
               "seuils": [[[15.5, 12], [16.5, 12]]], "lots": [], "partagee": false}],
           "orientations": {"haut": "Rue des Essais", "droite": "", "bas": "Cour", "gauche": "Jardin"},
           "legende": [{"teinte": "mon_lot", "libelle": "Mon lot"}, {"teinte": "escalier", "libelle": "Escalier"}]},
          {"id": 3, "batiment_id": 1, "batiment": "Bât. A", "etage": 3, "libelle": "3ème étage", "lots": [12], "cadre": [0, 0, 20, 12],
           "contours": [[[0, 0], [20, 0], [20, 12], [0, 12]]],
           "zones": [
              {"id": 31, "teinte": "mon_lot", "libelle": "31", "centre": [4.0, 6.0], "points": [[0, 0], [8, 0], [8, 12], [0, 12]],
               "seuils": [[[3.5, 12], [4.5, 12]]], "lots": [{"id": 12, "nom_du_lot": "Logement 31 (lot 12)", "numero": "12", "nature": "appartement"}],
               "partagee": false},
              {"id": 32, "teinte": "autre_lot", "libelle": "", "centre": [16.0, 6.0], "points": [[12, 0], [20, 0], [20, 12], [12, 12]],
               "seuils": [[[15.5, 12], [16.5, 12]]], "lots": [], "partagee": false}],
           "orientations": {"haut": "Rue des Essais", "droite": "", "bas": "Cour", "gauche": "Jardin"},
           "legende": [{"teinte": "mon_lot", "libelle": "Mon lot"}, {"teinte": "escalier", "libelle": "Escalier"}]},
          {"id": 9, "batiment_id": null, "batiment": "Commun", "etage": -1, "libelle": "Sous-sol 1", "lots": [417], "cadre": [0, 0, 40, 12],
           "contours": [[[0, 0], [40, 0], [40, 12], [0, 12]]],
           "zones": [
              {"id": 91, "teinte": "mon_lot", "libelle": "417", "centre": [4.0, 6.0], "points": [[0, 0], [8, 0], [8, 12], [0, 12]],
               "seuils": [[[3.5, 12], [4.5, 12]]], "lots": [{"id": 417, "nom_du_lot": "Cave 17 (lot 417)", "numero": "417", "nature": "cave"}], "partagee": true}],
           "orientations": {"haut": "Rue des Essais", "droite": "", "bas": "Cour", "gauche": "Jardin"},
           "legende": [{"teinte": "mon_lot", "libelle": "Mon lot"}, {"teinte": "escalier", "libelle": "Escalier"}],
           "portions": [{"batiment_id": 1, "batiment": "Bât. A", "cadre": [0, 0, 20, 12], "lots": [417]}]}]
    """

    /** GET /plan : deux bâtiments rattachés, et un appentis qui ne l'est pas → `PlanResidence`. */
    const val RESIDENCE = """
        {"situe": true, "largeur": 60, "hauteur": 40, "source": "Sources : essai", "parcelles": [[[0, 0], [60, 0], [60, 40], [0, 40]]],
         "contours": [
            {"id": 1, "reference": "essai-1", "batiment_id": 1, "libelle": "Bât. A", "points": [[5, 5], [25, 5], [25, 17], [5, 17]], "centre": [15.0, 11.0],
             "surface": 240, "rang": 1, "notable": true},
            {"id": 2, "reference": "essai-2", "batiment_id": 2, "libelle": "Bât. B", "points": [[35, 5], [55, 5], [55, 17], [35, 17]], "centre": [45.0, 11.0],
             "surface": 240, "rang": 2, "notable": true},
            {"id": 3, "reference": "essai-3", "batiment_id": null, "libelle": "", "points": [[28, 30], [31, 30], [31, 33], [28, 33]], "centre": [29.5, 31.5],
             "surface": 9, "rang": 3, "notable": false}]}
    """

    /** GET /lots/schema-coupe : tous les lots, dessinés ou non → `SchemaCoupe`. */
    const val COUPE = """
        {"batiments": [
            {"id": 1, "libelle": "Bât. A",
             "niveaux": [
                {"etage": 3, "libelle": "3ème étage",
                 "lots": [
                    {"id": 12, "numero": "12", "nature": "appartement", "libelle_nature": "Appartement", "nom_du_lot": "Logement 31 (lot 12)", "numero_usage": "31"},
                    {"id": 13, "numero": "13", "nature": "appartement", "libelle_nature": "Appartement", "nom_du_lot": "Logement 32 (lot 13)", "numero_usage": "32"}]},
                {"etage": 0, "libelle": "Rez-de-chaussée",
                 "lots": [{"id": 11, "numero": "11", "nature": "appartement", "libelle_nature": "Appartement", "nom_du_lot": "Appartement (lot 11)", "numero_usage": null}]}]},
            {"id": 2, "libelle": "Bât. B",
             "niveaux": [
                {"etage": null, "libelle": "",
                 "lots": [{"id": 21, "numero": "21", "nature": "commerce", "libelle_nature": "Commerce", "nom_du_lot": "Local 1 (lot 21)", "numero_usage": null}]}]}],
         "sous_sols": [
            {"etage": -1, "libelle": "Sous-sol 1", "photos": ["/uploads/essai/sous-sol.jpg"],
             "circulations": [
                {"code": "asc-a", "libelle": "Ascenseur A",
                 "lots": [
                    {"id": 45, "numero": "45", "nature": "cave", "libelle_nature": "Cave", "nom_du_lot": "Cave (lot 45)", "numero_usage": null,
                     "photos": ["/uploads/essai/cave.jpg"]},
                    {"id": 46, "numero": "46", "nature": "cave", "libelle_nature": "Cave", "nom_du_lot": "Cave 46 (lot 46)", "numero_usage": null},
                    {"id": 47, "numero": "47", "nature": "cave", "libelle_nature": "Cave", "nom_du_lot": "Cave 47 (lot 47)", "numero_usage": null}]},
                {"code": null, "libelle": "",
                 "lots": [
                    {"id": 52, "numero": "52", "nature": "parking", "libelle_nature": "Parking", "nom_du_lot": "La grande place (lot 52)", "numero_usage": "7",
                     "nom_courant": "La grande place"}]}]}],
         "non_situes": [{"id": 99, "numero": "99", "nature": "divers", "libelle_nature": "Divers", "nom_du_lot": "Divers (lot 99)", "numero_usage": null}]}
    """

    /** Les routes du plan au conseil, pour sa résidence simulée ; `null` : ce n'en est pas une. */
    fun repondre(methode: String, route: String): Pair<Int, String>? = when ("$methode $route") {
        "GET /plan" -> RESIDENCE
        "GET /plan/niveaux" -> NIVEAUX
        "GET /plan/niveaux/1" -> REZ_DE_CHAUSSEE_A
        "GET /plan/niveaux/3" -> TROISIEME_ETAGE_A
        "GET /plan/niveaux/4" -> REZ_DE_CHAUSSEE_B
        "GET /plan/niveaux/9" -> SOUS_SOL
        "GET /lots/schema-coupe" -> COUPE
        else -> null
    }?.let { 200 to it }
}
