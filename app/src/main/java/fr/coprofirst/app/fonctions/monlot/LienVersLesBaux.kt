// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.onglets.OngletsSurLeSite
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.OngletsDuSite

/** Où mène « Tous les baux de la résidence » : Espace CS › Baux, dans l'app ou sur le site (#657). */
object LienVersLesBaux {
    val DESTINATION = Destination.Page("espace-cs", "baux")

    /** La même page sur le site de la résidence, à sa route générée (`/espace-cs/baux`). */
    fun auSite(adresse: String): String? =
        OngletsDuSite.routes[DESTINATION.id]?.get(DESTINATION.onglet)?.let { OngletsSurLeSite.lien(it, adresse) }
}

/**
 * Les baux de la RÉSIDENCE vivent en Espace CS (coprofirst#3918, #656) : qui peut les lire y trouve le chemin
 * d'ici, comme sur le site. L'administrateur seul n'a pas l'Espace CS à son menu : la porte ne l'y mène pas,
 * et le lien ouvre la page du site, qui la lui sert.
 *
 * Divergence déclarée (d'étape, coprofirst-ios#750) : l'iOS ouvre l'Espace CS à son premier onglet, sa porte ne
 * sachant pas encore viser celui des baux.
 */
@Composable
fun LienVersLesBaux(auSite: String?, ouvrir: () -> Boolean) {
    val navigateur = LocalUriHandler.current
    TextButton(
        onClick = { if (!ouvrir()) auSite?.let(navigateur::openUri) },
        modifier = Modifier.heightIn(min = Mise.cible).testTag(ReperesMonLot.VERS_LES_BAUX),
    ) {
        Icon(Icons.AutoMirrored.Outlined.Assignment, contentDescription = null)
        Text(stringResource(R.string.monlot_tous_les_baux), Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
    }
}
