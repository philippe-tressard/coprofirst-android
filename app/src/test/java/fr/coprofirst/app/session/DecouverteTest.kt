// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.app.commun.repondre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

/** La découverte contre un serveur local : ce que l'écran dira pour chaque réponse. */
class DecouverteTest {
    private val serveur = MockWebServer()
    private val adresse = AdresseInstallation.normaliser("residence.exemple.test")!!
    private lateinit var decouverte: Decouverte

    @Before
    fun demarrer() {
        serveur.start()
        // Le client de l'app, pour juger SES réglages (redirections) ; seule la base change.
        decouverte = Decouverte(ClientHttp.partage, Dispatchers.Unconfined) { serveur.url("/api").toString() }
    }

    @After
    fun arreter() = serveur.close()


    private suspend fun echec(): ErreurService = try {
        decouverte.decouvrir(adresse)
        error("découverte acceptée")
    } catch (erreur: ErreurService) {
        erreur
    }

    @Test
    fun residenceReconnue() = runTest {
        serveur.repondre(200, """{"site_nom": "Les Glycines", "version_contrat": "99.0.0"}""")
        val installation = decouverte.decouvrir(adresse)
        assertEquals("Les Glycines", installation.nom)
        assertEquals("/api/config", serveur.takeRequest().url.encodedPath)
    }

    @Test
    fun aucuneResidenceInstallee() = runTest {
        serveur.enqueue(MockResponse.Builder().code(421).build())
        assertSame(ErreurService.HoteInconnu, echec())
    }

    @Test
    fun pageQuiNEstPasLApi() = runTest {
        serveur.repondre(200, "<html>Bienvenue</html>")
        assertSame(ErreurService.PasCoproFirst, echec())
    }

    @Test
    fun redirectionNonSuivie() = runTest {
        serveur.enqueue(MockResponse.Builder().code(302).addHeader("Location", "https://ailleurs.test/api/config").build())
        assertSame(ErreurService.PasCoproFirst, echec())
        assertEquals(1, serveur.requestCount)
    }

    @Test
    fun erreurDuServeur() = runTest {
        serveur.enqueue(MockResponse.Builder().code(500).build())
        assertSame(ErreurService.Inattendue, echec())
    }

    @Test
    fun adresseQuiNeRepondPas() = runTest {
        val base = serveur.url("/api").toString()
        serveur.close()
        val injoignable = Decouverte(OkHttpClient(), Dispatchers.Unconfined) { base }
        val erreur = try {
            injoignable.decouvrir(adresse)
            error("découverte acceptée")
        } catch (e: ErreurService) {
            e
        }
        assertSame(ErreurService.Injoignable, erreur)
    }
}
