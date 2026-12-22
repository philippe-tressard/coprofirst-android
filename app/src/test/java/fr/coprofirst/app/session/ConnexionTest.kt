// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.app.commun.repondre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ConnexionTest {
    private val serveur = MockWebServer().apply { start() }
    private val sessions = SessionsParHote(OkHttpClient())
    private val connexion = Connexion(sessions, Dispatchers.Unconfined) { serveur.url("/api").toString() }
    private val residence = Installation("https://residence.exemple.test", "Les Glycines")

    @After
    fun arreter() = serveur.close()


    private suspend fun echec(): ErreurService = try {
        connexion.connecter(residence, "a@exemple.test", "secret")
        error("connexion acceptée")
    } catch (erreur: ErreurService) {
        erreur
    }

    @Test
    fun laSessionVitEnCookiesDeLHoteEtSOublieALaDeconnexion() = runTest {
        serveur.repondre(200, "{}", "Set-Cookie" to "access_token=jeton; Path=/; HttpOnly")
        connexion.connecter(residence, " a@exemple.test ", "secret")
        val envoi = serveur.takeRequest()
        assertEquals("/api/auth/login", envoi.url.encodedPath)
        assertEquals("""{"email":"a@exemple.test","password":"secret"}""", envoi.body?.utf8())
        assertEquals("jeton", sessions.cookie(residence.adresse!!, "access_token"))
        // Une autre résidence n'a pas les cookies de la première.
        assertNull(sessions.cookie(AdresseInstallation.normaliser("autre.exemple.test")!!, "access_token"))
        serveur.repondre(200)
        connexion.deconnecter(residence)
        assertEquals("access_token=jeton", serveur.takeRequest().headers["Cookie"])
        assertNull(sessions.cookie(residence.adresse!!, "access_token"))
    }

    @Test
    fun identifiantsRefusesEtTropDEssais() = runTest {
        serveur.repondre(422)
        assertSame(ErreurService.IdentifiantsRefuses, echec())
        serveur.repondre(401)
        assertSame(ErreurService.IdentifiantsRefuses, echec())
        serveur.repondre(429)
        assertSame(ErreurService.TropDEssais, echec())
        serveur.repondre(500)
        assertSame(ErreurService.Inattendue, echec())
    }

    /** #638 : un 403 suit un mot de passe reconnu — sa phrase servie se dit, telle quelle. */
    @Test
    fun unRefusApresLeMotDePasseDitLaPhraseServie() = runTest {
        serveur.repondre(403, """{"detail":"Phrase servie du refus."}""")
        assertEquals(ErreurService.Refus("Phrase servie du refus.", 403), echec())
        // Sans phrase lisible : le refus d'avant.
        serveur.repondre(403)
        assertSame(ErreurService.IdentifiantsRefuses, echec())
    }
}
