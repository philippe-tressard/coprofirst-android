// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import kotlin.math.roundToInt

/**
 * La rangée de pastilles qui défile de côté (#787), la seule : filtres, onglets, choix. Elle s'efface au bord où il reste
 * des pastilles — sans quoi une pastille finissant au ras de l'écran cachait les suivantes sans le dire —, et pas quand
 * tout tient ni au bout. L'effacement est un masque : il vaut sur tout fond, clair ou sombre, et laisse passer le toucher.
 *
 * La pastille retenue ([retenueDansLaRangee], que `Pastille` pose d'elle-même) revient à l'écran quand elle change, quand la
 * rangée change de largeur et au retour sur la page ; entre-temps, qui fait défiler la rangée la laisse où il veut.
 * Deux retenues dans une rangée (le type et l'état d'un compte) : elle montre la dernière choisie.
 * `marges` : l'espace autour des pastilles, DANS la rangée, pour qu'elle défile jusqu'au bord de l'écran.
 *
 * ⚠️ Divergence déclarée : aux Utilisateurs de l'administration, l'iOS n'a que l'effacement et n'y ramène pas la retenue, pour ne pas
 * pousser le menu du type hors de l'écran ; ici la rangée la ramène partout, et ne bouge que si la retenue n'est pas déjà visible.
 */
@Composable
fun RangeeDefilante(
    modifier: Modifier = Modifier,
    marges: PaddingValues = PaddingValues(0.dp),
    contenu: @Composable RowScope.() -> Unit,
) {
    val defilement = rememberScrollState()
    val suivi = remember { SuiviDeLaRetenue() }
    val densite = LocalDensity.current
    val sens = LocalLayoutDirection.current
    val fondu = with(densite) { FONDU.toPx() }
    val avant = with(densite) { marges.calculateStartPadding(sens).toPx() }
    val apres = with(densite) { marges.calculateEndPadding(sens).toPx() }
    val opaque = LocalCouleurs.current.text

    // Une marge n'est pas une pastille : il n'en reste que passé la sienne.
    fun resteAvant() = defilement.value > avant
    fun resteApres() = defilement.maxValue - defilement.value > apres

    LaunchedEffect(suivi.place, defilement.viewportSize) {
        val (debut, fin) = suivi.place ?: return@LaunchedEffect
        defilement.scrollTo(defilementVers(debut, fin, defilement.value, defilement.viewportSize, fondu.roundToInt()))
    }
    CompositionLocalProvider(LocalSuiviDeLaRetenue provides suivi) {
        Row(
            modifier
                .fillMaxWidth()
                .graphicsLayer {
                    compositingStrategy = if (resteAvant() || resteApres()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                }
                .drawWithContent {
                    drawContent()
                    val bord = Size(fondu, size.height)
                    if (resteAvant()) {
                        drawRect(Brush.horizontalGradient(listOf(opaque.copy(alpha = 0f), opaque), 0f, fondu), Offset.Zero, bord, blendMode = BlendMode.DstIn)
                    }
                    if (resteApres()) {
                        val x = size.width - fondu
                        drawRect(
                            Brush.horizontalGradient(listOf(opaque, opaque.copy(alpha = 0f)), x, size.width), Offset(x, 0f), bord, blendMode = BlendMode.DstIn,
                        )
                    }
                }
                .horizontalScroll(defilement)
                .onPlaced { suivi.rangee = it }
                .padding(marges),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = contenu,
        )
    }
}

/**
 * L'élément retenu d'une [RangeeDefilante], celui qu'elle ramène à l'écran ; ailleurs, rien. `choix` : ce qu'il retient,
 * quand il peut en changer en restant retenu (une pastille déroulante) — un autre choix le ramène de nouveau.
 */
@Composable
fun Modifier.retenueDansLaRangee(retenue: Boolean, choix: Any? = null): Modifier {
    val suivi = LocalSuiviDeLaRetenue.current
    return if (suivi == null || !retenue) {
        this
    } else {
        val rang = remember(suivi, choix) { suivi.rangSuivant() }
        onPlaced { suivi.placer(rang, it) }
    }
}

/** Où est la dernière pastille retenue dans la rangée, défilement non compris : `debut` et `fin`, en pixels. */
private class SuiviDeLaRetenue {
    private var rangs = 0
    private var suivie = 0
    var rangee: LayoutCoordinates? = null
    var place by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    fun rangSuivant() = ++rangs

    fun placer(rang: Int, pastille: LayoutCoordinates) {
        if (rang < suivie) return
        suivie = rang
        val debut = rangee?.takeIf { it.isAttached }?.localPositionOf(pastille, Offset.Zero)?.x?.roundToInt() ?: return
        place = debut to debut + pastille.size.width
    }
}

private val LocalSuiviDeLaRetenue = staticCompositionLocalOf<SuiviDeLaRetenue?> { null }

/**
 * Le défilement qui montre l'élément `debut`..`fin` hors de l'effacement (`marge`) dans une vue de largeur `vue` : l'actuel s'il
 * y est déjà. Plus large que la vue, il se montre par son début. Le défilement borne de lui-même aux deux bouts.
 */
internal fun defilementVers(debut: Int, fin: Int, actuel: Int, vue: Int, marge: Int): Int = when {
    debut - marge < actuel || fin - debut + 2 * marge > vue -> debut - marge
    fin + marge > actuel + vue -> fin + marge - vue
    else -> actuel
}

/** La largeur de l'effacement : elle dépasse l'espace entre deux pastilles, pour se voir même quand la dernière finit au ras du bord. */
private val FONDU = 40.dp
