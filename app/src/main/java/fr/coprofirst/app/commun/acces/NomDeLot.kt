// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.acces

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat

/** Cette installation nomme un lot par sa porte ou sa place : « Place 50 (lot 490) » (`VersionContrat.NOM_DU_LOT`). */
val Installation.nommeParLaPorte: Boolean get() = sert(VersionContrat.NOM_DU_LOT)

/**
 * Le nom SERVI d'un lot, tel quel. Une installation plus ancienne y met le numéro de l'acte à la place de la porte
 * (« Place 490 ») : l'app dit alors ce qu'est ce numéro, « Place 490 (numéro de lot) », pour que personne ne cherche une
 * place 490 (#692). Le nom ne se refait pas d'après l'identifiant du lot : le serveur en nomme parfois un autre (la place
 * d'une télécommande rattachée à l'appartement), et parfois plusieurs.
 *
 * Divergence déclarée (d'étape, coprofirst-ios#790) : l'iOS affiche encore ce nom sans dire que c'est le numéro de lot.
 */
@Composable
fun nomDeLot(servi: String, parLaPorte: Boolean): String =
    if (parLaPorte) servi else stringResource(R.string.acces_lot_par_son_numero, servi)
