// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.pieces

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.fonctions.affaires.ReperesAffaires
import fr.coprofirst.app.fonctions.espacecs.ReperesEspaceCS
import fr.coprofirst.app.fonctions.espacecs.ResidenceSimuleeCS
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.EcranResidence
import fr.coprofirst.app.navigation.UneAffaireServie
import fr.coprofirst.app.session.ChiffrementAesGcm
import fr.coprofirst.app.session.LecturesGardees
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsGardeesEnMemoire
import fr.coprofirst.app.session.SessionsParHote
import java.io.ByteArrayOutputStream
import java.io.File
import javax.crypto.spec.SecretKeySpec
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #873 : la page d'où l'on ouvre une photo décide si la consultation hors ligne la garde. Depuis l'Espace CS, non ; depuis un
 * dossier, oui, d'où qu'on l'ait ouvert — ses textes sont gardés, il se relirait sans ses photos. Le même fichier, à la résidence ouverte.
 */
@RunWith(AndroidJUnit4::class)
class PiecesReserveesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val dossier = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "lectures-reservees")
    private val gardees = SessionsGardeesEnMemoire()
    private val lectures = LecturesGardees(dossier, ChiffrementAesGcm { SecretKeySpec(ByteArray(32), "AES") }, gardees::contient)
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = AvecUnePhoto(repartiteur { m, chemin, corps -> servir(m, chemin, corps) }) }
    private val session = residenceSimulee("https://$HOTE", "Les Glycines").let { installation ->
        SessionOuverte(installation, SessionsParHote(serveur.client, gardees, lectures), baseApi = { serveur.serveur.url("/api").toString() })
    }
    private var lien by mutableStateOf<Destination?>(null)
    private val sortie = object : GestesDeSortie {
        override fun deconnecter() = Unit
        override fun oublierTout() = Unit
    }

    private fun servir(methode: String, chemin: String, corps: String): Pair<Int, String> = when {
        chemin == "/api/auth/me" -> 200 to FixturesProfil.MOI
        chemin == "/api/flux" -> 200 to ServeurDeTest.FIL_VIDE
        chemin == "/api/notifications" || DANS_UN_DOSSIER.matches(chemin) -> 200 to "[]"
        chemin == "/api/tickets" -> 200 to "[$AVEC_PHOTO]"
        chemin == "/api/tickets/referentiels" -> 200 to UneAffaireServie.REFERENTIELS
        UN_DOSSIER.matches(chemin) -> 200 to AVEC_PHOTO
        else -> residence.repondre(methode, chemin, corps)
    }

    @After
    fun fermer() {
        serveur.close()
        dossier.deleteRecursively()
        PiecesLocales.effacer(InstrumentationRegistry.getInstrumentation().targetContext)
    }

    private fun ouvrir(premier: Destination) {
        gardees.garder(HOTE, "r1")
        lien = premier
        ecran.setContent { ThemeCoproFirst { EcranResidence(session, sortie, serveur.apparence(), lien) { lien = null } } }
    }

    /** Vue d'abord à l'Espace CS, elle est en mémoire : le dossier la relit quand même, sinon il ne la garderait pas. */
    @Test
    fun laPhotoDeLEspaceCSNeSeGardePasCelleDeMesDossiersSi() {
        ouvrir(Destination.Page("espace-cs", "plan-lots"))
        ecran.toucherTag(ReperesPlan.vue(coupe = true))
        ecran.toucher(hasContentDescription("Sous-sol 1", substring = true))
        voirLaPhoto()
        assertNull("gardée depuis l'Espace CS", lectures.lire(PHOTO, HOTE))

        ecran.runOnUiThread { lien = Destination.Page("mes-demandes") }
        ecran.toucherTag(ReperesAffaires.carte("A-0007"))
        voirLaPhoto()
        assertNotNull("le dossier ne garde pas sa photo", lectures.lire(PHOTO, HOTE))
    }

    @Test
    fun unDossierOuvertDepuisCourrielsGardeSaPhoto() {
        ouvrir(Destination.Page("espace-cs", "courriels"))
        ecran.toucherTag(ReperesEspaceCS.courriel(41))
        ecran.toucherTag(ReperesEspaceCS.courrielAffaire(41))
        voirLaPhoto()
        assertNotNull("le dossier ne garde pas sa photo", lectures.lire(PHOTO, HOTE))
    }

    /** La photo se voit, à sa couleur : elle est lue en entier, donc gardée si elle doit l'être. */
    private fun voirLaPhoto() {
        ecran.amenerTag(ReperesPieces.photo(0))
        ecran.attendreQue("la photo se voit") {
            val image = ecran.onNodeWithTag(ReperesPieces.photo(0)).captureToImage().toPixelMap()
            image[image.width / 2, image.height / 2].let { it.red > 0.9f && it.green < 0.1f }
        }
    }

    private class AvecUnePhoto(private val suite: Dispatcher) : Dispatcher() {
        private val image = ByteArrayOutputStream().also { sortie ->
            Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.compress(Bitmap.CompressFormat.PNG, 100, sortie)
        }.toByteArray()

        override fun dispatch(request: RecordedRequest): MockResponse =
            if (request.url.encodedPath != PHOTO) suite.dispatch(request)
            else MockResponse.Builder().code(200).addHeader("Content-Type", "image/png").body(Buffer().write(image)).build()
    }

    private companion object {
        const val HOTE = "residence.exemple.test"
        const val PHOTO = "/uploads/essai/sous-sol.jpg"
        val UN_DOSSIER = Regex("/api/tickets/\\d+")
        val DANS_UN_DOSSIER = Regex("/api/tickets/\\d+/(evolutions|messages)")
        val AVEC_PHOTO = UneAffaireServie.AFFAIRE.dropLast(1) + """, "photos_urls": ["$PHOTO"]}"""
    }
}
