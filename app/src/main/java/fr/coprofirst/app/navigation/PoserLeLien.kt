// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalResources
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.TonAvis

/**
 * L'écran qu'un lien d'application vise ; une page que le compte ne voit pas, l'accueil (l'iOS, #333). Une session gardée s'ouvre
 * avant que le compte ne soit lu : l'écran réservé attend alors ses droits, au lieu de se refuser au conseil (#816).
 *
 * ⚠️ Divergence déclarée : le site et l'iOS reviennent à l'accueil sans rien dire ; ici on dit que l'élément ne s'ouvre pas —
 * l'étiquette d'une clé se scanne aussi par qui n'est pas du conseil.
 */
@Composable
internal fun PoserLeLien(
    lien: Destination?,
    droitsConnus: Boolean,
    parcours: ParcoursResidence,
    avis: AvisDuGeste,
    ouvrir: (Destination) -> Boolean,
    suivi: () -> Unit,
    accueil: () -> Unit,
) {
    val ressources = LocalResources.current
    LaunchedEffect(lien, droitsConnus) {
        val vise = lien ?: return@LaunchedEffect
        parcours.remettreLaQuestion()
        if (!ouvrir(vise)) {
            if (!droitsConnus) return@LaunchedEffect
            accueil()
            if (vise != LienDuSite.FIL) avis.dire(ressources.getString(R.string.erreur_introuvable), TonAvis.Avertissement)
        }
        suivi()
    }
}
