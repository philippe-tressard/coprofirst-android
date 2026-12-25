<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Provenance des pièces jointes de la release

GÉNÉRÉ par scripts/importer-contrat.sh — NE PAS MODIFIER À LA MAIN.

| | |
|---|---|
| Source | philippe-tressard/coprofirst v4.5.0, pièces jointes `openapi.json tables-clients.json constantes-clients.json icones-svg.json glossaire.json` et les textes `ISC MIT CC0-1.0` de la release, glossaire.json à v4.7.0, tables-clients.json à v4.40.0 |
| Commit | `a5eb984788c2c9813f3bdf3cf998c069c5eaea19` (`v4.5.0`) |
| Version du contrat | `3.16.0` (servie par chaque installation en `version_contrat` de `GET /config`) |
| Préfixe servi | `/api` : les chemins du schéma s'entendent sous `https://<hôte>/api` |
| Charte | `tables-clients.json` (philippe-tressard/coprofirst v4.40.0) : jetons de la charte et des palettes, d'où `scripts/generer_charte.py` tire `Palette` au build |
| Constantes | `constantes-clients.json` : ce que le serveur applique sans le dire dans le contrat (longueur du mot de passe, schémas de lien…) |
| Glossaire | `glossaire.json` (philippe-tressard/coprofirst v4.7.0) : le terme anglais de chaque terme de copropriété, sa forme courte et ses traductions retirées, que l'app emploie sans le retraduire (#470, #481) |
| Icônes | `icones-svg.json` : les tracés Lucide du site (ISC, MIT pour la part issue de Feather), le logo WhatsApp de Simple Icons (CC0-1.0) ; leurs textes dans `LICENSES/` |
| Au-dessus du plancher | `au-dessus/openapi.json` : la pièce de v4.38.0 ; seuls ses chemins `/tickets/{ticket_id}/reclassement /acces/{type_cle}/{objet_id}/personne-exterieure /bailleur/baux-du-conseil /bailleur/arrivants /bailleur/arrivants/{bail_id} /bailleur/arrivants/{bail_id}/terminer /bailleur/arrivants/{bail_id}/acces /bailleur/arrivants/{bail_id}/remettre-acces /bailleur/arrivants/{bail_id}/rendre-acces /bailleur/arrivants/{bail_id}/acces/historique /bailleur/arrivants/{bail_id}/bienvenue /auth/passkeys/connexion/defi /auth/passkeys/connexion /admin/fiches/recherche /admin/fiches/personnes/{compte_id} /admin/fiches/lots/{lot_id} /admin/fiches/sans-compte/{reference} /bailleur/acces-des-baux /bailleur/acces-des-baux-du-conseil /bailleur/baux/{bail_id}/acces/historique /bailleur/baux/{bail_id}/historique /bailleur/arrivants/{bail_id}/historique /bailleur/mes-locations/{bail_id}/historique /bailleur/baux-supprimes /bailleur/baux-supprimes-du-conseil /bailleur/mes-locations-supprimees /bailleur/mes-locations /ma-fiche /ma-fiche/pdf /plan /plan/mes-niveaux /plan/niveaux /plan/niveaux/{niveau_id} /lots/schema-coupe` (et leurs schémas) et ses champs `AccesPorteur.personne_exterieure AccesPorteur.peut_confier AccesAdminOut.personne_exterieure AccesAdminOut.peut_confier TicketRead.nombre_suites AccesPorteur.note_occupant AccesPorteur.modifie_le AccesAdminOut.note_occupant UserRead.passkey_a_enregistrer UserRead.passkey_exigee BailOut.locataire_cle BailUpdate.date_entree BailOut.date_entree_connue BailLocataireOut.date_entree_connue AccesAdminOut.locataire_nom LotRead.nom_courant LotRead.designation_reglement BailLocataireOut.lot_nom BailLocataireOut.lot_etage_libelle_complet BailLocataireOut.lot_batiment_situation LotRead.batiment_situation LotRead.box` sont greffés au client, derrière une porte de version |
| Normalisation | aucune : chaque fichier est la pièce jointe, à l'octet |
