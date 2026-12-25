// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import fr.coprofirst.app.charte.Couleurs

/** Le fond et le trait d'une zone. */
data class Teinte(val fond: Color, val trait: Color)

/** Le pictogramme d'un signe (un tracé du site) et la couleur de sa pastille. */
data class Pictogramme(val icone: String, val fond: Color)

/**
 * Les couleurs du plan, par les codes que l'API sert (`teinte` d'une zone, `nature` d'un signe) : des jetons de la charte,
 * jamais une couleur écrite. La seule correspondance de l'app.
 *
 * Divergence déclarée (d'étape, coprofirst#4048) : le site tient ces deux tables dans son code et ne les publie pas encore ;
 * dès qu'une release les sert, elles se génèrent au build comme les autres, et ce fichier disparaît.
 */
object TeintesDuPlan {
    /** Un box est une place entre des murs : la teinte d'une place, soutenue. */
    private const val PART_DU_BOX = 0.35f

    fun de(code: String, c: Couleurs): Teinte = when (code) {
        "logement", "appartement" -> Teinte(c.primaryLight, c.primary)
        "commerce" -> Teinte(c.filAmbreFond, c.filAmbre)
        "cave" -> Teinte(c.filVioletFond, c.filViolet)
        "parking" -> Teinte(c.filCyanFond, c.filCyan)
        BOX -> Teinte(lerp(c.surface, c.filCyan, PART_DU_BOX), c.text)
        "divers" -> Teinte(c.filRoseFond, c.filRose)
        "balcon" -> Teinte(c.filOliveFond, c.filOlive)
        "terrasse" -> Teinte(c.filVertFond, c.filVert)
        "escalier", "cage" -> Teinte(c.neutreBordure, c.textMuted)
        "ascenseur" -> Teinte(c.border, c.textMuted)
        "local_technique" -> Teinte(c.jauneFond, c.jauneTexte)
        MON_LOT -> Teinte(c.accentPlein, c.text)
        "autre_lot" -> Teinte(c.surface, c.border)
        "lot" -> Teinte(c.surface, c.warningTexte)
        // Une partie commune, ou une teinte que cette version ne connaît pas.
        else -> Teinte(c.neutreFond, c.textMuted)
    }

    /** `null` : un signe que cette version ne connaît pas ; il ne se dessine pas, la légende le nomme. */
    fun signe(nature: String, c: Couleurs): Pictogramme? = when (nature) {
        "extincteur" -> Pictogramme("fire-extinguisher", c.dangerPlein)
        "bac_sable" -> Pictogramme("box", c.dangerPlein)
        "plan_incendie" -> Pictogramme("file-text", c.dangerPlein)
        "bacs_tri" -> Pictogramme("recycle", c.successPlein)
        "sortie_parking" -> Pictogramme("arrow-up", c.successPlein)
        else -> null
    }

    /** Tracé d'un trait de mur. */
    const val BOX = "box"

    /** L'aplat d'or de mon lot, celui d'un lot allumé. */
    const val MON_LOT = "mon_lot"
}
