<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Provenance des pièces jointes de la release

GÉNÉRÉ par scripts/importer-contrat.sh — NE PAS MODIFIER À LA MAIN.

| | |
|---|---|
| Source | philippe-tressard/coprofirst v4.69.3, pièces jointes `openapi.json tables-clients.json constantes-clients.json icones-svg.json glossaire.json` et les textes `ISC MIT CC0-1.0` de la release, tables-clients.json à v4.92.2 |
| Commit | `642341fb276447d8431eec580736c6ed8a3ac5b8` (`v4.69.3`) |
| Version du contrat | `4.41.0` (servie par chaque installation en `version_contrat` de `GET /config`) |
| Préfixe servi | `/api` : les chemins du schéma s'entendent sous `https://<hôte>/api` |
| Charte | `tables-clients.json` (philippe-tressard/coprofirst v4.92.2) : jetons de la charte et des palettes, d'où `scripts/generer_charte.py` tire `Palette` au build |
| Constantes | `constantes-clients.json` : ce que le serveur applique sans le dire dans le contrat (longueur du mot de passe, schémas de lien…) |
| Glossaire | `glossaire.json` (philippe-tressard/coprofirst v4.69.3) : le terme anglais de chaque terme de copropriété, sa forme courte et ses traductions retirées, que l'app emploie sans le retraduire (#470, #481) |
| Icônes | `icones-svg.json` : les tracés Lucide du site (ISC, MIT pour la part issue de Feather), le logo WhatsApp de Simple Icons (CC0-1.0) ; leurs textes dans `LICENSES/` |
| Au-dessus du plancher | `au-dessus/openapi.json` : la pièce de v4.91.0 ; seuls ses chemins `/admin/seconds-locataires /admin/seconds-locataires/meme-foyer /admin/seconds-locataires/depart /admin/locataires-successifs /materiel /materiel/archives /materiel/etiquettes.pdf /materiel/{objet_id} /materiel/{objet_id}/historique /materiel/{objet_id}/photos /materiel/{objet_id}/archivage /materiel/{objet_id}/prendre /materiel/{objet_id}/confier /materiel/{objet_id}/consommer /materiel/{objet_id}/reapprovisionner /materiel/{objet_id}/vu /materiel/{objet_id}/perdre /materiel/{objet_id}/retrouver /materiel/prets/{detention_id} /materiel/prets/{detention_id}/rendre /acces/commandes/conditions /acces/mes-commandes/{commande_id}/liste-verifiee /acces/demandes /acces/demandes/{demande_id} /acces/demandes/{demande_id}/ancien /acces/demandes/{demande_id}/codes /acces/demandes/{demande_id}/affectation /acces/demandes/{demande_id}/site /acces/demandes/{demande_id}/remise /acces/demandes/{demande_id}/recap/apercu /acces/demandes/{demande_id}/facturation/apercu /acces/demandes/{demande_id}/facturation /acces/demandes/{demande_id}/refus /acces/demandes/{demande_id}/commentaire /acces/demandes/{demande_id}/liste /acces/stock /acces/stock/apercu /acces/stock/envoi` (et leurs schémas) et ses champs `AccesAdminOut.porteur_cle AccueilArrivantResultat.groupe BailArrivantOut.bailleur_nom_affiche CommandeAccesCreate.raison CommandeFiche.etape CommandeFiche.rang CommandeFiche.total`, le corps de `/admin/utilisateurs/{user_id}/accueil-arrivant`, la méthode `/uploads/avatar:delete`, la réponse de `/acces/mes-commandes:get`, le paramètre `/admin/annuaire/rapprochement?prenom /admin/annuaire/rapprochement?user_id /courriels-affaires?q /courriels-affaires?verdict` et la valeur ``, sont greffés au client, derrière une porte de version |
| Normalisation | aucune : chaque fichier est la pièce jointe, à l'octet |
