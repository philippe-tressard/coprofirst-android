// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.pieces

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Ce qui part d'une photo choisie (#798) : droite, au plus 800 de côté, en JPEG, et sans rien de l'original —
 * par la lecture de l'appareil COMME par celle d'Android 8.
 */
@RunWith(AndroidJUnit4::class)
class PhotoAEnvoyerTest {
    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext

    private fun lectures(photo: Uri, cote: Int = PhotoAEnvoyer.COTE_PROFIL): Map<String, PhotoPrete?> = mapOf(
        "Android 9 et plus" to runBlocking { PhotoAEnvoyer.preparer(contexte.contentResolver, photo, cote) },
        "Android 8" to runBlocking { PhotoAEnvoyer.preparer(contexte.contentResolver, photo, cote, commeAndroid8 = true) },
    )

    private fun envoyees(fichier: File, verifier: (String, PhotoPrete, Bitmap) -> Unit) =
        lectures(PhotoFictive.adresse(fichier)).forEach { (lecture, prete) ->
            assertNotNull(lecture, prete)
            verifier(lecture, prete!!, BitmapFactory.decodeByteArray(prete.jpeg, 0, prete.jpeg.size))
        }

    private fun proche(quoi: String, attendue: Int, lue: Int) = assertTrue(
        "$quoi : ${Integer.toHexString(lue)}",
        listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).all { abs(it(attendue) - it(lue)) < 40 },
    )

    /** Prise de côté : l'orientation est dans les métadonnées, qui disparaissent — la photo doit donc être tournée. */
    @Test
    fun unePhotoDeCotePartDroiteReduiteEtSansSonLieu() {
        val fichier = PhotoFictive.ecrire(contexte, "cote.jpg", 1600, 1200, haut = Color.RED, bas = Color.BLUE)
        ExifInterface(fichier.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "10/1,0/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "10/1,0/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "E")
            setAttribute(ExifInterface.TAG_MODEL, "Appareil fictif")
            saveAttributes()
        }
        assertTrue("l'original porte bien des métadonnées", "Exif" in fichier.readBytes().toString(Charsets.ISO_8859_1))
        envoyees(fichier) { lecture, prete, image ->
            assertEquals(lecture, 600 to 800, image.width to image.height)
            // Tournée d'un quart de tour à droite : le haut (rouge) passe à droite.
            proche("$lecture, à droite", Color.RED, image.getPixel(550, 400))
            proche("$lecture, à gauche", Color.BLUE, image.getPixel(50, 400))
            val octets = prete.jpeg.toString(Charsets.ISO_8859_1)
            listOf("Exif", "Appareil fictif", "xmpmeta").forEach { assertFalse("$lecture : $it", it in octets) }
            assertFalse(lecture, ExifInterface(prete.jpeg.inputStream()).getLatLong(FloatArray(2)))
        }
    }

    @Test
    fun chaqueOrientationSeRedressePareilDesDeuxFacons() {
        for (orientation in ExifInterface.ORIENTATION_NORMAL..ExifInterface.ORIENTATION_ROTATE_270) {
            val fichier = PhotoFictive.ecrire(contexte, "sens.jpg", 400, 300, haut = Color.RED, bas = Color.BLUE)
            ExifInterface(fichier.path).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
            val images = lectures(PhotoFictive.adresse(fichier)).values.map { it!!.image }
            assertEquals("orientation $orientation", images[0].width to images[0].height, images[1].width to images[1].height)
            listOf(0.1f to 0.5f, 0.9f to 0.5f, 0.5f to 0.1f, 0.5f to 0.9f).forEach { (x, y) ->
                val (a, b) = images.map { it.getPixel((x * it.width).toInt(), (y * it.height).toInt()) }
                proche("orientation $orientation, en $x × $y", a, b)
            }
        }
    }

    @Test
    fun unePetitePhotoNeGranditPasEtUneTransparenceDevientBlanche() {
        val fichier = PhotoFictive.ecrire(contexte, "petite.png", 60, 40, haut = Color.TRANSPARENT, bas = Color.TRANSPARENT, Bitmap.CompressFormat.PNG)
        envoyees(fichier) { lecture, _, image ->
            assertEquals(lecture, 60 to 40, image.width to image.height)
            proche(lecture, Color.WHITE, image.getPixel(30, 20))
        }
    }

    /** La photo d'une clé ou d'un matériel (#814) garde de quoi lire une étiquette. */
    @Test
    fun unePieceGardePlusDeDetails() {
        val fichier = PhotoFictive.ecrire(contexte, "piece.jpg", 2400, 1200, haut = Color.RED, bas = Color.BLUE)
        lectures(PhotoFictive.adresse(fichier), PhotoAEnvoyer.COTE_PIECE).forEach { (lecture, prete) ->
            assertEquals(lecture, 1600 to 800, prete!!.image.width to prete.image.height)
        }
    }

    @Test
    fun unFichierQuiNEstPasUneImageNeSeLitPas() {
        val faux = File(contexte.cacheDir, "faux.jpg").apply { writeText("pas une image") }
        val absent = File(contexte.cacheDir, "absent.jpg").apply { delete() }
        listOf(faux, absent).forEach { fichier ->
            lectures(PhotoFictive.adresse(fichier)).forEach { (lecture, prete) -> assertNull("$lecture, ${fichier.name}", prete) }
        }
    }
}
