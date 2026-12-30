// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.pieces

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import java.io.File

/** Des photos dessinées pour les essais (#798) : deux couleurs, jamais un visage. */
object PhotoFictive {
    /** La moitié haute `haut`, la basse `bas`, dans un fichier du cache de l'app. */
    fun ecrire(
        contexte: Context,
        nom: String,
        largeur: Int,
        hauteur: Int,
        haut: Int = Color.BLUE,
        bas: Int = haut,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG,
    ): File {
        val image = Bitmap.createBitmap(largeur, hauteur, Bitmap.Config.ARGB_8888)
        val dessin = Canvas(image)
        dessin.drawColor(bas)
        dessin.drawRect(0f, 0f, largeur.toFloat(), hauteur / 2f, Paint().apply { color = haut })
        return File(contexte.cacheDir, nom).also { fichier -> fichier.outputStream().use { image.compress(format, 95, it) } }
    }

    fun adresse(fichier: File): Uri = Uri.fromFile(fichier)
}
