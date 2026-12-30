// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.annuaire

import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.pieces.PhotosEnMemoire
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.entree.ServeurDeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** La nouvelle photo d'une personne paraît en fondu SUR l'ancienne (#798), sans passer par un rond vide. */
@RunWith(AndroidJUnit4::class)
class AvatarInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @Test
    fun laNouvellePhotoParaitEnFonduSurLAncienne() = ServeurDeTest().use { serveur ->
        val session = serveur.session(residenceSimulee())
        var photo by mutableStateOf("/uploads/rouge.jpg")
        ecran.setContent {
            val pixels = with(LocalDensity.current) { Mise.avatar.roundToPx() }
            mapOf("/uploads/rouge.jpg" to Color.RED, "/uploads/bleue.jpg" to Color.BLUE).forEach { (chemin, couleur) ->
                val image = createBitmap(64, 64).apply { eraseColor(couleur) }
                PhotosEnMemoire.garder(session, chemin, PhotosEnMemoire.cote(pixels, pixels), image)
            }
            ThemeCoproFirst { Avatar(photo, "CE", session, Modifier.testTag(AVATAR)) }
        }
        ecran.waitForIdle()
        assertEquals("l'ancienne d'abord", Color.RED, centre())
        ecran.mainClock.autoAdvance = false
        photo = "/uploads/bleue.jpg"
        ecran.mainClock.advanceTimeBy(100)
        val milieu = centre()
        val lue = Integer.toHexString(milieu)
        assertTrue("les deux photos se mêlent : $lue", Color.red(milieu) in 40..230 && Color.blue(milieu) in 40..230)
        assertTrue("jamais un rond vide : $lue", Color.green(milieu) < 120)
        ecran.mainClock.advanceTimeBy(400)
        assertEquals(Color.BLUE, centre())
    }

    private fun centre(): Int = ecran.onNodeWithTag(AVATAR).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2].toArgb() }

    private companion object {
        const val AVATAR = "avatar"
    }
}
