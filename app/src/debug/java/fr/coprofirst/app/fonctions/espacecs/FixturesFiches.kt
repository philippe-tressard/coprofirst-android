// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

/**
 * Les réponses du serveur pour Espace CS › Fiches (coprofirst#3780, #661), en JSON, lues par le client
 * GÉNÉRÉ. Tout est inventé : aucun nom de personne réelle, des adresses `exemple.test`. Un lot y porte `occupants`,
 * la liste, jamais `occupant`, dont le retrait est annoncé. Dans le build de débogage seulement.
 */
object FixturesFiches {
    /** GET /admin/fiches/recherche (personnes) → `ResultatRecherche`. La deuxième n'a pas encore ouvert son compte ; la troisième n'en a pas : elle a sa fiche (#674, #826). */
    const val PERSONNES = """
        {"lignes": [
           {"type": "personne", "id": 31, "titre": "Sacha EXEMPLE", "sous_titre": "Copropriétaire bailleur",
            "liens": ["Logement 31 (lot 12)", "Cave (lot 45)"], "sans_compte": false, "compte_ouvert": true, "nb_a_verifier": 1,
            "rang_coproprietaire": 0, "coproprietaire": ""},
           {"type": "personne", "id": 32, "titre": "Morgan FICTIF", "sous_titre": "Locataire",
            "liens": ["Logement 31 (lot 12)"], "sans_compte": false, "compte_ouvert": false, "nb_a_verifier": 0,
            "rang_coproprietaire": 1, "coproprietaire": "Sacha EXEMPLE"},
           {"type": "lot", "id": 12, "titre": "Céleste MODÈLE", "sous_titre": "Sans compte",
            "liens": ["Logement 31 (lot 12)"], "sans_compte": true, "fiche_sans_compte": "bail-5", "nb_a_verifier": 0,
            "rang_coproprietaire": 2, "coproprietaire": "Sacha EXEMPLE"}],
         "filtres": {
           "batiments": [{"valeur": "1", "libelle": "Bâtiment A"}, {"valeur": "2", "libelle": "Bâtiment B"}],
           "etages": [{"valeur": "0", "libelle": "Rez-de-chaussée"}, {"valeur": "3", "libelle": "3ème étage"}],
           "natures": [{"valeur": "appartement", "libelle": "Appartement"}, {"valeur": "cave", "libelle": "Cave"}]}}
    """

    /** GET /admin/fiches/recherche?objet=lots → `ResultatRecherche`. */
    const val LOTS = """
        {"lignes": [
           {"type": "lot", "id": 12, "titre": "Logement 31 (lot 12)", "sous_titre": "3ème étage",
            "liens": ["Sacha EXEMPLE", "Morgan FICTIF", "Céleste MODÈLE"], "sans_compte": false, "nb_a_verifier": 1,
            "rang_coproprietaire": 0, "coproprietaire": "Sacha EXEMPLE"},
           {"type": "lot", "id": 45, "titre": "Cave (lot 45)", "sous_titre": "Sous-sol",
            "liens": ["Sacha EXEMPLE"], "sans_compte": false, "nb_a_verifier": 0,
            "rang_coproprietaire": 0, "coproprietaire": "Sacha EXEMPLE"}],
         "filtres": {
           "batiments": [{"valeur": "1", "libelle": "Bâtiment A"}, {"valeur": "2", "libelle": "Bâtiment B"}],
           "etages": [{"valeur": "0", "libelle": "Rez-de-chaussée"}, {"valeur": "3", "libelle": "3ème étage"}],
           "natures": [{"valeur": "appartement", "libelle": "Appartement"}, {"valeur": "cave", "libelle": "Cave"}]}}
    """

    /** GET /admin/fiches/recherche → `ResultatRecherche`. Rien ne répond aux filtres : les choix restent servis. */
    const val AUCUNE = """
        {"lignes": [],
         "filtres": {
           "batiments": [{"valeur": "1", "libelle": "Bâtiment A"}, {"valeur": "2", "libelle": "Bâtiment B"}],
           "etages": [{"valeur": "0", "libelle": "Rez-de-chaussée"}, {"valeur": "3", "libelle": "3ème étage"}],
           "natures": [{"valeur": "appartement", "libelle": "Appartement"}, {"valeur": "cave", "libelle": "Cave"}]}}
    """

    /**
     * GET /admin/fiches/personnes/{id} → `FichePersonne` (#666). Le lot 12 a deux occupants — l'un a un
     * compte, l'autre non — et deux copropriétaires, la personne comprise ; son badge a deux porteurs, le second un stock.
     */
    const val PERSONNE = """
        {"compte": {"id": 31, "prenom": "Sacha", "nom": "Exemple", "nom_affiche": "Sacha EXEMPLE", "email": "sacha@exemple.test",
                    "telephone": "01 99 00 00 31", "societe": "Atelier Fictif", "fonction": "Gérance", "statut": "copropriétaire_bailleur",
                    "statut_libelle": "Copropriétaire bailleur", "actif": true, "roles": ["conseil_syndical"],
                    "roles_libelles": ["Conseil syndical"], "email_verifie": true, "cree_le": "2026-02-03T09:00:00Z",
                    "derniere_connexion": null, "batiment_nom": "Bâtiment B", "etage_libelle": "1er étage",
                    "communaute_exclusion": null},
         "lots": [
           {"id": 12, "numero": "12", "type": "appartement", "nom_du_lot": "Logement 31 (lot 12)", "batiment_nom": "Bâtiment A",
            "libelle_type_complet": "Appartement T3", "etage_libelle_complet": "3ème étage", "type_lien": "bailleur",
            "type_lien_libelle": "Copropriétaire bailleur",
            "coproprietaires": [{"nom": "Claude FICTIF", "id": 33, "source": "compte"}, {"nom": "Sacha EXEMPLE", "id": 31, "source": "compte"}],
            "occupants": [{"nom": "Morgan FICTIF", "id": 32, "source": "compte"}, {"nom": "Céleste MODÈLE", "source": "bail", "fiche_sans_compte": "bail-5"}]},
           {"id": 45, "numero": "45", "type": "cave", "nom_du_lot": "Cave (lot 45)", "batiment_nom": "Bâtiment A",
            "libelle_type_complet": "Cave", "etage_libelle_complet": "Sous-sol", "type_lien": "bailleur",
            "type_lien_libelle": "Copropriétaire bailleur", "coproprietaires": [], "occupants": []}],
         "baux": [
           {"id": 5, "lot_id": 12, "lot_nom": "Logement 31 (lot 12)", "bailleur_id": 31, "locataire_id": null,
            "locataire_prenom": "Céleste", "locataire_nom": "Modèle", "locataire_email": "celeste@exemple.test",
            "locataire_telephone": null, "locataire_nom_affiche": "Céleste MODÈLE", "locataire_cle": "nom-celeste-modele",
            "date_entree": "2026-03-01", "date_sortie_prevue": "2029-02-28", "date_sortie_reelle": null, "statut": "actif",
            "statut_libelle": "Actif", "notes": "Clé de la cave remise en main propre.",
            "cree_le": "2026-03-01T09:00:00Z", "mis_a_jour_le": "2026-03-01T09:00:00Z",
            "objets": [{"id": 8, "bail_id": 5, "type": "cle", "libelle": "Clé de la cave", "quantite": 2, "reference": null,
                        "statut": "en_possession", "remis_le": "2026-03-01", "rendu_le": null, "notes": null,
                        "cree_le": "2026-03-01T09:00:00Z"}],
            "locataire": {"nom": "Céleste MODÈLE", "source": "bail", "courriel": "celeste@exemple.test", "fiche_sans_compte": "bail-5"},
            "bailleur": {"nom": "Sacha EXEMPLE", "id": 31, "source": "compte"}}],
         "mandats": [],
         "delegations": [
           {"id": 3, "mandant_id": 33, "mandant_nom": "Claude FICTIF", "aidant_id": 31, "aidant_nom": "Sacha EXEMPLE",
            "statut": "active", "statut_libelle": "Active", "motif": "Aide aux démarches", "date_debut": "2026-04-01",
            "date_fin": null, "cree_le": "2026-04-01T09:00:00Z"}],
         "acces": [
           {"id": 1, "code": "V-0001", "statut": "actif", "chez_locataire": false, "cree_le": "2026-02-03T09:00:00Z",
            "porteur_nom": "Claude FICTIF, Sacha EXEMPLE", "porteur_cle": "compte:33,compte:31", "porteur_rang": 1, "porteur_id": 31,
            "porteurs": [{"nom": "Claude FICTIF", "id": 33, "source": "compte"}, {"nom": "Sacha EXEMPLE", "id": 31, "source": "compte"}], "type_acces": "vigik", "type_libelle": "Vigik",
            "statut_libelle": "Actif", "perimetre_libelle": "Bât. A", "lot_id": 12, "lot_libelle": "Logement 31 (lot 12)",
            "commentaire": "Remis à la livraison."},
           {"id": 2, "code": "V-0002", "statut": "actif", "chez_locataire": false, "cree_le": "2026-02-03T09:00:00Z",
            "porteur_nom": "Stock du conseil", "porteur_cle": "stock", "porteur_rang": 9, "porteurs": [], "type_acces": "vigik", "type_libelle": "Vigik",
            "statut_libelle": "Actif", "perimetre_libelle": "Bât. A", "lot_id": 12, "lot_libelle": "Logement 31 (lot 12)"}],
         "affaires": [
           {"id": 12, "numero": "TK-012", "titre": "Fuite au 3ème étage", "statut": "ouvert", "etat_libelle": "Ouvert",
            "close": false, "cree_le": "2026-11-03T10:00:00Z", "ferme_le": null, "auteur_nom": "Claude FICTIF",
            "auteur": {"nom": "Claude FICTIF", "id": 33, "source": "compte"},
            "lot_id": 12, "lot_nom": "Logement 31 (lot 12)"}],
         "participation": {"sondages_votes": 1, "idees": 1, "annonces": 0,
            "sondages": [{"id": 4, "titre": "Quel jour pour le ménage ?", "date": "2026-10-01T09:00:00Z", "lien": "/sondages/4"}],
            "liste_idees": [{"id": 7, "titre": "Un composteur dans la cour", "date": "2026-10-02T09:00:00Z", "lien": "/idees#idee-7"}],
            "liste_annonces": []},
         "commandes": [{"id": 71, "type_libelle": "Badge Vigik", "quantite": 2, "lot_nom": "Logement 31 (lot 12)",
                        "cree_le": "2026-11-03T10:00:00Z"}],
         "demande_profil_en_attente": true,
         "a_verifier": [{"code": "logement_absent", "gravite": "a_verifier",
                         "message": "Le logement habité ne correspond à aucun lot.", "lots": ["12"]}]}
    """

    /** GET /admin/fiches/lots/{id} → `FicheLot`. */
    const val LOT = """
        {"lot": {"id": 12, "numero": "12", "type": "appartement", "nom_du_lot": "Logement 31 (lot 12)", "batiment_nom": "Bâtiment A",
                 "libelle_type_complet": "Appartement T3", "libelle_nature": "Appartement", "etage_libelle_complet": "3ème étage",
                 "superficie": 64.5, "explication": "Le lot réunit deux lots d'origine.",
                 "quotes_parts": [{"cle": "generales", "libelle": "Charges générales", "numerateur": 1250, "denominateur": 100000}]},
         "personnes": [
           {"nom": "Sacha EXEMPLE", "id": 31, "lien": "bailleur", "lien_libelle": "Copropriétaire bailleur",
            "courriel": "sacha@exemple.test", "telephone": "01 99 00 00 31", "source": "compte", "autres_lots": ["Cave (lot 45)"]},
           {"nom": "Céleste MODÈLE", "lien": "locataire", "lien_libelle": "Locataire", "courriel": "celeste@exemple.test",
            "source": "bail", "fiche_sans_compte": "bail-5", "autres_lots": ["Cave (lot 45)"]}],
         "baux": [], "mandats": [
           {"id": 9, "lot_id": 12, "lot_nom": "Logement 31 (lot 12)", "type_mandat": "gestion_locative", "date_debut": "2026-01-01",
            "date_fin": null, "actif": true, "mandataire": {"nom": "Dominique FICTIF", "id": 34, "source": "compte"},
            "bailleur": {"nom": "Sacha EXEMPLE", "id": 31, "source": "compte"}}],
         "acces": [], "affaires": [],
         "documents": [{"id": 2, "titre": "État descriptif du lot", "publie_le": "2026-05-04T09:00:00Z"}],
         "a_verifier": []}
    """

    /**
     * GET /admin/fiches/sans-compte/{reference} → `FicheSansCompte` (#674). Deux homonymes la partagent : ses
     * deux courriels, l'avertissement du serveur ; un compte porte le même nom ; une source que l'app ne connaît pas.
     */
    const val SANS_COMPTE = """
        {"reference": "bail-5", "nom_affiche": "Céleste MODÈLE", "liens_libelles": ["Copropriétaire", "Locataire"],
         "sources": ["fichier", "bail", "registre"], "courriels": ["celeste@exemple.test", "c.modele@exemple.test"],
         "telephones": ["01 99 00 00 35"], "comptes_du_meme_nom": [{"nom": "Céleste MODÈLE", "id": 36, "source": "compte"}],
         "avertissement": "Lots réunis par le nom : deux homonymes sans compte partagent cette fiche.",
         "lots": [
           {"id": 12, "numero": "12", "type": "appartement", "nom_du_lot": "Logement 31 (lot 12)", "batiment_nom": "Bâtiment A",
            "libelle_type_complet": "Appartement T3", "etage_libelle_complet": "3ème étage", "type_lien": "locataire",
            "type_lien_libelle": "Locataire", "coproprietaires": [{"nom": "Sacha EXEMPLE", "id": 31, "source": "compte"}],
            "occupants": [{"nom": "Céleste MODÈLE", "source": "bail", "fiche_sans_compte": null}]}],
         "baux": [], "acces": [],
         "a_verifier": [{"code": "logement_absent", "gravite": "a_verifier", "message": "Son bail n'a pas de date de sortie.", "lots": ["12"]}]}
    """
}
