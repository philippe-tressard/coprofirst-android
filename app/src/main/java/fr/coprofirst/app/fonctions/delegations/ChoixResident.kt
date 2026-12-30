// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.delegations

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.ChoixDansUneListe
import fr.coprofirst.app.commun.MotsDeListe
import fr.coprofirst.app.commun.OptionDeListe

/** Le choix d'une personne de la résidence : son nom et son adresse, « Choisir… » pour défaire le choix. */
@Composable
internal fun ChoixResident(
    libelle: String,
    residents: List<ResidentDelegable>,
    choisi: Int?,
    repere: String,
    choisir: (Int?) -> Unit,
) = ChoixDansUneListe(
    libelle, residents.map { OptionDeListe(it.id, it.choix) }, choisi, repere,
    MotsDeListe(
        vide = stringResource(R.string.delegations_choisir), rechercher = stringResource(R.string.delegations_rechercher),
        aucun = stringResource(R.string.delegations_aucun_resident), ReperesDelegations.RECHERCHE, ReperesDelegations::resident,
    ),
    choisir,
)
