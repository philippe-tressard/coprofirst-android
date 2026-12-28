// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import java.io.Serializable

/**
 * Où un écran peut mener dans la résidence ouverte — la porte de l'iOS
 * (`Navigation/Porte/Destination.swift`). Un écran ne l'ouvre que par `contexte.ouvrir`,
 * jamais en touchant à la barre lui-même.
 *
 * Un lien d'application y entre par son chemin (`LienDuSite`, #147) ; son adresse et la
 * connexion qu'il demande sont l'affaire de l'entrée (#7).
 */
sealed interface Destination {
    /**
     * Une page du menu, par son identifiant (`PagesParDefaut`), ou une entrée fixe de « Plus » ; `onglet` :
     * celui d'une page à onglets sur lequel l'ouvrir (`espace-cs` › `baux`, #657), que `CadreAOnglets` honore —
     * un onglet que le compte n'a pas laisse le premier. `sous` : son sous-onglet (`location` › `archives`, #770).
     */
    data class Page(val id: String, val onglet: String? = null, val sous: String? = null) : Destination

    /**
     * Un élément précis, par sa nature (`affaire`, `sondage`… — celles du fil) et son
     * identifiant : la fiche que le menu de cette nature déclare (`RegistreDesMenus.fiches`).
     */
    data class Element(val nature: String, val id: String) : Destination

    /** La cloche : la liste des alertes, en feuille. */
    data object Notifications : Destination
}

/**
 * La fiche d'un élément, déclarée par son menu au registre : son titre (la barre du haut)
 * et son écran, qui reçoit le contexte de la résidence et l'identifiant de l'élément.
 */
class FicheDeMenu(@StringRes val titre: Int, val ecran: @Composable (ContexteDeMenu, String) -> Unit)

/**
 * L'onglet, et son sous-onglet, sur lequel la porte ouvre une page. `demande` compte les demandes : la même alerte touchée
 * une seconde fois ramène à l'onglet qu'on avait quitté (#770).
 */
data class OngletVise(val onglet: String, val sous: String? = null, val demande: Int = 0) : Serializable

/** Où la porte pose une destination — `Aiguillage` de l'iOS. */
sealed interface Aiguillage {
    /** Une page de la barre, et l'onglet de cette page où l'ouvrir (`Destination.Page.onglet`). */
    data class Onglet(val id: String, val vise: OngletVise? = null) : Aiguillage

    data class PageDePlus(val id: String, val vise: OngletVise? = null) : Aiguillage

    data class Fiche(val element: Destination.Element) : Aiguillage

    data object Cloche : Aiguillage

    /** Rien ne la porte dans l'app : l'appelant garde son repli (« Voir sur le site »). */
    data object Aucun : Aiguillage

    companion object {
        /**
         * ⚠️ Deux écarts déclarés avec l'iOS (#85) : une page de « Plus » s'y OUVRE (l'iOS
         * n'ouvre que l'onglet « Plus ») ; une page que le compte ne voit pas ne mène nulle
         * part (l'iOS revient au fil) — l'appelant le sait par `ouvrir` et garde son repli.
         * Un lien d'application, lui, revient au fil (`EcranResidence`, #147), comme l'iOS.
         *
         * @param barre les pages de la barre, dans leur ordre ; @param plus celles de « Plus » ;
         * @param fiches les natures qu'un menu déclare ouvrir ; @param cloche la page des alertes existe.
         */
        fun aiguiller(
            destination: Destination,
            barre: List<String>,
            plus: List<String>,
            fiches: Set<String>,
            cloche: Boolean,
        ): Aiguillage = when (destination) {
            is Destination.Page -> when {
                destination.id in barre -> Onglet(destination.id, destination.vise)
                destination.id in plus || PagesDePlus.fixe(destination.id) != null -> PageDePlus(destination.id, destination.vise)
                else -> Aucun
            }
            is Destination.Element -> if (destination.nature in fiches) Fiche(destination) else Aucun
            Destination.Notifications -> if (cloche) Cloche else Aucun
        }

        private val Destination.Page.vise: OngletVise? get() = onglet?.let { OngletVise(it, sous) }
    }
}
