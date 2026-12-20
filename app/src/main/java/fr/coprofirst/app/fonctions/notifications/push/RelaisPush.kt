// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

/**
 * Le drapeau des notifications push d'Android (#280). ÉTEINT, rien ne se propose, rien ne
 * s'enregistre, rien ne part, Firebase ne s'initialise pas — l'app ne demande pas une
 * autorisation qui ne servirait à rien. ALLUMÉ depuis le 20/12/2026, pour la version suivante
 * du test fermé : le relais de la référence l'est depuis le 22/11/2026 (secrets APNs et FCM
 * posés sur ses deux nœuds, `notifications_push` activé).
 *
 * Ce qui est réuni (voie A, décision de Philippe du 18/11/2026) : le relais de
 * CoproFirst avertit un téléphone Android par FCM (coprofirst#2789, contrat 2.10.0, en
 * production depuis v3.119.0) ; la licence permet Firebase Messaging (point 4) ; la
 * politique de confidentialité nomme Google et FCM ; la section « Sécurité des données »
 * le déclare (`docs/play-store/securite-des-donnees.md`). Le code est branché : l'offre de
 * la cloche, l'enregistrement par résidence, le retrait à la déconnexion, la notification
 * touchée.
 *
 * Même allumé, rien ne se fait sans la configuration Firebase injectée à la construction
 * (`ConfigFirebase` : la CI et un contributeur construisent sans push), ni auprès d'une
 * résidence qui ne dit pas servir le plancher (`Installation.sertLePlancher`), ni avant
 * « Activer » dans la cloche.
 *
 * Le filtre « seule l'alerte urgente part vers un téléphone » (v3.120.0) est sous le plancher
 * depuis v3.126.5 (contrat 2.14.0, #381) : une installation qui ne le sert pas ne s'ouvre pas.
 */
object RelaisPush {
    const val ACTIF: Boolean = true
}
