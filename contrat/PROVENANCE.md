<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Provenance des pièces jointes de la release

GÉNÉRÉ par scripts/importer-contrat.sh — NE PAS MODIFIER À LA MAIN.

| | |
|---|---|
| Source | philippe-tressard/coprofirst v4.82.4, pièces jointes `openapi.json tables-clients.json constantes-clients.json icones-svg.json glossaire.json` et les textes `ISC MIT CC0-1.0` de la release, tables-clients.json à v4.92.2 |
| Commit | `272592d2724c1f37bb50fbfcb8b7cffdd488d48a` (`v4.82.4`) |
| Version du contrat | `4.49.0` (servie par chaque installation en `version_contrat` de `GET /config`) |
| Préfixe servi | `/api` : les chemins du schéma s'entendent sous `https://<hôte>/api` |
| Charte | `tables-clients.json` (philippe-tressard/coprofirst v4.92.2) : jetons de la charte et des palettes, d'où `scripts/generer_charte.py` tire `Palette` au build |
| Constantes | `constantes-clients.json` : ce que le serveur applique sans le dire dans le contrat (longueur du mot de passe, schémas de lien…) |
| Glossaire | `glossaire.json` (philippe-tressard/coprofirst v4.82.4) : le terme anglais de chaque terme de copropriété, sa forme courte et ses traductions retirées, que l'app emploie sans le retraduire (#470, #481) |
| Icônes | `icones-svg.json` : les tracés Lucide du site (ISC, MIT pour la part issue de Feather), le logo WhatsApp de Simple Icons (CC0-1.0) ; leurs textes dans `LICENSES/` |
| Au-dessus du plancher | `au-dessus/openapi.json` : la pièce de v4.91.0 ; seuls ses chemins `/materiel/{objet_id}/consommer /materiel/{objet_id}/reapprovisionner` (et leurs schémas) et ses champs `AccesAdminOut.porteur_cle ObjetCree.rangement_perimetre ObjetModifie.rangement_perimetre ObjetRead.rangement_lieu ObjetRead.rangement_perimetre`, le corps de ``, la méthode ``, la réponse de ``, le paramètre `/courriels-affaires?q /courriels-affaires?verdict` et la valeur `ObjetCree.nature.consommable ObjetRead.nature.consommable ObjetRead.etat.epuise /materiel/etiquettes.pdf?nature.consommable`, sont greffés au client, derrière une porte de version |
| Normalisation | aucune : chaque fichier est la pièce jointe, à l'octet |
