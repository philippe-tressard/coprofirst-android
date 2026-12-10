// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import fr.coprofirst.app.commun.LangueAppliquee

/**
 * Applique la langue du compte de la résidence ouverte, une fois lue (#470), comme la racine de
 * l'iOS (`.langueAppliquee`) : le choix se garde sur l'appareil, et si la langue appliquée en
 * change, l'activité se recrée — ses ressources se relisent dans la nouvelle langue. Un geste
 * rare (le Profil, ou un compte réglé ailleurs), sans animation.
 */
@Composable
internal fun LangueDuCompte(lue: Boolean, choix: String?) {
    val activite = LocalActivity.current
    LaunchedEffect(lue, choix, activite) {
        if (lue && activite != null && LangueAppliquee.garder(activite, choix)) activite.recreate()
    }
}
