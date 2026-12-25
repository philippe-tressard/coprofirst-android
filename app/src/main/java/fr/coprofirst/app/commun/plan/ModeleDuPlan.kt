// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import fr.coprofirst.app.commun.texte.Separateur

/*
 * Un étage du plan des lots, tel que l'API le sert (coprofirst#3931, #660) : des mètres, prêts à tracer, `y` vers le bas.
 * Deux routes, un seul dessin : `/plan/mes-niveaux` (les étages de MES lots, les autres lots déjà muets) et
 * `/plan/niveaux/{id}` (tout l'étage, au conseil). L'app ne masque rien et ne calcule aucun droit : ce qui n'est pas servi
 * n'est pas dessiné.
 */

/** Un point du dessin, en mètres. */
data class PointPlan(val x: Float, val y: Float)

typealias Forme = List<PointPlan>

/** Un lot d'une zone ; une zone sans lot nommé est une partie commune, ou le lot d'un autre. */
data class LotDessine(val id: Int, val nom: String, val numero: String)

data class ZoneDessinee(
    val id: Int,
    /** Sa couleur, par son code servi (`TeintesDuPlan`). */
    val teinte: String,
    /** Ce qui s'écrit dedans, centré sur `centre` ; vide : rien. */
    val libelle: String,
    val centre: PointPlan,
    val points: Forme,
    /** Les portes : un trait chacune. */
    val seuils: List<Forme> = emptyList(),
    val lots: List<LotDessine> = emptyList(),
    /** La pièce réunit plusieurs lots : l'emplacement exact de chacun n'y figure pas. */
    val partagee: Boolean = false,
) {
    /** Le nom complet de ce qu'on touche : « Cave 12 (lot 214), Cave 13 (lot 215) ». */
    val nom: String get() = lots.joinToString(", ") { it.nom }
}

/** Par où l'on entre dans le bâtiment ; `aCeNiveau` faux : la porte est à un autre étage, la flèche ne fait qu'orienter. */
data class EntreeDessinee(val depuis: PointPlan, val vers: PointPlan, val libelle: String, val aCeNiveau: Boolean)

/** Un extincteur, un bac à sable, une sortie… : sa nature servie, sa direction, et le mot qu'il porte s'il en a un. */
data class SigneDessine(val nature: String, val point: PointPlan, val angle: Int, val libelle: String, val texte: String)

/** Une ligne de la légende servie : le code d'une teinte ou d'un signe, et son libellé. */
data class LigneDeLegende(val code: String, val libelle: String)

/** Ce qu'on voit de chaque côté du dessin (« Parc », « Boulevard ») ; vide : rien n'est écrit. */
data class CotesDuPlan(val haut: String = "", val droite: String = "", val bas: String = "", val gauche: String = "")

/** La part d'un sous-sol commun que dessert un bâtiment. */
data class PortionDessinee(val batimentId: Int, val batiment: String, val cadre: Vue, val lots: Set<Int>)

data class NiveauDessine(
    val id: Int,
    /** `null` : un sous-sol commun à plusieurs bâtiments. */
    val batimentId: Int?,
    val batiment: String,
    val libelle: String,
    val lots: Set<Int>,
    val cadre: Vue,
    val zones: List<ZoneDessinee>,
    val contours: List<Forme> = emptyList(),
    val cotes: CotesDuPlan = CotesDuPlan(),
    val legende: List<LigneDeLegende> = emptyList(),
    val entrees: List<EntreeDessinee> = emptyList(),
    val signes: List<SigneDessine> = emptyList(),
    val legendeSignes: List<LigneDeLegende> = emptyList(),
    val portions: List<PortionDessinee> = emptyList(),
) {
    /** Un niveau se montre une fois par portion : sa clé dit laquelle. */
    val cle: String get() = "$id-${batimentId ?: "commun"}"

    /** « Bât. A · 2e étage ». */
    val lieu: String get() = batiment + Separateur.point + libelle

    fun zoneDe(lots: Set<Int>): ZoneDessinee? = zones.firstOrNull { zone -> zone.lots.any { it.id in lots } }

    /**
     * Ce qui se montre de l'étage pour situer ces lots : un sous-sol commun court sous toute la résidence, une place s'y lit
     * sur la portion de son bâtiment, que l'API sert ; l'étage d'un seul bâtiment se montre tel quel.
     */
    fun vuesDe(lots: Set<Int>): List<NiveauDessine> {
        val siennes = portions.filter { portion -> portion.lots.any { it in lots } }
        if (siennes.isEmpty()) return listOf(this)
        return siennes.map { copy(batimentId = it.batimentId, batiment = it.batiment, cadre = it.cadre, lots = it.lots) }
    }

    /**
     * La fiche d'une personne ne nomme que ses lots (coprofirst#4022) : une pièce de cinq caves, dont une seule est à elle,
     * portait les cinq numéros. La forme reste entière, puisque c'est ce qui est dessiné, et `partagee` le dit. Le nom propre
     * d'une zone (un balcon) ne change pas. Sur les étages de MES lots, l'API l'a déjà fait.
     */
    fun nommantSeuls(lots: Set<Int>): NiveauDessine = copy(
        zones = zones.map { zone ->
            val siens = zone.lots.filter { it.id in lots }
            if (siens.isEmpty() || siens.size == zone.lots.size) return@map zone
            val numeros = zone.lots.map { it.numero }
            val enNumeros = zone.libelle.split(Separateur.point.trim()).all { it.trim() in numeros }
            zone.copy(lots = siens, partagee = true, libelle = if (enNumeros) siens.joinToString(Separateur.point) { it.numero } else zone.libelle)
        },
    )
}

/** Un étage dessiné, offert au choix du conseil : ce qu'il est et les lots qu'il porte, sans son dessin. */
data class NiveauOffert(val id: Int, val batimentId: Int?, val batiment: String, val etage: Int, val libelle: String, val lots: Set<Int>)
