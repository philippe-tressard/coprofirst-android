// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.masquages

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.ConfirmationDeGeste

/** Les repères du masquage, ceux de l'iOS. */
object ReperesMasquage {
    const val CONFIRMER = "masquage.confirmer"
    const val PROFIL = "profil.masquees"
    fun masque(auteurId: Int) = "masque.$auteurId"
    fun demasquer(auteurId: Int) = "masque.$auteurId.demasquer"
}

/**
 * « Masquer ce que publie… » : la question du site (`confirmerPuis` de `masquer()`), comme
 * l'iOS (`ConfirmationMasquage`) — elle dit ce qui disparaît et où revenir sur ce choix. La
 * boîte paraît tant que `auteur` n'est pas `null` ; « Masquer » la ferme et rend l'auteur à
 * l'écran, qui fait l'envoi, dit l'avis et relit sa liste (le filtre est au serveur).
 */
@Composable
fun ConfirmationMasquage(auteur: AuteurAMasquer?, masquer: (AuteurAMasquer) -> Unit, fermer: () -> Unit) {
    auteur ?: return
    ConfirmationDeGeste(
        stringResource(R.string.masquage_question, auteur.nom),
        stringResource(R.string.masquage_message),
        stringResource(R.string.masquage_confirmer),
        ReperesMasquage.CONFIRMER,
        fermer,
        danger = false,
    ) { masquer(auteur) }
}
