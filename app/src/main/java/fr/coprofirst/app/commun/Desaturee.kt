// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

/**
 * L'allure d'une carte effacée, écrite UNE fois : la saturation d'une archive (0,25, comme l'iOS) —
 * la teinte s'efface, pas le texte. Celle d'une affaire archivée (`CarteAffaire`) et d'une carte de
 * bug au fil (`CarteDuFil`, #647).
 */
fun Modifier.desaturee(actif: Boolean): Modifier = if (!actif) this else drawWithCache {
    val peinture = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.25f) }) }
    onDrawWithContent {
        drawIntoCanvas { toile ->
            toile.saveLayer(Rect(Offset.Zero, size), peinture)
            drawContent()
            toile.restore()
        }
    }
}
