// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.launch

/** Les repères de la porte de la passkey (#638). */
object ReperesPortePasskey {
    const val TITRE = "passkey.titre"
    const val OUVRIR_LE_SITE = "passkey.ouvrirLeSite"
}

/** La page du site où l'administrateur enregistre sa passkey. */
private const val PAGE_DU_SITE = "/auth/passkey-obligatoire"

/**
 * La porte de la PASSKEY À ENREGISTRER (#638, coprofirst#3775 lot 1b) : l'administrateur inscrit
 * après coprofirst v4.17.0 n'a d'autre geste que d'enregistrer sa passkey — le serveur lui refuse
 * tout le reste (403 `passkey_a_enregistrer`). L'app ne la crée pas : la constante publiée
 * `motifPasskeyAEnregistrer` dit que la page web de l'installation l'enregistre, et la page
 * s'ouvre au navigateur. Au retour dans l'app, le compte se relit : le drapeau tombé, la porte se
 * lève. Tirer vers le bas relit aussi.
 * L'iOS a la même porte, sur le même champ et la même page (coprofirst-ios#742).
 */
@Composable
fun PortePasskeyAEnregistrer(session: SessionOuverte, sortie: GestesDeSortie, relire: suspend () -> Boolean) {
    val site = LocalUriHandler.current
    val portee = rememberCoroutineScope()
    // Le site ouvert, le retour au premier plan relit le compte : pas avant, rien n'a changé.
    var siteOuvert by rememberSaveable { mutableStateOf(false) }
    PorteDeResidence(session, sortie, stringResource(R.string.passkey_porte_titre), ReperesPortePasskey.TITRE, relire) { porte ->
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            if (siteOuvert) portee.launch { porte.relireLeCompte() }
        }
        Text(
            stringResource(R.string.passkey_porte_aide),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalCouleurs.current.text,
        )
        Column(verticalArrangement = Arrangement.spacedBy(Mise.proche)) {
            BoutonPlein(R.string.passkey_porte_ouvrir_le_site, Modifier.testTag(ReperesPortePasskey.OUVRIR_LE_SITE)) {
                siteOuvert = true
                site.openUri(session.installation.url.trimEnd('/') + PAGE_DU_SITE)
            }
            Note(stringResource(R.string.passkey_porte_retour))
        }
    }
}
