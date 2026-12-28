// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.formats.FormatsDuSite
import java.time.LocalDate

/**
 * Un dossier en stand-by (coprofirst#4298, #778) : la pastille grise « Stand-by jusqu'au 15 janv. 2027 » du site
 * (`PastillesAffaire.svelte`). Son « ⏸ » est ici une icône, comme le « 📌 » des cartes. Le jour est SERVI (`stand_by_reprise`), et seulement tant qu'il est à
 * venir ; rien hors d'une pause, ni d'une installation qui ne le sert pas.
 */
@Composable
fun PastilleStandBy(reprise: LocalDate?) {
    PastilleTeinte(standByEnClair(reprise) ?: return, "badge-gray", icone = Icons.Filled.Pause)
}

/** Ce que la pastille dit, pour le lecteur d'écran aussi ; `null` hors d'une pause. */
@Composable
fun standByEnClair(reprise: LocalDate?): String? =
    reprise?.let { stringResource(R.string.affaires_stand_by_jusquau, FormatsDuSite.date(it.toString())) }
