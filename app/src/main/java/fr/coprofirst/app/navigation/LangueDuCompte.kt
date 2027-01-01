// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.coprofirst.app.commun.AvisDuSite
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.session.EnvoisEnVol
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Applique la langue du compte de la résidence ouverte, une fois lue (#470), comme la racine de
 * l'iOS (`.langueAppliquee`) : le choix se garde sur l'appareil, et si la langue appliquée en
 * change, l'activité se recrée — ses ressources se relisent dans la nouvelle langue. Un geste
 * rare (le Profil, ou un compte réglé ailleurs), sans animation. Un envoi parti la retient (`apresLesEnvois`).
 */
@Composable
internal fun LangueDuCompte(lue: Boolean, choix: String?) {
    val activite = LocalActivity.current
    val ecran = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lue, choix, activite) {
        if (!lue || activite == null) return@LaunchedEffect
        // Attendre d'abord : gardé, le choix ne dirait plus que la langue change.
        apresLesEnvois(ecran)
        if (LangueAppliquee.garder(activite, choix)) activite.recreate()
    }
}

/**
 * Revient quand aucun envoi n'attend sa réponse (#823) : aussitôt s'il n'y en a pas ; sinon après la réponse, puis le temps de
 * lire ce qu'elle dit (`AvisDuSite.DUREE_MS`, comme `dispositionTenue`), l'app à l'écran — la langue se change dans les réglages du
 * système, l'app derrière eux. Recréer l'activité annule un envoi parti : ni réponse ni échec dits, et un second appui permis.
 */
internal suspend fun apresLesEnvois(ecran: Lifecycle) {
    while (EnvoisEnVol.nombre.value > 0) {
        EnvoisEnVol.nombre.first { it == 0 }
        ecran.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        // Un autre envoi part pendant la lecture : il attend, lui aussi.
        withTimeoutOrNull(AvisDuSite.DUREE_MS) { EnvoisEnVol.nombre.first { it > 0 } }
    }
}
