// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Chargement

/** Les bâtiments vus d'en haut (`PlanResidenceLecture.svelte`, coprofirst#3930) ; une résidence que l'administration n'a pas située ne montre rien. */
@Composable
fun PlanDeResidence(service: ServicePlan, relecture: Int) =
    Chargement(service::residence, cle = relecture, squelette = { Text(stringResource(R.string.plan_de_la_residence)) }) { residence, _ ->
        if (residence != null && residence.cadre.largeur > 0 && residence.cadre.hauteur > 0) DessinDeLaResidence(residence)
    }

@Composable
private fun DessinDeLaResidence(residence: ResidenceDessinee) {
    val couleurs = LocalCouleurs.current
    val style = MaterialTheme.typography.labelLarge
    val mesureur = rememberTextMeasurer()
    val forme = RoundedCornerShape(Mise.rayon)
    val description = stringResource(R.string.plan_contour)
    val parcelles = remember(residence) { residence.parcelles.map { it.enChemin(ferme = true) } }
    val batiments = remember(residence) { residence.batiments.map { it.points.enChemin(ferme = true) } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .clip(forme)
                .background(couleurs.surface)
                .border(1.dp, couleurs.border, forme)
                .padding(12.dp)
                .aspectRatio((residence.cadre.largeur / residence.cadre.hauteur).coerceIn(0.5f, 4f))
                .testTag(ReperesPlan.DESSIN_RESIDENCE)
                .semantics { contentDescription = description },
        ) {
            val cadrage = Cadrage(residence.cadre, size.width, size.height)
            enMetres(cadrage) {
                parcelles.forEach { drawPath(it, couleurs.textMuted, style = Stroke(1.dp.toPx() / cadrage.echelle, pathEffect = pointilles(cadrage.echelle))) }
                batiments.forEach {
                    drawPath(it, couleurs.primaryLight)
                    drawPath(it, couleurs.primary, style = Stroke(1.5.dp.toPx() / cadrage.echelle, join = StrokeJoin.Round))
                }
            }
            residence.batiments.forEach { batiment ->
                val nom = mesureur.measure(batiment.libelle ?: return@forEach, style)
                val centre = Offset(cadrage.ecranX(batiment.centre.x), cadrage.ecranY(batiment.centre.y))
                drawText(nom, couleurs.text, centre - Offset(nom.size.width / 2f, nom.size.height / 2f))
            }
        }
        if (residence.source.isNotBlank()) Text(residence.source, style = MaterialTheme.typography.bodySmall, color = couleurs.textMuted)
    }
}
