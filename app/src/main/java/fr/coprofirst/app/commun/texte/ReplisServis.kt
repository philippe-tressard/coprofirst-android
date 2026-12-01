// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.texte

/**
 * Ce qui s'affiche pour une valeur servie que l'app ne connaît pas encore — une installation
 * plus récente l'a ajoutée (#424) : une phrase lisible, JAMAIS le code (« en_revue »). Les
 * phrases de l'iOS (`ReplisServis`, coprofirst-ios#449), déclinées par nature de valeur (#430).
 * Une table de libellés ne rend jamais la clé qu'elle ignore (`table[code] ?: code`,
 * `LibelleTeinte.brut(code)`) : `scripts/test_replis_servis.py` le refuse.
 */
object ReplisServis {
    /** L'état ou le statut d'une chose : accès, objet, bail, annonce, affaire, délégation, avis, message, visite, tâche, demande. */
    const val ETAT = "État à voir sur le site"

    /** Le statut d'un compte. */
    const val STATUT = "Statut à voir sur le site"

    /** Le rôle d'un compte. */
    const val ROLE = "Rôle à voir sur le site"

    /** Le type d'un accès, d'un objet, d'un prestataire, d'une annonce. */
    const val TYPE = "Type à voir sur le site"

    /** La catégorie d'une annonce. */
    const val CATEGORIE = "Catégorie à voir sur le site"

    /** Une valeur d'une autre nature : la gravité d'un constat, le nom d'une tâche. */
    const val VALEUR = "À voir sur le site"
}
