// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** La taille d'un nom posé dans sa zone, en mètres, couché ou debout. */
data class TailleDuNom(val taille: Float, val debout: Boolean)

/** Ce qui s'écrit sur un plan : assez gros pour se lire, jamais hors de sa pièce, jamais l'un sur l'autre. */
object TexteDuPlan {
    /** La taille d'un texte à l'écran (en dp), et la part de la largeur du plan qu'il ne dépasse pas. */
    enum class Rang(val dp: Float, val part: Float) {
        Nom(20f, 1 / 30f),

        /** Le numéro de MON lot : il est seul écrit, il peut être gros. */
        MonLot(40f, 1 / 12f),
    }

    /** Une lettre fait 0,72 de sa hauteur en large ; le nom garde un peu d'air autour de lui. */
    private const val LARGEUR_LETTRE = 0.72f / 0.85f
    private const val HAUTEUR_LIGNE = 1 / 0.6f

    /** Un nom ne passe debout que s'il s'y écrit nettement plus gros. */
    private const val AVANTAGE_DEBOUT = 1.4f

    /** La plus grande taille d'un texte, en mètres : la même à l'œil sur un étage et sur un sous-sol dix fois plus long. */
    fun tailleMax(rang: Rang, vue: Vue, dpParMetre: Float): Float {
        val plafond = vue.largeur * rang.part
        return if (dpParMetre > 0f) min(plafond, rang.dp / dpParMetre) else plafond
    }

    /** La taille à laquelle `texte`, centré en `centre`, tient dans la pièce ; nulle si le centre n'y est pas. */
    fun taille(points: Forme, texte: String, centre: PointPlan, max: Float): TailleDuNom {
        if (!contient(points, centre)) return TailleDuNom(0f, false)
        val large = max(2, texte.length) * LARGEUR_LETTRE / 2
        val haut = HAUTEUR_LIGNE / 2
        val couche = min(max, place(points, centre, large, haut))
        val debout = min(max, place(points, centre, haut, large))
        return if (debout > couche * AVANTAGE_DEBOUT) TailleDuNom(debout, true) else TailleDuNom(couche, false)
    }

    /** Combien de fois une boîte de demi-côtés `lx` et `ly` grandit autour de `centre` avant de toucher un mur. */
    private fun place(points: Forme, centre: PointPlan, lx: Float, ly: Float): Float = points.indices.minOf { i ->
        val a = points[i]
        val b = points[(i + 1) % points.size]
        fun ecart(t: Float) = max(abs(a.x + (b.x - a.x) * t - centre.x) / lx, abs(a.y + (b.y - a.y) * t - centre.y) / ly)
        // Le long d'un mur, l'écart descend puis remonte : on resserre autour de son plus bas.
        var debut = 0f
        var fin = 1f
        repeat(PASSES_DE_MESURE) {
            val tiers = (fin - debut) / 3
            if (ecart(debut + tiers) <= ecart(fin - tiers)) fin -= tiers else debut += tiers
        }
        ecart((debut + fin) / 2)
    }

    /** Ce point est-il dans la forme ? On compte les murs qu'une droite partie de lui traverse. */
    fun contient(points: Forme, p: PointPlan): Boolean = points.indices.count { i ->
        val a = points[i]
        val b = points[(i + 1) % points.size]
        (a.y > p.y) != (b.y > p.y) && p.x < a.x + (p.y - a.y) * (b.x - a.x) / (b.y - a.y)
    } % 2 == 1

    /**
     * Les signes, écartés pour qu'aucune pastille de ce `diametre` n'en couvre une autre : un bac à sable à un mètre de son
     * extincteur disparaissait dessous sur un sous-sol entier. De près, chacun reste où il est posé.
     */
    fun ecarter(signes: List<SigneDessine>, diametre: Float): List<SigneDessine> {
        val places = signes.map { it.point }.toMutableList()
        repeat(PASSES_D_ECART) {
            var bouge = false
            for (i in places.indices) for (j in i + 1..places.lastIndex) {
                val dx = places[j].x - places[i].x
                val dy = places[j].y - places[i].y
                val ecart = hypot(dx, dy)
                if (ecart >= diametre * 0.999f) continue
                // Deux signes au même point s'écartent à l'horizontale.
                val (ux, uy) = if (ecart > 0f) dx / ecart to dy / ecart else 1f to 0f
                val pas = (diametre - ecart) / 2
                places[i] = PointPlan(places[i].x - ux * pas, places[i].y - uy * pas)
                places[j] = PointPlan(places[j].x + ux * pas, places[j].y + uy * pas)
                bouge = true
            }
            if (!bouge) return signes.mapIndexed { i, signe -> signe.copy(point = places[i]) }
        }
        return signes.mapIndexed { i, signe -> signe.copy(point = places[i]) }
    }

    private const val PASSES_DE_MESURE = 30

    /** Écarter une paire peut en rapprocher une autre : quelques passes y suffisent. */
    private const val PASSES_D_ECART = 20
}
