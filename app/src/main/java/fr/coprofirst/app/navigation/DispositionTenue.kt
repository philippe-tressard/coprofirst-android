// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import fr.coprofirst.app.commun.AvisDuSite
import fr.coprofirst.app.session.EnvoisEnVol
import kotlinx.coroutines.delay

/**
 * Comment la page et la fiche se partagent l'écran : une fenêtre large, la fiche à côté de sa liste,
 * le carnet d'un pliable. Passer de l'une à l'autre déplace la fiche qu'une liste tient (`FicheOuFeuille`),
 * retire la liste d'à côté ou change la branche du Fil et de « Ma résidence » : leur portée est annulée.
 */
internal data class Disposition(val large: Boolean, val aCote: Boolean, val carnet: Boolean)

/**
 * La disposition à montrer : `voulue`, sauf qu'un envoi parti (`EnvoisEnVol`) retient celle où il est parti
 * (#823) — jusqu'à sa réponse, puis le temps de lire ce qu'elle dit (`AvisDuSite.DUREE_MS`) si la fenêtre a
 * changé entre-temps. Sinon, l'envoi s'annulait avec sa fiche : ni réponse ni échec dits, et un second appui permis.
 * `perdante` : une page est à l'écran, et c'est d'elle que part ce qui se perdrait. La fiche ouverte seule, en tout écran, garde sa
 * place quand la fenêtre change (#817) : elle la suit aussitôt, son envoi avec elle.
 */
@Composable
internal fun dispositionTenue(voulue: Disposition, perdante: Boolean): Disposition {
    val nombre by EnvoisEnVol.nombre.collectAsState()
    val enVol = nombre > 0
    val montree = remember { arrayOf(voulue) }
    var tenue by remember { mutableStateOf(false) }
    val rendue = if (perdante && (enVol || tenue)) montree[0] else voulue
    SideEffect { montree[0] = rendue }
    LaunchedEffect(enVol) {
        if (enVol) {
            tenue = true
        } else if (tenue) {
            if (rendue != voulue) delay(AvisDuSite.DUREE_MS)
            tenue = false
        }
    }
    return rendue
}
