// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Le contraste exigé d'un texte courant (WCAG 2.1 AA). */
const val CONTRASTE_DU_TEXTE = 4.5f

/** Le contraste de deux couleurs OPAQUES, de 1 (identiques) à 21, à la formule des WCAG — pour les tests (JVM et d'interface). */
fun contraste(une: Color, autre: Color): Float {
    val (claire, foncee) = listOf(une.luminance(), autre.luminance()).sortedDescending()
    return (claire + 0.05f) / (foncee + 0.05f)
}
