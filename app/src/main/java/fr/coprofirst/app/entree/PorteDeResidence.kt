// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Actualisable
import fr.coprofirst.app.commun.ConfirmationDeSortie
import fr.coprofirst.app.commun.GesteDeSortie
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.fonctions.profil.CorpsDeFormulaire
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.launch

/** Les repères d'une porte, ceux de l'iOS (`residence.deconnecter`). */
object ReperesPorte {
    const val DECONNECTER = "residence.deconnecter"
    const val PLUS_TARD = "residence.plusTard"
}

/** Ce qu'une porte donne à son contenu : la relecture du compte. La marge, `CorpsDeFormulaire` la tient (#797). */
class InterieurDePorte(val relireLeCompte: suspend () -> Unit)

/**
 * Une PORTE de la résidence ouverte : tant que GET /auth/me sert un drapeau qui la ferme, la
 * résidence n'ouvre que son contenu et la déconnexion, confirmée comme ailleurs. Le mot de passe
 * temporaire (#371) et la passkey à enregistrer (#638) en sont deux ; `relire` relit le compte, et
 * le drapeau tombé lève la porte. Tirer vers le bas relit aussi le compte.
 * `plusTard` : la porte que le serveur ne tient pas (la revue des moyens d'entrer, #758) se remet à la connexion suivante ;
 * « Plus tard » y tient la place de « Se déconnecter », comme au site (`PassageOblige.svelte`, `remettable`).
 * Le titre est dans le contenu (`CorpsDeFormulaire`), comme l'iOS et le site (#413, coprofirst-ios#411) : dans la barre,
 * à côté de « Se déconnecter », il était coupé ; ici il passe à la ligne au plus grand texte.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PorteDeResidence(
    session: SessionOuverte,
    sortie: GestesDeSortie,
    titre: String,
    repereTitre: String,
    relire: suspend () -> Boolean,
    plusTard: (() -> Unit)? = null,
    contenu: @Composable ColumnScope.(InterieurDePorte) -> Unit,
) {
    val couleurs = LocalCouleurs.current
    val portee = rememberCoroutineScope()
    var relecture by remember { mutableStateOf(false) }
    var sortir by remember { mutableStateOf<GesteDeSortie?>(null) }
    val interieur = remember(relire) {
        InterieurDePorte {
            relecture = true
            relire()
            relecture = false
        }
    }
    Scaffold(
        containerColor = couleurs.bg,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    if (plusTard != null) {
                        TextButton(plusTard, Modifier.testTag(ReperesPorte.PLUS_TARD)) { Text(stringResource(R.string.garde_plus_tard)) }
                    } else {
                        TextButton(
                            onClick = { sortir = GesteDeSortie.Deconnecter(session.installation.nom) },
                            modifier = Modifier.testTag(ReperesPorte.DECONNECTER),
                        ) { Text(stringResource(R.string.se_deconnecter)) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = couleurs.bg),
            )
        },
    ) { marges ->
        Actualisable(relecture, { portee.launch { interieur.relireLeCompte() } }, Modifier.padding(marges).fillMaxSize()) {
            CorpsDeFormulaire(titre, repereTitre) { contenu(interieur) }
        }
    }
    ConfirmationDeSortie(sortir, sortie) { sortir = null }
}
