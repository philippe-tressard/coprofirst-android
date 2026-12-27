<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Provenance des pièces jointes de la release

GÉNÉRÉ par scripts/importer-contrat.sh — NE PAS MODIFIER À LA MAIN.

| | |
|---|---|
| Source | philippe-tressard/coprofirst v4.38.0, pièces jointes `openapi.json tables-clients.json constantes-clients.json icones-svg.json glossaire.json` et les textes `ISC MIT CC0-1.0` de la release, tables-clients.json à v4.52.0 |
| Commit | `f35d4c225fa3b41b4c7326d760cb2748fc36702d` (`v4.38.0`) |
| Version du contrat | `4.14.0` (servie par chaque installation en `version_contrat` de `GET /config`) |
| Préfixe servi | `/api` : les chemins du schéma s'entendent sous `https://<hôte>/api` |
| Charte | `tables-clients.json` (philippe-tressard/coprofirst v4.52.0) : jetons de la charte et des palettes, d'où `scripts/generer_charte.py` tire `Palette` au build |
| Constantes | `constantes-clients.json` : ce que le serveur applique sans le dire dans le contrat (longueur du mot de passe, schémas de lien…) |
| Glossaire | `glossaire.json` (philippe-tressard/coprofirst v4.38.0) : le terme anglais de chaque terme de copropriété, sa forme courte et ses traductions retirées, que l'app emploie sans le retraduire (#470, #481) |
| Icônes | `icones-svg.json` : les tracés Lucide du site (ISC, MIT pour la part issue de Feather), le logo WhatsApp de Simple Icons (CC0-1.0) ; leurs textes dans `LICENSES/` |
| Au-dessus du plancher | `au-dessus/openapi.json` : la pièce de v4.52.0 ; seuls ses chemins `/appareils/{abonnement}/jeton-lecture /appareils/avertissement /bailleur/mes-lots-a-rendre /bailleur/mes-lots-loues/{lot_id}/rendre /bailleur/locataires-sans-bail /bailleur/lots/{lot_id}/locataires/{locataire_id}/retirer /bailleur/baux/{bail_id}/commentaires /bailleur/arrivants/{bail_id}/commentaires /bailleur/mes-locations/{bail_id}/commentaires /bailleur/lots-rendus /bailleur/lots-rendus-du-conseil /bailleur/mes-lots-rendus /auth/app/session /bailleur/arrivants/{bail_id}/annuler-sortie /auth/mon-arrivee /admin/utilisateurs/{utilisateur_id}/arrivee /admin/utilisateurs/{utilisateur_id}/arrivee/traiter /admin/utilisateurs/{utilisateur_id}/societe/confirmer` (et leurs schémas) et ses champs `NotificationRead.etiquettes TicketRead.a_la_main TicketRead.prestataires_en_main GesteBailOut.commentaire UserRead.sans_mot_de_passe UserRead.regle_autres_batiments_mail EtatReglement.avertissement_question` sont greffés au client, derrière une porte de version |
| Normalisation | aucune : chaque fichier est la pièce jointe, à l'octet |
