// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.TracesDuSite
import fr.coprofirst.app.commun.formats.FormatsDuSite
import kotlin.math.min

/** La place laissée autour du dessin, où se lit ce qui l'entoure. */
internal val MARGE_DU_DESSIN = 22.dp

/** Le cadre d'un plan : ce qu'on voit de chaque côté, le dessin au milieu, l'échelle dessous — jamais sur un numéro. */
@Composable
internal fun CadreDuDessin(cotes: CotesDuPlan, vue: Vue, largeur: Dp, hauteur: Dp, dessin: @Composable () -> Unit) {
    val couleurs = LocalCouleurs.current
    val forme = RoundedCornerShape(Mise.rayon)
    Column(Modifier.fillMaxWidth().clip(forme).background(couleurs.surface).border(1.dp, couleurs.border, forme)) {
        Box(Modifier.fillMaxWidth().height(hauteur + MARGE_DU_DESSIN * 2)) {
            Cote(cotes.haut, Modifier.align(Alignment.TopCenter))
            Cote(cotes.bas, Modifier.align(Alignment.BottomCenter))
            Cote(cotes.gauche, Modifier.align(Alignment.CenterStart).debout(-90f))
            Cote(cotes.droite, Modifier.align(Alignment.CenterEnd).debout(90f))
            Box(Modifier.align(Alignment.Center).size(largeur, hauteur)) { dessin() }
        }
        EchelleDuPlan(vue, min(largeur.value / vue.largeur, hauteur.value / vue.hauteur))
    }
}

@Composable
private fun Cote(texte: String, modifier: Modifier) {
    if (texte.isBlank()) return
    Text(texte, modifier.padding(2.dp), style = MaterialTheme.typography.labelSmall, color = LocalCouleurs.current.textMuted, maxLines = 1)
}

/** Un texte écrit de bas en haut (-90) ou de haut en bas (90), qui n'occupe que sa hauteur de ligne en large. */
private fun Modifier.debout(angle: Float): Modifier = layout { mesurable, contraintes ->
    val place = mesurable.measure(Constraints(maxWidth = contraintes.maxHeight, maxHeight = contraintes.maxWidth))
    layout(place.height, place.width) {
        place.place((place.height - place.width) / 2, (place.width - place.height) / 2)
    }
}.graphicsLayer { rotationZ = angle }

/** Un trait d'une longueur ronde, et combien de mètres il fait : il suit le zoom. */
@Composable
private fun EchelleDuPlan(vue: Vue, dpParMetre: Float) {
    val couleurs = LocalCouleurs.current
    val metres = ZoomDuPlan.echelle(vue)
    Row(
        Modifier.padding(start = MARGE_DU_DESSIN, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width((metres * dpParMetre).dp).height(2.dp).background(couleurs.text))
        Text(stringResource(R.string.plan_metres, FormatsDuSite.nombre(metres)), style = MaterialTheme.typography.labelSmall, color = couleurs.text)
    }
}

/** « + », « − » et « Tout voir » : le chemin sans geste, pour qui ne pince pas. */
@Composable
internal fun BoutonsDuZoom(vue: Vue, cadre: Vue, aller: (Vue) -> Unit) {
    val groupe = stringResource(R.string.plan_agrandir_le_plan)
    val zoom = ZoomDuPlan.de(vue, cadre)
    val agrandi = ZoomDuPlan.agrandi(vue, cadre)
    Row(Modifier.semantics { contentDescription = groupe }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoutonDuZoom("+", stringResource(R.string.plan_agrandir), ReperesPlan.AGRANDIR, zoom < ZoomDuPlan.MAX - 0.01f) {
            aller(ZoomDuPlan.zoomer(vue, ZoomDuPlan.PAS, vue.centre, cadre))
        }
        BoutonDuZoom("−", stringResource(R.string.plan_reduire), ReperesPlan.REDUIRE, agrandi) {
            aller(ZoomDuPlan.zoomer(vue, 1 / ZoomDuPlan.PAS, vue.centre, cadre))
        }
        val tout = stringResource(R.string.plan_tout_voir)
        BoutonDuZoom(tout, tout, ReperesPlan.TOUT, agrandi) { aller(cadre) }
    }
}

@Composable
private fun BoutonDuZoom(signe: String, nom: String, repere: String, actif: Boolean, onClick: () -> Unit) =
    OutlinedButton(onClick, Modifier.heightIn(min = Mise.cible).testTag(repere).semantics { contentDescription = nom }, enabled = actif) { Text(signe) }

/** La légende servie : les teintes, puis les signes. */
@Composable
internal fun LegendeDuPlan(niveau: NiveauDessine) {
    val couleurs = LocalCouleurs.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        niveau.legende.forEach { ligne ->
            val teinte = TeintesDuPlan.de(ligne.code, couleurs)
            val mur = ligne.code == TeintesDuPlan.BOX
            val forme = RoundedCornerShape(if (mur) 0.dp else 3.dp)
            LigneDeLegende(ligne.libelle) { Box(Modifier.size(14.dp).background(teinte.fond, forme).border(if (mur) 2.5.dp else 1.5.dp, teinte.trait, forme)) }
        }
        niveau.legendeSignes.forEach { ligne ->
            val signe = TeintesDuPlan.signe(ligne.code, couleurs)
            LigneDeLegende(ligne.libelle) {
                if (signe != null) {
                    Box(Modifier.size(18.dp).background(signe.fond, CircleShape), contentAlignment = Alignment.Center) {
                        TracesDuSite.icone(signe.icone)?.let { Icon(it, contentDescription = null, tint = couleurs.surPlein, modifier = Modifier.size(12.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LigneDeLegende(libelle: String, signe: @Composable () -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        signe()
        Text(libelle, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.text)
    }

/** La hauteur d'une cible tactile, pour un texte qui ouvre quelque chose. */
internal fun Modifier.cibleDeTexte(): Modifier = heightIn(min = Mise.cible).wrapContentHeight(Alignment.CenterVertically)
