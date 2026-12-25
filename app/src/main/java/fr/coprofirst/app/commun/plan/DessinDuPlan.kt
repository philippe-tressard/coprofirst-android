// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.coprofirst.app.charte.Couleurs
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** L'épaisseur des traits, qui ne suit pas le zoom. */
private object Trait {
    val zone = 1.5.dp
    val mur = 2.5.dp
    val enValeur = 3.5.dp
    val porte = 4.dp
    val porteAllumee = 6.dp
}

/** Le nom d'une zone, prêt à poser : mesuré une fois, à l'échelle du plan. */
private class NomPose(val mesure: TextLayoutResult, val centre: PointPlan, val taille: Float, val debout: Boolean)

/**
 * Un étage prêt à tracer : ses formes et ses noms se calculent une fois, à l'ouverture ; suivre un doigt ne fait que les
 * replacer. `allumees` : les zones en valeur, d'un aplat d'or. `mesLots` : rien d'autre n'a de nom, le mien peut être gros.
 */
internal class TraceDuNiveau(
    private val niveau: NiveauDessine,
    private val mesureur: TextMeasurer,
    dpParMetre: Float,
    private val mesLots: Boolean,
) {
    private val formes = niveau.zones.map { it.points.enChemin(ferme = true) }
    private val contours = niveau.contours.map { it.enChemin(ferme = true) }
    private val seuils = niveau.zones.map { zone -> zone.seuils.map { it.enChemin(ferme = false) } }
    private val tailleDesNoms = TexteDuPlan.tailleMax(TexteDuPlan.Rang.Nom, niveau.cadre, dpParMetre)
    private val tailleDuMien = TexteDuPlan.tailleMax(TexteDuPlan.Rang.MonLot, niveau.cadre, dpParMetre)
    private val noms = niveau.zones.map { zone ->
        zone.libelle.takeIf { it.isNotBlank() }?.let { nom ->
            val taille = tailleDe(zone)
            NomPose(mesurer(nom, FontWeight.SemiBold), zone.centre, taille.taille, taille.debout)
        }
    }
    private val nomsDesEntrees = niveau.entrees.map { mesurer(it.libelle, if (it.aCeNiveau) FontWeight.SemiBold else FontWeight.Normal) }
    private val motsDesSignes = niveau.signes.associate { it.texte to mesurer(it.texte, FontWeight.SemiBold) }

    /** La taille du nom d'une zone, en mètres. */
    fun tailleDe(zone: ZoneDessinee): TailleDuNom =
        TexteDuPlan.taille(zone.points, zone.libelle, zone.centre, if (mesLots && zone.lots.isNotEmpty()) tailleDuMien else tailleDesNoms)

    private fun mesurer(texte: String, graisse: FontWeight) =
        mesureur.measure(texte, TextStyle(fontSize = REFERENCE.sp, fontWeight = graisse), softWrap = false, maxLines = 1, density = Density(1f, 1f))

    /** `eclat` : la force de l'or, qui bat à l'ouverture de « Mes lots ». */
    fun DrawScope.tracer(cadrage: Cadrage, allumees: Set<Int>, eclat: Float, c: Couleurs, pictogrammes: Map<String, Painter>) =
        enMetres(cadrage) {
            fun trait(epaisseur: Dp) = Stroke(epaisseur.toPx() / cadrage.echelle, join = StrokeJoin.Round)
            contours.forEach { drawPath(it, c.text, style = trait(Trait.mur)) }
            niveau.zones.forEachIndexed { i, zone ->
                val allumee = zone.id in allumees
                val teinte = TeintesDuPlan.de(if (allumee) TeintesDuPlan.MON_LOT else zone.teinte, c)
                drawPath(formes[i], teinte.fond, alpha = if (allumee) eclat else 1f)
                drawPath(formes[i], teinte.trait, style = trait(if (zone.teinte == TeintesDuPlan.BOX) Trait.mur else Trait.zone))
                seuils[i].forEach { drawPath(it, c.text, style = trait(Trait.porte)) }
                noms[i]?.let { poser(it, if (allumee || zone.teinte == TeintesDuPlan.MON_LOT) c.surAccent else c.text) }
            }
            // Par-dessus : les voisins, tracés après lui, mangeraient la moitié du contour d'un lot en valeur, et sa porte.
            val enValeur = niveau.zones.indices.filter { niveau.zones[it].id in allumees }
            enValeur.forEach { drawPath(formes[it], c.text, style = trait(if (mesLots) Trait.zone else Trait.enValeur)) }
            tracerSignes(cadrage, c, pictogrammes)
            enValeur.forEach { i -> seuils[i].forEach { drawPath(it, c.danger, style = trait(Trait.porteAllumee)) } }
            niveau.entrees.forEachIndexed { i, entree -> tracerEntree(entree, nomsDesEntrees[i], c) }
        }

    private fun DrawScope.poser(nom: NomPose, couleur: Color) {
        if (nom.taille <= 0f) return
        rotate(if (nom.debout) -90f else 0f, Offset(nom.centre.x, nom.centre.y)) { ecrire(nom.mesure, nom.centre.x, nom.centre.y, nom.taille, couleur) }
    }

    /** Un texte centré en (x, y) — ou qui commence là, `aGauche` —, haut de `taille` mètres. */
    private fun DrawScope.ecrire(mesure: TextLayoutResult, x: Float, y: Float, taille: Float, couleur: Color, aGauche: Boolean = false) {
        val part = taille / REFERENCE
        translate(x - if (aGauche) 0f else mesure.size.width * part / 2, y - mesure.size.height * part / 2) {
            scale(part, part, Offset.Zero) { drawText(mesure, couleur) }
        }
    }

    /** Les signes gardent leur taille à l'écran : approcher sépare deux signes voisins. */
    private fun DrawScope.tracerSignes(cadrage: Cadrage, c: Couleurs, pictogrammes: Map<String, Painter>) {
        val taille = TexteDuPlan.tailleMax(TexteDuPlan.Rang.Nom, cadrage.vue, cadrage.echelle / density)
        TexteDuPlan.ecarter(niveau.signes, taille * 1.1f).forEach { signe ->
            val pictogramme = TeintesDuPlan.signe(signe.nature, c) ?: return@forEach
            val centre = Offset(signe.point.x, signe.point.y)
            val rayon = taille / 2
            val cote = rayon * 1.4f
            drawCircle(pictogramme.fond, rayon, centre)
            drawCircle(c.surPlein, rayon, centre, style = Stroke(Trait.zone.toPx() / cadrage.echelle))
            pictogrammes[signe.nature]?.let { icone ->
                rotate(signe.angle.toFloat(), centre) {
                    translate(centre.x - cote / 2, centre.y - cote / 2) { with(icone) { draw(Size(cote, cote), colorFilter = ColorFilter.tint(c.surPlein)) } }
                }
            }
            // Son mot se lit du côté que la flèche ne montre pas.
            if (signe.texte.isNotBlank()) {
                val ecart = (rayon * 1.3f + taille / 2) * if (signe.angle == 180) -1 else 1
                ecrire(motsDesSignes.getValue(signe.texte), centre.x, centre.y + ecart, taille, pictogramme.fond)
            }
        }
    }

    /** Une flèche, de dehors vers la porte du hall, et son nom à côté ; à un autre étage, petite et grise : elle oriente. */
    private fun DrawScope.tracerEntree(entree: EntreeDessinee, nom: TextLayoutResult, c: Couleurs) {
        val dx = entree.vers.x - entree.depuis.x
        val dy = entree.vers.y - entree.depuis.y
        val longueur = hypot(dx, dy)
        val pointe = if (entree.aCeNiveau) 0.5f else 0.25f
        val tige = if (entree.aCeNiveau) 0.18f else 0.06f
        val debut = if (entree.aCeNiveau) 0f else longueur * 0.35f
        val bout = longueur - 0.1f
        val col = bout - pointe * 1.2f
        val couleur = if (entree.aCeNiveau) c.primary else c.textMuted
        val fleche = listOf(debut to -tige, col to -tige, col to -pointe, bout to 0f, col to pointe, col to tige, debut to tige)
            .map { (x, y) -> PointPlan(x, y) }.enChemin(ferme = true)
        translate(entree.depuis.x, entree.depuis.y) {
            rotate(Math.toDegrees(atan2(dy, dx).toDouble()).toFloat(), Offset.Zero) { drawPath(fleche, couleur) }
        }
        // Le nom reste droit : à droite d'une flèche verticale, au-dessus d'une flèche couchée.
        val verticale = abs(dy) > abs(dx)
        val taille = tailleDesNoms * if (entree.aCeNiveau) 1f else 0.6f
        val x = (entree.depuis.x + entree.vers.x) / 2 + if (verticale) pointe + 0.3f else 0f
        val y = (entree.depuis.y + entree.vers.y) / 2 - if (verticale) 0f else 0.9f
        ecrire(nom, x, y, taille, couleur, aGauche = verticale)
    }

    private companion object {
        /** La taille à laquelle un nom se mesure, avant d'être mis à l'échelle du plan. */
        const val REFERENCE = 48f
    }
}

/** Le trait d'une forme, en mètres. */
internal fun Forme.enChemin(ferme: Boolean): Path = Path().also { chemin ->
    forEachIndexed { i, p -> if (i == 0) chemin.moveTo(p.x, p.y) else chemin.lineTo(p.x, p.y) }
    if (ferme) chemin.close()
}

/** Dessine en mètres, dans le repère du plan. */
internal fun DrawScope.enMetres(cadrage: Cadrage, dessin: DrawScope.() -> Unit) = withTransform({
    translate(cadrage.ecranX(0f), cadrage.ecranY(0f))
    scale(cadrage.echelle, cadrage.echelle, Offset.Zero)
}, dessin)

/** Un trait pointillé, à l'échelle du plan. */
internal fun DrawScope.pointilles(echelle: Float): PathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx() / echelle, 4.dp.toPx() / echelle))
