// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.TracesDuSite
import kotlin.math.roundToInt

/**
 * Le dessin et ses gestes. Une toile n'a rien à dire au lecteur d'écran : chaque pièce qui porte un lot y pose un élément
 * sans trait, à sa place, qui le nomme et s'active comme un bouton. Le doigt, lui, se lit sur la FORME de la pièce, pas sur
 * la boîte qui l'entoure.
 */
@Composable
internal fun Dessin(
    niveau: NiveauDessine,
    trace: TraceDuNiveau,
    vue: () -> Vue,
    enValeur: Set<Int>,
    eclat: () -> Float,
    changer: (Vue) -> Unit,
    choisir: (ZoneDessinee) -> Unit,
) {
    val couleurs = LocalCouleurs.current
    val pictogrammes = pictogrammesDe(niveau)
    val nommees = niveau.zones.filter { it.lots.isNotEmpty() }
    val nom = stringResource(R.string.plan_du_niveau, niveau.batiment, niveau.libelle)
    val actuel by rememberUpdatedState(choisir)
    val regard by rememberUpdatedState(vue)
    val deplacer by rememberUpdatedState(changer)
    Layout(
        content = {
            nommees.forEach { zone ->
                key(zone.id) {
                    Box(
                        Modifier.testTag(ReperesPlan.zone(zone.id)).semantics {
                            contentDescription = zone.nom
                            role = Role.Button
                            selected = zone.id in enValeur
                            onClick { actuel(zone); true }
                        },
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .testTag(ReperesPlan.dessin(niveau.id))
            .semantics { contentDescription = nom }
            .clipToBounds()
            .gestesDuPlan(niveau.cadre, { regard() }, { deplacer(it) }) { point ->
                // La pièce du dessus, comme on la voit ; un couloir touché ne dit rien.
                niveau.zones.lastOrNull { TexteDuPlan.contient(it.points, point) }?.takeIf { it.lots.isNotEmpty() }?.let { actuel(it) }
            }
            .drawBehind {
                with(trace) { tracer(Cadrage(vue(), size.width, size.height), enValeur, eclat(), couleurs, pictogrammes) }
            },
    ) { mesurables, contraintes ->
        val largeur = contraintes.maxWidth
        val hauteur = contraintes.maxHeight
        val cadrage = Cadrage(vue(), largeur.toFloat(), hauteur.toFloat())
        val places = mesurables.mapIndexed { i, mesurable ->
            val points = nommees[i].points
            val gauche = points.minOf { cadrage.ecranX(it.x) }.roundToInt().coerceIn(0, largeur)
            val droite = points.maxOf { cadrage.ecranX(it.x) }.roundToInt().coerceIn(0, largeur)
            val haut = points.minOf { cadrage.ecranY(it.y) }.roundToInt().coerceIn(0, hauteur)
            val bas = points.maxOf { cadrage.ecranY(it.y) }.roundToInt().coerceIn(0, hauteur)
            Triple(mesurable.measure(Constraints.fixed(droite - gauche, bas - haut)), gauche, haut)
        }
        layout(largeur, hauteur) {
            // Une pièce sortie de la vue n'est plus là, pour le lecteur d'écran non plus.
            places.forEach { (place, x, y) -> if (place.width > 0 && place.height > 0) place.place(x, y) }
        }
    }
}

@Composable
private fun pictogrammesDe(niveau: NiveauDessine): Map<String, Painter> {
    val couleurs = LocalCouleurs.current
    return buildMap {
        niveau.signes.map { it.nature }.distinct().forEach { nature ->
            key(nature) {
                TeintesDuPlan.signe(nature, couleurs)?.let { TracesDuSite.icone(it.icone) }?.let { put(nature, rememberVectorPainter(it)) }
            }
        }
    }
}
