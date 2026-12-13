// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.routes.AuthApi
import fr.coprofirst.api.routes.ConfigApi
import fr.coprofirst.app.commun.repondre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** LA porte des requêtes d'une résidence ouverte : ses cookies, ses erreurs dites. */
class SessionOuverteTest {
    private val serveur = MockWebServer().apply { start() }
    private val sessions = SessionsParHote(OkHttpClient())
    private val base = { _: AdresseInstallation -> serveur.url("/api").toString() }
    private val residence = Installation("https://residence.exemple.test", "Les Glycines")
    private val session = SessionOuverte(residence, sessions, Dispatchers.Unconfined, base)

    @After
    fun arreter() = serveur.close()


    private suspend fun echec(): ErreurService = try {
        session.appeler { b, c -> ConfigApi(b, c).getConfig() }
        error("acceptée")
    } catch (e: ErreurService) {
        e
    }

    @Test
    fun lesRequetesPortentLaSessionDeLHote() = runTest {
        serveur.repondre(200, "{}", "Set-Cookie" to "access_token=jeton; Path=/; HttpOnly")
        Connexion(sessions, Dispatchers.Unconfined, base).connecter(residence, "a@exemple.test", "x")
        serveur.takeRequest()
        serveur.repondre(200, """{"site_nom": "Les Glycines"}""")
        assertEquals("Les Glycines", session.appeler { b, c -> ConfigApi(b, c).getConfig() }["site_nom"])
        assertEquals("access_token=jeton", serveur.takeRequest().headers["Cookie"])
    }

    @Test
    fun chaqueEchecADitSaPhrase() = runTest {
        serveur.repondre(401)
        serveur.repondre(401) // POST /auth/refresh refusé : la session est bien expirée (#13)
        assertEquals(ErreurService.SessionExpiree, echec())
        serveur.repondre(404)
        assertEquals(ErreurService.Introuvable, echec())
        serveur.repondre(403, """{"detail": "Réservé au conseil syndical."}""")
        assertEquals(ErreurService.Refus("Réservé au conseil syndical.", 403), echec())
        serveur.repondre(422, """{"detail": [{"loc": ["body"], "msg": "x"}]}""")
        assertEquals(ErreurService.Inattendue, echec())
        serveur.repondre(500)
        assertEquals(ErreurService.Inattendue, echec())
    }

    @Test
    fun uneReponseRecueIllisibleNEstPasUnHoteEtranger() = runTest {
        serveur.repondre(200, "<html>")
        assertEquals(ErreurService.Inattendue, try {
            session.appeler { b, c -> AuthApi(b, c).getAuthMe() }
            error("acceptée")
        } catch (e: ErreurService) {
            e
        })
    }
}
