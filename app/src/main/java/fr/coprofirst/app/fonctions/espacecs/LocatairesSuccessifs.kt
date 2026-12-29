// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.monlot.ObjetsRanges
import java.time.LocalDate

/**
 * « 👥 Locataires successifs, par lot » (`LocatairesSuccessifs.svelte`, coprofirst#4323, #788), aux Archives des baux de l'Espace
 * CS : une carte par lot, du locataire en place au plus ancien. Celui qui louait sans bail y est aussi. Au conseil seul : un
 * bailleur ne les lit pas. `cle` : ce dont le changement les fait relire.
 */
@Composable
internal fun LocatairesSuccessifs(service: ServiceLocatairesDuLot, cle: Any?) = ObjetsRanges(
    R.string.locataires_successifs, R.string.locataires_successifs_illisibles, ReperesLocataires.SUCCESSIFS, cle, service::successifs, { it.lot },
) { suivis ->
    suivis.locataires.forEach {
        Text(it.nom + Separateur.point + periode(it), style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.text)
    }
}

/** Ce qu'on sait de ses dates. */
@Composable
private fun periode(locataire: LocataireSuivi): String {
    val debut = locataire.depuis?.let { courte(it) }
    val fin = locataire.jusquAu?.let { courte(it) }
    return when {
        locataire.enPlace && debut != null -> stringResource(R.string.masquage_depuis, debut)
        locataire.enPlace -> stringResource(R.string.locataires_en_place)
        debut != null && fin != null -> stringResource(R.string.locataires_du_au, debut, fin)
        fin != null -> stringResource(R.string.locataires_jusqu_au, fin)
        else -> stringResource(R.string.locataires_parti_date_inconnue)
    }
}

private fun courte(jour: LocalDate): String = FormatsDuSite.dateCourte(jour.toString())
