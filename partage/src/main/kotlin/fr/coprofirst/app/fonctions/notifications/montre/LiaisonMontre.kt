// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.montre

/**
 * Le drapeau de la liaison téléphone ↔ montre (#207). ALLUMÉ le 18/12/2026, les trois
 * conditions réunies :
 * 1. coprofirst sert le jeton de montre (coprofirst#2771 : portée « montre », `GET
 *    /notifications` seul, révocable, expirant, émis au téléphone authentifié), décrit par le
 *    contrat au plancher (`/montres`) ;
 * 2. Philippe a accepté le canal, le Data Layer des Google Play services (#207, verrou 2,
 *    18/12/2026 ; la licence le permet, #212) ;
 * 3. la section « Sécurité des données » de Google Play (`docs/play-store/securite-des-donnees.md`)
 *    et la politique de confidentialité de coprofirst.fr disent ce que la montre reçoit et lit.
 *
 * Les deux bouts sont testés par un canal simulé ; le passage réel par le Data Layer, entre un
 * téléphone et une montre appairés, reste INCONNU : l'appairage d'émulateurs demande un compte
 * Google (#207). Éteint, la montre ne se relie pas, ne garde rien, n'appelle rien.
 *
 * UN drapeau pour les deux côtés (`:partage`).
 */
object LiaisonMontre {
    const val ACTIF: Boolean = true
}
