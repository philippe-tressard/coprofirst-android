// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

// `android.media.ExifInterface` ne lit ici que l'orientation, sous Android 8 : la bibliothèque AndroidX que lint
// préfère serait une dépendance de plus dans l'app livrée, pour un seul entier.
@file:Suppress("ExifInterface")

package fr.coprofirst.app.commun.pieces

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.roundToInt

/** Une photo prête à partir : `jpeg`, ce qui s'envoie ; `image`, la même, à montrer avant. */
class PhotoPrete(val image: Bitmap, val jpeg: ByteArray)

/**
 * Une photo de l'appareil, préparée avant l'envoi (#798) : redressée, réduite à `coteMax` de côté, sur
 * fond blanc, puis réécrite en JPEG — un fichier NEUF, sans aucune des métadonnées de l'original : ni lieu,
 * ni date, ni appareil. Décodée réduite, jamais en pleine taille ; rien ne s'écrit sur l'appareil.
 */
object PhotoAEnvoyer {
    /** Le plus grand côté d'une photo de profil, en pixels : le double de ce que le serveur garde (400). */
    const val COTE_PROFIL = 800

    /** Celui d'une photo jointe : ce que le serveur garde. */
    const val COTE_PIECE = 1600
    private const val QUALITE = 88

    /**
     * La photo choisie, ou `null` si elle ne se lit pas (format inconnu, fichier abîmé, accès retiré).
     * `commeAndroid8` : la lecture de ses appareils, que les essais jouent sur tout autre.
     */
    suspend fun preparer(contenu: ContentResolver, photo: Uri, coteMax: Int, commeAndroid8: Boolean = false): PhotoPrete? = withContext(Dispatchers.IO) {
        lire {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !commeAndroid8) {
                decoder(contenu, photo, coteMax)
            } else {
                decoderAncien(contenu, photo, coteMax)
            }
        }
    }

    private fun lire(decoder: () -> Bitmap?): PhotoPrete? = try {
        decoder()?.let { image ->
            val sortie = ByteArrayOutputStream()
            if (image.compress(Bitmap.CompressFormat.JPEG, QUALITE, sortie)) PhotoPrete(image, sortie.toByteArray()) else null
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: SecurityException) {
        null
    }

    /** Android 9 et plus : le décodeur du système redresse la photo lui-même, et la lit déjà réduite. */
    @RequiresApi(Build.VERSION_CODES.P)
    private fun decoder(contenu: ContentResolver, photo: Uri, coteMax: Int): Bitmap {
        val lue = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contenu, photo)) { decodeur, info, _ ->
            decodeur.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decodeur.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val echelle = echelle(info.size.width, info.size.height, coteMax)
            decodeur.setTargetSize(cote(info.size.width, echelle), cote(info.size.height, echelle))
        }
        return poser(lue, ExifInterface.ORIENTATION_NORMAL, coteMax)
    }

    /** Android 8 : l'orientation se lit à part, et la photo se redresse en la posant. */
    private fun decoderAncien(contenu: ContentResolver, photo: Uri, coteMax: Int): Bitmap? {
        val bornes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contenu.ouvrir(photo) { BitmapFactory.decodeStream(it, null, bornes) }
        if (bornes.outWidth <= 0 || bornes.outHeight <= 0) return null
        val echelle = echelle(bornes.outWidth, bornes.outHeight, coteMax)
        val options = BitmapFactory.Options().apply {
            inSampleSize = Echantillonnage.facteur(
                bornes.outWidth, bornes.outHeight, cote(bornes.outWidth, echelle), cote(bornes.outHeight, echelle),
            )
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
        val lue = contenu.ouvrir(photo) { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val orientation = contenu.ouvrir(photo) {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        return poser(lue, orientation, coteMax)
    }

    private fun <T> ContentResolver.ouvrir(photo: Uri, lire: (InputStream) -> T): T =
        (openInputStream(photo) ?: throw IOException("photo illisible")).use(lire)

    /** La photo sur un fond blanc (une transparence deviendrait noire en JPEG), à sa taille finale et droite. */
    private fun poser(lue: Bitmap, orientation: Int, coteMax: Int): Bitmap {
        val pivot = Matrix().apply { redresser(orientation) }
        val couchee = orientation in ExifInterface.ORIENTATION_TRANSPOSE..ExifInterface.ORIENTATION_ROTATE_270
        val largeur = if (couchee) lue.height else lue.width
        val hauteur = if (couchee) lue.width else lue.height
        val echelle = echelle(largeur, hauteur, coteMax)
        val droite = createBitmap(cote(largeur, echelle), cote(hauteur, echelle))
        // Autour du centre : retournée, puis réduite, puis ramenée dans son cadre.
        val pose = Matrix().apply {
            setTranslate(-lue.width / 2f, -lue.height / 2f)
            postConcat(pivot)
            postScale(droite.width / largeur.toFloat(), droite.height / hauteur.toFloat())
            postTranslate(droite.width / 2f, droite.height / 2f)
        }
        Canvas(droite).apply {
            drawColor(Color.WHITE)
            drawBitmap(lue, pose, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return droite
    }

    private fun Matrix.redresser(orientation: Int) {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(-90f)
        }
    }

    /** Jamais agrandie. */
    private fun echelle(largeur: Int, hauteur: Int, coteMax: Int): Float = minOf(1f, coteMax / maxOf(largeur, hauteur).toFloat())

    private fun cote(taille: Int, echelle: Float): Int = (taille * echelle).roundToInt().coerceAtLeast(1)
}
