// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.annuaire

import android.graphics.Color
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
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

private const val AVATAR = "avatar"

private fun ComposeContentTestRule.centre(): Int =
    onNodeWithTag(AVATAR).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2].toArgb() }

/** Une photo rouge à l'écran, puis la bleue, déjà lue, la remplace ; rend le centre du rond 100 ms après. */
private fun ComposeContentTestRule.changerDePhoto(): Int = ServeurDeTest().use { serveur ->
    val session = serveur.session(residenceSimulee())
    val photo = mutableStateOf("/uploads/rouge.jpg")
    setContent {
        val pixels = with(LocalDensity.current) { Mise.avatar.roundToPx() }
        mapOf("/uploads/rouge.jpg" to Color.RED, "/uploads/bleue.jpg" to Color.BLUE).forEach { (chemin, couleur) ->
            val image = createBitmap(64, 64).apply { eraseColor(couleur) }
            PhotosEnMemoire.garder(session, chemin, PhotosEnMemoire.cote(pixels, pixels), image)
        }
        ThemeCoproFirst { Avatar(photo.value, "CE", session, Modifier.testTag(AVATAR)) }
    }
    waitForIdle()
    assertEquals("l'ancienne d'abord", Color.RED, centre())
    mainClock.autoAdvance = false
    photo.value = "/uploads/bleue.jpg"
    mainClock.advanceTimeBy(100)
    centre()
}

/** La nouvelle photo d'une personne paraît en fondu SUR l'ancienne (#798), sans passer par un rond vide. */
@RunWith(AndroidJUnit4::class)
class AvatarInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @Test
    fun laNouvellePhotoParaitEnFonduSurLAncienne() {
        val milieu = ecran.changerDePhoto()
        val lue = Integer.toHexString(milieu)
        assertTrue("les deux photos se mêlent : $lue", Color.red(milieu) in 40..230 && Color.blue(milieu) in 40..230)
        assertTrue("jamais un rond vide : $lue", Color.green(milieu) < 120)
        ecran.mainClock.advanceTimeBy(400)
        assertEquals(Color.BLUE, ecran.centre())
    }
}

/** L'appareil coupe les animations (sa durée passe à zéro) : la nouvelle photo est là d'un coup. */
@RunWith(AndroidJUnit4::class)
class AvatarSansAnimationInterfaceTest {
    @get:Rule
    val ecran = createComposeRule(effectContext = object : MotionDurationScale { override val scaleFactor = 0f })

    @Test
    fun laNouvellePhotoRemplaceLAncienneSansFondu() = assertEquals(Color.BLUE, ecran.changerDePhoto())
}
