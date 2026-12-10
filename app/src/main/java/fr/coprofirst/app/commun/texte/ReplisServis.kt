// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.texte

import fr.coprofirst.app.commun.LangueDeLInterface.selon

/**
 * Ce qui s'affiche pour une valeur servie que l'app ne connaît pas encore — une installation
 * plus récente l'a ajoutée (#424) : une phrase lisible, JAMAIS le code (« en_revue »). Les
 * phrases de l'iOS (`ReplisServis`, coprofirst-ios#449), déclinées par nature de valeur (#430).
 * Une table de libellés ne rend jamais la clé qu'elle ignore (`table[code] ?: code`,
 * `LibelleTeinte.brut(code)`) : `scripts/test_replis_servis.py` le refuse.
 *
 * Lues par du code de données, sans contexte pour une ressource : leur anglais s'écrit ici,
 * à la langue de l'interface (`LangueDeLInterface.selon`, #470).
 */
object ReplisServis {
    /** L'état ou le statut d'une chose : accès, objet, bail, annonce, affaire, délégation, avis, message, visite, tâche, demande. */
    val ETAT: String get() = selon("État à voir sur le site", "Status to check on the site")

    /** Le statut d'un compte. */
    val STATUT: String get() = selon("Statut à voir sur le site", "Status to check on the site")

    /** Le rôle d'un compte. */
    val ROLE: String get() = selon("Rôle à voir sur le site", "Role to check on the site")

    /** Le type d'un accès, d'un objet, d'un prestataire, d'une annonce. */
    val TYPE: String get() = selon("Type à voir sur le site", "Type to check on the site")

    /** La catégorie d'une annonce. */
    val CATEGORIE: String get() = selon("Catégorie à voir sur le site", "Category to check on the site")

    /** Une valeur d'une autre nature : la gravité d'un constat, le nom d'une tâche. */
    val VALEUR: String get() = selon("À voir sur le site", "To check on the site")
}
