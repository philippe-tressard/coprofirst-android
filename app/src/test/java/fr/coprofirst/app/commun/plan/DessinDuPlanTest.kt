// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import fr.coprofirst.app.commun.texte.Separateur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Le plan des lots (#660) : ce qu'on en voit, ce qu'on y écrit, ce qu'on y touche — des calculs, sans écran. */
class DessinDuPlanTest {
    private val cadre = Vue(0f, 0f, 20f, 12f)
    private fun rectangle(x: Float, y: Float, l: Float, h: Float): Forme = listOf(PointPlan(x, y), PointPlan(x + l, y), PointPlan(x + l, y + h), PointPlan(x, y + h))
    private fun zone(points: Forme, vararg lots: LotDessine, libelle: String = "", id: Int = 1) =
        ZoneDessinee(id, "cave", libelle, PointPlan(points.map { it.x }.average().toFloat(), points.map { it.y }.average().toFloat()), points, lots = lots.toList())

    private fun assertPres(attendu: Float, lu: Float) = assertEquals(attendu, lu, 0.01f)

    @Test
    fun agrandirGardeLePointSousLesDoigts() {
        val fixe = PointPlan(5f, 3f)
        val vue = ZoomDuPlan.zoomer(cadre, 2f, fixe, cadre)
        assertPres(2f, ZoomDuPlan.de(vue, cadre))
        assertPres((fixe.x - cadre.x) / cadre.largeur, (fixe.x - vue.x) / vue.largeur)
        assertPres((fixe.y - cadre.y) / cadre.hauteur, (fixe.y - vue.y) / vue.hauteur)
    }

    @Test
    fun lePlanNeSePerdNiNeSAgranditSansFin() {
        assertEquals(cadre, ZoomDuPlan.zoomer(cadre, 0.2f, cadre.centre, cadre))
        assertPres(ZoomDuPlan.MAX, ZoomDuPlan.de(ZoomDuPlan.zoomer(cadre, 99f, cadre.centre, cadre), cadre))
        val proche = ZoomDuPlan.zoomer(cadre, 2f, cadre.centre, cadre)
        val loin = ZoomDuPlan.deplacer(proche, 500f, -500f, cadre)
        assertPres(10f, loin.x)
        assertPres(0f, loin.y)
        // Entier, il ne se déplace pas : le doigt fait défiler la page.
        assertEquals(cadre, ZoomDuPlan.deplacer(cadre, 3f, 3f, cadre))
        assertFalse(ZoomDuPlan.agrandi(cadre, cadre))
    }

    @Test
    fun lEcranEtLePlanSeRepondent() {
        val cadrage = Cadrage(cadre, 400f, 400f)
        assertPres(20f, cadrage.echelle)
        // 400 × 240 dans 400 × 400 : centré en hauteur.
        assertPres(80f, cadrage.ecranY(0f))
        val point = cadrage.point(cadrage.ecranX(7f), cadrage.ecranY(5f))
        assertPres(7f, point.x)
        assertPres(5f, point.y)
    }

    @Test
    fun unLotDemandeSOuvreDeProcheEtLeMienAssezPourSeLire() {
        val cave = zone(rectangle(1f, 1f, 1f, 1f))
        assertPres(20f / 6f, ZoomDuPlan.de(ZoomDuPlan.surLaZone(cadre, cave), cadre))
        // Une pièce qui remplit l'étage le montre entier.
        assertEquals(cadre, ZoomDuPlan.surLaZone(cadre, zone(rectangle(0f, 0f, 20f, 12f))))
        assertEquals(cadre, ZoomDuPlan.lisible(cadre, cave.centre, taille = 1f, dpParMetre = 15f))
        assertPres(2f, ZoomDuPlan.de(ZoomDuPlan.lisible(cadre, cave.centre, taille = 0.5f, dpParMetre = 14f), cadre))
    }

    @Test
    fun lEchelleEstUneLongueurRonde() {
        assertEquals(5, ZoomDuPlan.echelle(cadre))
        assertEquals(20, ZoomDuPlan.echelle(Vue(0f, 0f, 90f, 40f)))
        assertEquals(1, ZoomDuPlan.echelle(Vue(0f, 0f, 2f, 1f)))
    }

    @Test
    fun unNomTientDansSaPieceEtPasseDeboutSIlYGagne() {
        val large = TexteDuPlan.taille(rectangle(0f, 0f, 8f, 2f), "214", PointPlan(4f, 1f), max = 5f)
        assertFalse(large.debout)
        assertTrue(large.taille in 0.5f..2f)
        assertTrue(TexteDuPlan.taille(rectangle(0f, 0f, 1f, 8f), "214", PointPlan(0.5f, 4f), max = 5f).debout)
        // Le centre servi est hors de la pièce : rien ne s'écrit par-dessus la voisine.
        assertPres(0f, TexteDuPlan.taille(rectangle(0f, 0f, 1f, 1f), "214", PointPlan(3f, 3f), max = 5f).taille)
    }

    @Test
    fun onToucheLaFormeEtPasSaBoite() {
        val enL = listOf(PointPlan(0f, 0f), PointPlan(4f, 0f), PointPlan(4f, 1f), PointPlan(1f, 1f), PointPlan(1f, 4f), PointPlan(0f, 4f))
        assertTrue(TexteDuPlan.contient(enL, PointPlan(0.5f, 3f)))
        assertFalse(TexteDuPlan.contient(enL, PointPlan(3f, 3f)))
    }

    @Test
    fun deuxSignesVoisinsSEcartent() {
        val signes = listOf(PointPlan(5f, 5f), PointPlan(5f, 5f), PointPlan(5.2f, 5f)).map { SigneDessine("extincteur", it, 0, "Extincteur", "") }
        val poses = TexteDuPlan.ecarter(signes, diametre = 1f).map { it.point }
        for (i in poses.indices) for (j in i + 1..poses.lastIndex) {
            assertTrue("$i et $j", hypot(poses[i].x - poses[j].x, poses[i].y - poses[j].y) >= 0.99f)
        }
        val seul = signes.take(1)
        assertEquals(seul, TexteDuPlan.ecarter(seul, 1f))
    }

    private val caves = zone(rectangle(0f, 0f, 8f, 12f), LotDessine(46, "Cave 46", "46"), LotDessine(47, "Cave 47", "47"), libelle = "46" + Separateur.point + "47")
    private val sousSol = NiveauDessine(
        9, null, "Commun", "Sous-sol 1", setOf(46, 47, 52), Vue(0f, 0f, 40f, 12f), listOf(caves),
        portions = listOf(PortionDessinee(1, "Bât. A", cadre, setOf(46, 47)), PortionDessinee(2, "Bât. B", Vue(20f, 0f, 20f, 12f), setOf(52))),
    )

    /** La fiche d'une personne n'écrit pas les lots des autres, même dans la pièce qu'ils partagent. */
    @Test
    fun laFicheDUnePersonneNeNommeQueSesLots() {
        val sienne = sousSol.nommantSeuls(setOf(46)).zones.single()
        assertEquals("46", sienne.libelle)
        assertEquals("Cave 46", sienne.nom)
        assertTrue(sienne.partagee)
        assertEquals(caves.points, sienne.points)
        assertEquals(caves, sousSol.nommantSeuls(setOf(46, 47)).zones.single())
        // Le nom propre d'une pièce n'est pas une liste de numéros : il reste.
        val nommee = sousSol.copy(zones = listOf(caves.copy(libelle = "Réserve")))
        assertEquals("Réserve", nommee.nommantSeuls(setOf(46)).zones.single().libelle)
    }

    @Test
    fun unSousSolCommunSeMontreSurLaPortionDuBatiment() {
        val vue = sousSol.vuesDe(setOf(47)).single()
        assertEquals("Bât. A", vue.batiment)
        assertEquals(cadre, vue.cadre)
        assertEquals(2, sousSol.vuesDe(setOf(47, 52)).map { it.cle }.distinct().size)
        val etage = sousSol.copy(portions = emptyList())
        assertEquals(listOf(etage), etage.vuesDe(setOf(47)))
    }
}
