<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Provenance des pièces jointes de la release

GÉNÉRÉ par scripts/importer-contrat.sh — NE PAS MODIFIER À LA MAIN.

| | |
|---|---|
| Source | philippe-tressard/coprofirst v3.153.2, pièces jointes `openapi.json tables-clients.json constantes-clients.json icones-svg.json glossaire.json` et les textes `ISC MIT CC0-1.0` de la release |
| Commit | `e711cf88818c9cac3f956ed8cf377ff682bf0f24` (`v3.153.2`) |
| Version du contrat | `3.9.0` (servie par chaque installation en `version_contrat` de `GET /config`) |
| Préfixe servi | `/api` : les chemins du schéma s'entendent sous `https://<hôte>/api` |
| Charte | `tables-clients.json` (philippe-tressard/coprofirst v3.153.2) : jetons de la charte et des palettes, d'où `scripts/generer_charte.py` tire `Palette` au build |
| Constantes | `constantes-clients.json` : ce que le serveur applique sans le dire dans le contrat (longueur du mot de passe, schémas de lien…) |
| Glossaire | `glossaire.json` (philippe-tressard/coprofirst v3.153.2) : le terme anglais de chaque terme de copropriété, sa forme courte et ses traductions retirées, que l'app emploie sans le retraduire (#470, #481) |
| Icônes | `icones-svg.json` : les tracés Lucide du site (ISC, MIT pour la part issue de Feather), le logo WhatsApp de Simple Icons (CC0-1.0) ; leurs textes dans `LICENSES/` |
| Au-dessus du plancher | `au-dessus/openapi.json` : la pièce de v3.153.4 ; seuls ses chemins `` (et leurs schémas) et ses champs `AccesAdminOut.porteur_sans_compte` sont greffés au client, derrière une porte de version |
| Normalisation | aucune : chaque fichier est la pièce jointe, à l'octet |
