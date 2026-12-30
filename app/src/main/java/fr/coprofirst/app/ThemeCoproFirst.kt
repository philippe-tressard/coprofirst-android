// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import fr.coprofirst.app.charte.Couleurs
import fr.coprofirst.app.charte.Palette
import fr.coprofirst.app.charte.Palettes

/** Les couleurs de la charte en cours (clair ou sombre), pour ce que Material ne nomme pas. */
val LocalCouleurs = staticCompositionLocalOf { Palettes.pour(null).clair }

/** Le thème en cours est-il sombre ? Ce qui en dépend hors des couleurs : le logo de la résidence (#137). */
val LocalSombre = staticCompositionLocalOf { false }

/**
 * Le thème de l'app : la palette de CoproFirst, GÉNÉRÉE depuis la charte du site — la
 * charte (`seine`) par défaut, celle de la résidence dès qu'elle est connue, comme
 * l'iOS. Aucune couleur écrite à la main : Material lit les jetons de la palette.
 */
@Composable
fun ThemeCoproFirst(
    palette: Palette = Palettes.pour(null),
    sombre: Boolean = isSystemInDarkTheme(),
    contenu: @Composable () -> Unit,
) {
    val couleurs = if (sombre) palette.sombre else palette.clair
    CompositionLocalProvider(LocalCouleurs provides couleurs, LocalSombre provides sombre) {
        MaterialTheme(colorScheme = schema(couleurs, sombre), content = contenu)
    }
}

/**
 * Les rôles de Material, tirés des jetons de la charte, comme l'iOS les emploie : les
 * liens, la coche, le focus prennent `primary` ; le fond d'un bouton plein,
 * `primaryPlein` — il passe par `BoutonPlein`, et lui seul. TOUS les rôles sont donnés : celui
 * qu'on oublie sort au lilas de Material (`ThemeCoproFirstTest`, #799).
 */
internal fun schema(c: Couleurs, sombre: Boolean): ColorScheme =
    (if (sombre) darkColorScheme() else lightColorScheme()).lesActions(c)
        .lesFondsTeintes(fond = c.primaryLight, encre = c.primary, neutre = c.neutreFond, texte = c.text)
        .lesSurfaces(c)

/** Ce qui se touche, et l'erreur. Ce qui se pose sur `primary` (case cochée…) : le fond de page, lisible dans les deux modes. */
private fun ColorScheme.lesActions(c: Couleurs) = copy(
    primary = c.primary,
    onPrimary = c.bg,
    surfaceTint = c.primary,
    // Le nom de l'onglet ouvert et le contour du focus au clavier : `primary`, comme l'iOS.
    secondary = c.primary,
    onSecondary = c.bg,
    tertiary = c.accentPlein,
    onTertiary = c.surAccent,
    error = c.danger,
    onError = c.surPlein,
    errorContainer = c.dangerFond,
    onErrorContainer = c.danger,
)

/**
 * Les fonds teintés et ce qui s'y lit : le choix fait est `secondaryContainer` (le segment choisi, le repère de
 * l'onglet ouvert). Les rôles « fixes », qu'aucun composant de l'app n'emploie, suivent : aucun n'arrive en lilas.
 */
private fun ColorScheme.lesFondsTeintes(fond: Color, encre: Color, neutre: Color, texte: Color) = copy(
    primaryContainer = fond,
    onPrimaryContainer = encre,
    inversePrimary = fond,
    secondaryContainer = fond,
    onSecondaryContainer = encre,
    tertiaryContainer = neutre,
    onTertiaryContainer = texte,
    primaryFixed = fond,
    primaryFixedDim = fond,
    onPrimaryFixed = encre,
    onPrimaryFixedVariant = encre,
    secondaryFixed = fond,
    secondaryFixedDim = fond,
    onSecondaryFixed = encre,
    onSecondaryFixedVariant = encre,
    tertiaryFixed = neutre,
    tertiaryFixedDim = neutre,
    onTertiaryFixed = texte,
    onTertiaryFixedVariant = texte,
)

/** La page, les cartes qui s'y posent, leurs filets, et le voile d'une feuille. */
private fun ColorScheme.lesSurfaces(c: Couleurs) = copy(
    background = c.bg,
    onBackground = c.text,
    surface = c.bg,
    onSurface = c.text,
    surfaceVariant = c.neutreFond,
    onSurfaceVariant = c.textMuted,
    surfaceBright = c.surface,
    surfaceDim = c.neutreFond,
    surfaceContainerLowest = c.surface,
    surfaceContainerLow = c.surface,
    surfaceContainer = c.surface,
    surfaceContainerHigh = c.surface,
    surfaceContainerHighest = c.neutreFond,
    inverseSurface = c.text,
    inverseOnSurface = c.bg,
    outline = c.borderChamp,
    outlineVariant = c.border,
    scrim = c.voileModale,
)
