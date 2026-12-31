// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.pieces

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.MessageErreur

/** Le droit de se servir de l'appareil photo, tel que l'écran le montre ; `demander` le demande, ou passe à la suite s'il est là. */
class DroitDeCamera internal constructor(val accorde: Boolean, val refuse: Boolean, val demander: () -> Unit)

/**
 * Le droit `CAMERA` (#818), que rien ne demande avant `demander` ; `suite` : il est là. Refusé, Android ne repose bientôt plus la
 * question : l'écran le dit et mène aux réglages ([CameraRefusee]). Rendu là-bas, l'écran le voit en revenant.
 */
@Composable
fun rememberDroitDeCamera(suite: () -> Unit = {}): DroitDeCamera {
    val contexte = LocalContext.current
    val ensuite by rememberUpdatedState(suite)
    var accorde by remember { mutableStateOf(contexte.peutFilmer()) }
    var refuse by remember { mutableStateOf(false) }
    val demande = rememberLauncherForActivityResult(RequestPermission()) { oui ->
        accorde = oui
        refuse = !oui
        if (oui) ensuite()
    }
    LifecycleResumeEffect(contexte) {
        if (contexte.peutFilmer()) {
            accorde = true
            refuse = false
        }
        onPauseOrDispose {}
    }
    return DroitDeCamera(accorde, refuse) { if (contexte.peutFilmer()) ensuite() else demande.launch(Manifest.permission.CAMERA) }
}

/** Le droit refusé : ce qu'il faut rendre, et le chemin pour le faire. */
@Composable
fun CameraRefusee(modifier: Modifier = Modifier) {
    val contexte = LocalContext.current
    MessageErreur(stringResource(R.string.camera_refusee, stringResource(R.string.nom_app)), modifier, R.string.reglages_ouvrir) { contexte.reglagesDeLApp() }
}

private fun Context.peutFilmer() = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** La page de l'app dans les réglages de l'appareil, où un droit refusé se rend ; `false` : l'appareil n'en a pas. */
private fun Context.reglagesDeLApp(): Boolean = try {
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    true
} catch (_: ActivityNotFoundException) {
    false
}
