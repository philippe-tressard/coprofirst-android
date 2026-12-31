// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.miseenpage

/**
 * La liste d'où vient la fiche ouverte (#817). La tablette tournée, la page revient à gauche de sa fiche et sa liste ne se
 * déclare qu'ensuite : la fiche l'ATTEND, à sa place, avec ce qui y est saisi. Une liste PARTIE pendant que la page reste
 * (l'onglet Kanban) rend au contraire toute la largeur à la page : sa fiche se tait, même la tablette tournée, et revient avec elle.
 * Une page qui revient sans liste (son onglet n'en a pas, ou elle ne s'est pas chargée) ne se distingue pas d'une liste encore en
 * route : la fiche reste alors à côté d'elle, avec « Retour » pour la fermer.
 */
enum class ListeDeLaFiche {
    Attendue,
    Presente,
    Partie,
    ;

    /** Ce qu'elle devient quand l'écran se compose : `enColonne`, elle occupe la colonne ; `page`, sa page est affichée. */
    fun suivante(fiche: Boolean, page: Boolean, enColonne: Boolean): ListeDeLaFiche = when {
        !fiche -> Attendue
        enColonne -> Presente
        this == Presente -> if (page) Partie else Attendue
        else -> this
    }
}
