// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.ui.graphics.Color
import fr.coprofirst.app.charte.Couleurs

/** Le fond et le trait d'une zone. */
data class Teinte(val fond: Color, val trait: Color)

/** Le pictogramme d'un signe (un tracé du site) et la couleur de sa pastille. */
data class Pictogramme(val icone: String, val fond: Color)

/**
 * Les couleurs du plan, par les codes que l'API sert (`teinte` d'une zone, `nature` d'un signe) : lues dans les tables
 * GÉNÉRÉES du site (`TablesDuPlan`, coprofirst#4048), jamais écrites ici.
 */
object TeintesDuPlan {
    /** Une teinte que cette version ne connaît pas se lit comme une partie commune. */
    fun de(code: String, c: Couleurs): Teinte = (TablesDuPlan.teintes[code] ?: TablesDuPlan.teintes.getValue("commune"))(c)

    /** `null` : un signe que cette version ne connaît pas ; il ne se dessine pas, la légende le nomme. */
    fun signe(nature: String, c: Couleurs): Pictogramme? = TablesDuPlan.signes[nature]?.invoke(c)

    /** Tracé d'un trait de mur. */
    const val BOX = "box"

    /** L'aplat d'or de mon lot, celui d'un lot allumé. */
    const val MON_LOT = "mon_lot"
}
