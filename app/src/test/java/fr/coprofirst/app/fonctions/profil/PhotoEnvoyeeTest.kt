// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.repondre
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.TimeUnit

/** L'envoi de la photo de profil (#798) par le client GÉNÉRÉ : le premier fichier que l'app envoie. */
class PhotoEnvoyeeTest {
    @get:Rule
    val passage = TemporaryFolder()

    private val serveur = MockWebServer().apply { start() }
    private val service: ServiceProfil by lazy {
        val session = SessionOuverte(
            Installation("https://residence.test", "Les Glycines", versionContrat = VERSION_CONTRAT_PLANCHER),
            SessionsParHote(OkHttpClient()),
            Dispatchers.IO,
        ) { _: AdresseInstallation -> serveur.url("/api").toString() }
        ServiceProfilApi(session, passage.root)
    }

    @After
    fun fermer() = serveur.close()

    private fun recue(): RecordedRequest = requireNotNull(serveur.takeRequest(5, TimeUnit.SECONDS)) { "aucune requête reçue" }

    /** Les octets du fichier dans le corps « multipart », entre ses en-têtes et la limite de fin. */
    private fun fichierDe(requete: RecordedRequest): Pair<String, ByteArray> {
        val limite = requireNotNull(requete.headers["Content-Type"]).substringAfter("multipart/form-data; boundary=")
        val corps = requireNotNull(requete.body).toByteArray().toString(Charsets.ISO_8859_1)
        val partie = corps.substringAfter("--$limite\r\n").substringBefore("\r\n--$limite--")
        return partie.substringBefore("\r\n\r\n") to partie.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1)
    }

    private fun rienNeReste() = assertEquals("le fichier de passage est effacé", emptyList<String>(), passage.root.list().orEmpty().toList())

    @Test
    fun laPhotoPartEntiereSousUnNomNeutre() = runBlocking {
        serveur.repondre(200, """{"url": "/uploads/avatars/neuve.jpg"}""")
        assertEquals("/uploads/avatars/neuve.jpg", service.changerPhoto(PHOTO))
        val requete = recue()
        assertEquals("POST /api/uploads/avatar", requete.method + " " + requete.url.encodedPath)
        val (entetes, octets) = fichierDe(requete)
        assertTrue(entetes, Regex("""name="file"; filename="photo\d+\.jpg"""").containsMatchIn(entetes))
        assertTrue(entetes, "Content-Type: image/jpeg" in entetes)
        assertArrayEquals(PHOTO, octets)
        rienNeReste()
    }

    /** La session renouvelée, la même photo repart : son fichier est encore là. */
    @Test
    fun uneSessionExpireeRejoueLaMemePhoto() = runBlocking {
        serveur.repondre(401)
        serveur.repondre(200)
        serveur.repondre(200, """{"url": "/uploads/avatars/neuve.jpg"}""")
        service.changerPhoto(PHOTO)
        assertArrayEquals(PHOTO, fichierDe(recue()).second)
        assertEquals("/api/auth/refresh", recue().url.encodedPath)
        assertArrayEquals(PHOTO, fichierDe(recue()).second)
        rienNeReste()
    }

    @Test
    fun uneReponseSansAdresseFaitRelireLeCompte() = runBlocking {
        serveur.repondre(200, "{}")
        serveur.repondre(200, FixturesProfil.MOI.replace("\"id\": 7,", "\"id\": 7, \"photo_url\": \"/uploads/avatars/relue.jpg\","))
        assertEquals("/uploads/avatars/relue.jpg", service.changerPhoto(PHOTO))
    }

    @Test
    fun unRefusGardeLaPhraseDuServeur() = runBlocking {
        serveur.repondre(400, """{"detail": "Format non accepté"}""")
        val refus = runCatching { service.changerPhoto(PHOTO) }.exceptionOrNull()
        assertEquals("Format non accepté", (refus as? ErreurService.Refus)?.phraseServie)
        rienNeReste()
    }

    /** Le retrait (coprofirst#4351) : une seule requête, sans corps ; la réponse, vide, suffit. */
    @Test
    fun laPhotoSeRetire() = runBlocking {
        serveur.repondre(204, "")
        service.retirerPhoto()
        val requete = recue()
        assertEquals("DELETE /api/uploads/avatar", requete.method + " " + requete.url.encodedPath)
        assertEquals(0, requete.body?.size ?: 0)
    }

    /** Arrêté, l'envoi se coupe tout de suite, ne se rejoue pas, et ne se dit pas « injoignable ». */
    @Test
    fun lArretCoupeLEnvoiSansAttendreNiRejouer() = runBlocking {
        serveur.enqueue(MockResponse.Builder().code(200).body("{}").headersDelay(20, TimeUnit.SECONDS).build())
        var erreur: ErreurService? = null
        val envoi = launch(Dispatchers.Default) {
            try {
                service.changerPhoto(PHOTO)
            } catch (e: ErreurService) {
                erreur = e
            }
        }
        recue()
        val depart = System.nanoTime()
        envoi.cancelAndJoin()
        assertTrue("coupé aussitôt", TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - depart) < 5)
        assertNull(erreur)
        assertNull("aucun rejeu", serveur.takeRequest(300, TimeUnit.MILLISECONDS))
        rienNeReste()
    }

    private companion object {
        /** Tous les octets, retours à la ligne compris : un corps traité comme du texte les abîmerait. */
        val PHOTO = ByteArray(4096) { (it % 256).toByte() }
    }
}
