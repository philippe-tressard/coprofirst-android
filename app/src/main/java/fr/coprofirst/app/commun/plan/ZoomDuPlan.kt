// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import kotlin.math.max
import kotlin.math.min

/** Ce qu'on voit d'un plan, en mètres : le coin du haut à gauche, la largeur et la hauteur. */
data class Vue(val x: Float, val y: Float, val largeur: Float, val hauteur: Float) {
    val centre: PointPlan get() = PointPlan(x + largeur / 2, y + hauteur / 2)

    companion object {
        /** La vue survit à une rotation et au défilement de la liste qui la porte. */
        val Gardee: Saver<Vue, Any> = listSaver({ listOf(it.x, it.y, it.largeur, it.hauteur) }, { Vue(it[0], it[1], it[2], it[3]) })
    }
}

/**
 * Le dessin dans sa place à l'écran : combien de pixels fait un mètre, et où tombe un point. Le plan tient entier dans sa
 * place, centré.
 */
class Cadrage(val vue: Vue, largeur: Float, hauteur: Float) {
    val echelle: Float = min(largeur / vue.largeur, hauteur / vue.hauteur)
    private val margeX = (largeur - vue.largeur * echelle) / 2
    private val margeY = (hauteur - vue.hauteur * echelle) / 2

    fun ecranX(x: Float): Float = margeX + (x - vue.x) * echelle
    fun ecranY(y: Float): Float = margeY + (y - vue.y) * echelle

    /** Le point du plan sous ce point de l'écran. */
    fun point(x: Float, y: Float) = PointPlan(vue.x + (x - margeX) / echelle, vue.y + (y - margeY) / echelle)
}

/** Agrandir et déplacer un plan, comme le site : jamais hors du cadre, douze fois au plus. */
object ZoomDuPlan {
    /** Au-delà, le trait d'une porte remplirait l'écran. */
    const val MAX = 12f

    /** Ce que fait un toucher de « Agrandir » ou de « Réduire ». */
    const val PAS = 1.6f

    /** Le plus près qu'un plan s'ouvre de lui-même. */
    private const val OUVERTURE_MAX = 4f

    /** Sous cette taille à l'écran, le numéro de mon lot ne se lit pas d'un coup d'œil (en dp). */
    private const val LISIBLE = 14f

    /** Un lot demandé s'ouvre avec six fois sa taille autour de lui : assez près pour le lire, assez loin pour le situer. */
    private const val ENTOURAGE = 6f

    fun de(vue: Vue, cadre: Vue): Float = cadre.largeur / vue.largeur

    fun agrandi(vue: Vue, cadre: Vue): Boolean = de(vue, cadre) > 1.01f

    /** La vue, ramenée dans le cadre : le plan ne se perd jamais. */
    private fun contenue(vue: Vue, cadre: Vue): Vue {
        fun borne(debut: Float, place: Float, debutCadre: Float, placeCadre: Float): Float {
            val fin = debutCadre + placeCadre - place
            return if (fin < debutCadre) (debutCadre + fin) / 2 else debut.coerceIn(debutCadre, fin)
        }
        return vue.copy(x = borne(vue.x, vue.largeur, cadre.x, cadre.largeur), y = borne(vue.y, vue.hauteur, cadre.y, cadre.hauteur))
    }

    /** Agrandit de `facteur` autour de `fixe`, qui reste sous les doigts. */
    fun zoomer(vue: Vue, facteur: Float, fixe: PointPlan, cadre: Vue): Vue {
        val zoom = (de(vue, cadre) * facteur).coerceIn(1f, MAX)
        val rapport = cadre.largeur / zoom / vue.largeur
        return contenue(
            Vue(fixe.x - (fixe.x - vue.x) * rapport, fixe.y - (fixe.y - vue.y) * rapport, cadre.largeur / zoom, cadre.hauteur / zoom),
            cadre,
        )
    }

    fun deplacer(vue: Vue, dx: Float, dy: Float, cadre: Vue): Vue = contenue(vue.copy(x = vue.x + dx, y = vue.y + dy), cadre)

    /** L'étage ouvert sur un lot demandé, d'assez près pour le lire. */
    fun surLaZone(cadre: Vue, zone: ZoneDessinee): Vue {
        val cote = max(zone.points.etendue { it.x }, zone.points.etendue { it.y })
        val facteur = min(OUVERTURE_MAX, cadre.largeur / (cote * ENTOURAGE))
        return if (facteur > 1f) zoomer(cadre, facteur, zone.centre, cadre) else cadre
    }

    /** L'étage entier, ou juste assez près de mon lot pour que son nom, haut de `taille` mètres, se lise. */
    fun lisible(cadre: Vue, centre: PointPlan, taille: Float, dpParMetre: Float): Vue {
        val hauteur = taille * dpParMetre
        if (hauteur <= 0f || hauteur >= LISIBLE) return cadre
        return zoomer(cadre, min(OUVERTURE_MAX, LISIBLE / hauteur), centre, cadre)
    }

    /** La longueur ronde de l'échelle, en mètres : un tiers de ce qu'on voit, au plus. */
    fun echelle(vue: Vue): Int = listOf(20, 10, 5, 2).firstOrNull { it <= vue.largeur / 3 } ?: 1

    /** Entre deux vues, pour passer de l'une à l'autre sans saut. */
    fun entre(debut: Vue, fin: Vue, part: Float): Vue {
        fun f(a: Float, b: Float) = a + (b - a) * part
        return Vue(f(debut.x, fin.x), f(debut.y, fin.y), f(debut.largeur, fin.largeur), f(debut.hauteur, fin.hauteur))
    }

    private fun Forme.etendue(axe: (PointPlan) -> Float): Float = if (isEmpty()) 0f else maxOf(axe) - minOf(axe)
}
