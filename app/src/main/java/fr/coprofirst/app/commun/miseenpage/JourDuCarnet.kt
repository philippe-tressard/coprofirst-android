// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.miseenpage

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Le jour ouvert dans le CARNET (#242) — un pliable déplié en livre — : le Fil y montre une
 * journée par double page (`2026-11-17`, `null` : la plus récente). Fourni par la résidence, qui
 * le garde avec la page (d'une présentation à l'autre) et dans le marque-page ; `null` hors du carnet : le Fil
 * se lit en entier, comme avant.
 */
val LocalJourDuCarnet = staticCompositionLocalOf<MutableState<String?>?> { null }

/**
 * La page ouverte en face du sommaire de « Ma résidence » dans le CARNET (#287) : sa clé
 * (`rubrique.plans`, `onglet.carnet`), `null` : la première. Fournie par la résidence, gardée avec
 * la page et dans le marque-page, par son NOM ; `null` hors du carnet : les onglets, comme avant.
 */
val LocalPageDuCarnet = staticCompositionLocalOf<MutableState<String?>?> { null }
