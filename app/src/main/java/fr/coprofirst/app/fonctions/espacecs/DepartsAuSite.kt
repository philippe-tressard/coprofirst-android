// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.onglets.OngletsDuSite
import fr.coprofirst.app.commun.onglets.OngletsSurLeSite
import fr.coprofirst.app.commun.onglets.RenvoiAuSite
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat

/**
 * « Départs » (`DepartsConseil.svelte`, coprofirst#4132, #740), sous la file de « Comptes & accès » : les comptes que plus
 * rien ne rattache à la copropriété. Elle n'appelle aucune route, et se tait tant que l'installation ne ferme aucun compte.
 * Dans l'Espace CS seulement, comme le site : la même file, dans « À traiter » du Paramétrage, ne la porte pas.
 *
 * Divergence déclarée (définitive) : la liste et ses trois gestes restent au site — un geste rare, réservé au conseil (#740).
 */
@Composable
internal fun DepartsAuSite(installation: Installation) {
    if (!installation.sert(VersionContrat.DEPARTS)) return
    Column {
        Intertitre(stringResource(R.string.espacecs_departs), ecartAuDessus = 0.dp)
        Text(
            stringResource(R.string.espacecs_departs_explication),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalCouleurs.current.textMuted,
        )
        RenvoiAuSite(
            stringResource(R.string.espacecs_departs_sur_le_site),
            lien = OngletsDuSite.routes["espace-cs"]?.get("validations")?.let { OngletsSurLeSite.lien(it, installation.url) },
            repere = ReperesEspaceCS.DEPARTS_SITE,
        )
    }
}
