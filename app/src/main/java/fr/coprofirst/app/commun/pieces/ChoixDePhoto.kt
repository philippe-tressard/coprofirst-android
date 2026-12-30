// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.pieces

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.appelerInterruptible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import java.io.File
import java.io.IOException
import java.util.UUID

/** La photo choisie sur l'appareil et pas encore envoyée ; elle survit à une rotation. */
@Stable
class ChoixDePhoto internal constructor(private val choix: MutableState<Uri?>, val ouvrir: () -> Unit) {
    val photo: Uri? get() = choix.value

    fun oublier() {
        choix.value = null
    }
}

/**
 * Le sélecteur de photos du SYSTÈME (#798) : l'app ne reçoit que l'image choisie, sans permission, et ne
 * voit pas les autres. Le fermer sans choisir ne change rien. `sansSelecteur` : l'appareil n'en a aucun.
 */
@Composable
fun rememberChoixDePhoto(sansSelecteur: () -> Unit): ChoixDePhoto {
    val sans by rememberUpdatedState(sansSelecteur)
    val choix = rememberSaveable { mutableStateOf<Uri?>(null) }
    val selecteur = rememberLauncherForActivityResult(PickVisualMedia()) { photo -> if (photo != null) choix.value = photo }
    return remember(choix, selecteur) {
        ChoixDePhoto(choix) {
            try {
                selecteur.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            } catch (_: ActivityNotFoundException) {
                sans()
            }
        }
    }
}

/**
 * L'appareil photo de l'appareil (#814) : la photo s'écrit dans le cache de l'app, jamais dans la galerie, et `prise` la reçoit ;
 * l'écran l'efface une fois lue ([PhotosPrises.effacer]). Le droit `CAMERA` se demande au premier toucher, pas avant. `null` :
 * pas de caméra. `indisponible` : le droit refusé, ou aucune app pour photographier.
 */
@Composable
fun rememberPriseDePhoto(indisponible: () -> Unit, prise: (Uri) -> Unit): (() -> Unit)? {
    val contexte = LocalContext.current
    if (!remember { contexte.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }) return null
    val sans by rememberUpdatedState(indisponible)
    val recevoir by rememberUpdatedState(prise)
    // L'app peut être tuée pendant que l'appareil photo est devant : l'adresse attendue se garde.
    var attendue by rememberSaveable { mutableStateOf<Uri?>(null) }
    val appareil = rememberLauncherForActivityResult(TakePicture()) { faite ->
        val photo = attendue ?: return@rememberLauncherForActivityResult
        attendue = null
        if (faite) recevoir(photo) else PhotosPrises.effacer(contexte, photo)
    }
    val photographier = {
        try {
            val photo = PhotosPrises.nouvelle(contexte)
            attendue = photo
            appareil.launch(photo)
        } catch (_: ActivityNotFoundException) {
            attendue = null
            sans()
        } catch (_: IOException) {
            sans()
        }
    }
    val droit = rememberLauncherForActivityResult(RequestPermission()) { accorde -> if (accorde) photographier() else sans() }
    return {
        if (ContextCompat.checkSelfPermission(contexte, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            photographier()
        } else {
            droit.launch(Manifest.permission.CAMERA)
        }
    }
}

/** Les photos prises, le temps de les lire : dans le dossier des copies, que l'app vide aussi au lancement et à la déconnexion. */
object PhotosPrises {
    private const val PREFIXE = "prise-"

    /** @throws IOException si le cache ne s'écrit pas. */
    internal fun nouvelle(contexte: Context): Uri {
        val dossier = File(contexte.cacheDir, PiecesLocales.DOSSIER)
        if (!dossier.isDirectory && !dossier.mkdirs()) throw IOException("cache illisible")
        return FileProvider.getUriForFile(contexte, contexte.packageName + Ouverture.SUFFIXE_AUTORITE, File(dossier, "$PREFIXE${UUID.randomUUID()}.jpg"))
    }

    /** Efface la photo si c'est l'app qui l'a prise ; une photo de la galerie ne se touche pas. */
    fun effacer(contexte: Context, photo: Uri) {
        val nom = photo.lastPathSegment?.substringAfterLast('/') ?: return
        if (photo.authority == contexte.packageName + Ouverture.SUFFIXE_AUTORITE && nom.startsWith(PREFIXE)) {
            File(File(contexte.cacheDir, PiecesLocales.DOSSIER), nom).delete()
        }
    }
}

/** Le fichier d'un envoi y passe, le temps de partir : le cache de l'app, vidé au lancement (`PiecesLocales`). */
val PASSAGE_DES_PHOTOS: File get() = File(System.getProperty("java.io.tmpdir").orEmpty(), PiecesLocales.DOSSIER)

/** Envoie une photo préparée (`PhotoAEnvoyer`) ; s'arrêter coupe la requête. Le fichier du passage s'efface quoi qu'il arrive. */
suspend fun <T> SessionOuverte.envoyerLaPhoto(jpeg: ByteArray, passage: File = PASSAGE_DES_PHOTOS, envoyer: (String, Call.Factory, File) -> T): T {
    val fichier = withContext(Dispatchers.IO) {
        passage.mkdirs()
        // Un nom neutre : celui de la photo dans l'appareil ne part pas.
        File.createTempFile("photo", ".jpg", passage).apply { writeBytes(jpeg) }
    }
    try {
        return appelerInterruptible { base, client -> envoyer(base, client, fichier) }
    } finally {
        fichier.delete()
    }
}
