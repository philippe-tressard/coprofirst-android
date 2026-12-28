<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Provenance des pièces jointes de la release

GÉNÉRÉ par scripts/importer-contrat.sh — NE PAS MODIFIER À LA MAIN.

| | |
|---|---|
| Source | philippe-tressard/coprofirst v4.60.1, pièces jointes `openapi.json tables-clients.json constantes-clients.json icones-svg.json glossaire.json` et les textes `ISC MIT CC0-1.0` de la release, tables-clients.json à v4.69.0 |
| Commit | `33959027c64924ad496687ab7982a438f23afe7b` (`v4.60.1`) |
| Version du contrat | `4.32.0` (servie par chaque installation en `version_contrat` de `GET /config`) |
| Préfixe servi | `/api` : les chemins du schéma s'entendent sous `https://<hôte>/api` |
| Charte | `tables-clients.json` (philippe-tressard/coprofirst v4.69.0) : jetons de la charte et des palettes, d'où `scripts/generer_charte.py` tire `Palette` au build |
| Constantes | `constantes-clients.json` : ce que le serveur applique sans le dire dans le contrat (longueur du mot de passe, schémas de lien…) |
| Glossaire | `glossaire.json` (philippe-tressard/coprofirst v4.60.1) : le terme anglais de chaque terme de copropriété, sa forme courte et ses traductions retirées, que l'app emploie sans le retraduire (#470, #481) |
| Icônes | `icones-svg.json` : les tracés Lucide du site (ISC, MIT pour la part issue de Feather), le logo WhatsApp de Simple Icons (CC0-1.0) ; leurs textes dans `LICENSES/` |
| Au-dessus du plancher | `au-dessus/openapi.json` : la pièce de v4.69.0 ; seuls ses chemins `/auth/moyens-d-entree/revue /auth/question-mesure/fermer /auth/question-mesure/plus-tard /admin/utilisateurs/{utilisateur_id}/lots-du-nom /admin/utilisateurs/{utilisateur_id}/lots-du-nom/confirmer` (et leurs schémas) et ses champs `StatutServi.a_proposer TicketRead.a_confirmer_le TicketEvolutionCreate.date_fin TicketRead.stand_by_reprise TicketEvolutionCreate.stand_by TicketEvolutionCreate.stand_by_reprise EtatDemandeSuppression.raisons DemandeSuppressionRead.compte_efface DemandeSuppressionCreate.effacement_immediat DemandeSuppressionCreate.raison UserRead.telemetrie_question_reposee UserRead.telemetrie_muette UtilisateurAdminRead.telemetrie_question_reposee UtilisateurAdminRead.telemetrie_muette OptOutTelemetrieBody.anonyme UserRead.moyens_a_revoir UserRead.telemetrie_question_a_poser UtilisateurAdminRead.telemetrie_question_a_poser UtilisateurAdminRead.moyens_a_revoir UtilisateurAdminRead.ancien_nom GestesRoles.sous_preuve AdminUserUpdate.nom_confirme CompteAction.import_ids`, le corps de `/admin/utilisateurs/{user_id}/ajouter-role`, le paramètre `/auth/demande-suppression?effacement_immediat` et la valeur `StatutTicket.a_confirmer`, sont greffés au client, derrière une porte de version |
| Normalisation | aucune : chaque fichier est la pièce jointe, à l'octet |
