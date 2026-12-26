// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.app.commun.repondre
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnexionTest {
    private val serveur = MockWebServer().apply { start() }
    private val sessions = SessionsParHote(OkHttpClient())
    private val connexion = Connexion(sessions, Dispatchers.Unconfined, { serveur.url("/api").toString() }) { null }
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

    /** Le défi tel que le serveur le sert (options WebAuthn), et la réponse d'un appareil, inventés. */
    private val defi = """{"challenge":"ZGVmaQ","rpId":"residence.exemple.test","allowCredentials":[],"userVerification":"required","timeout":60000}"""
    private val reponse = """{"id":"cGs","rawId":"cGs","type":"public-key","response":{"clientDataJSON":"Y2Q","authenticatorData":"YWQ","signature":"c2k"}}"""

    /** #638 : le défi, l'appareil le signe, la preuve ouvre la session — en cookies de l'hôte, comme le mot de passe. */
    @Test
    fun laPasskeyOuvreLaSessionCommeLeSite() = runTest {
        serveur.repondre(200, defi)
        serveur.repondre(200, FixturesProfil.MOI, "Set-Cookie" to "access_token=jeton; Path=/; HttpOnly")
        var presentees = ""
        assertTrue(connexion.connecterParPasskey(residence) { options -> presentees = options; reponse })
        assertEquals("le défi passe tel quel à l'appareil", "ZGVmaQ", Json.parseToJsonElement(presentees).jsonObject["challenge"]?.jsonPrimitive?.content)
        val demande = serveur.takeRequest()
        assertEquals("/api/auth/passkeys/connexion/defi", demande.url.encodedPath)
        assertEquals("POST", demande.method)
        val preuve = serveur.takeRequest()
        assertEquals("/api/auth/passkeys/connexion", preuve.url.encodedPath)
        assertEquals(Json.parseToJsonElement("""{"reponse":$reponse}"""), Json.parseToJsonElement(preuve.body!!.utf8()))
        assertEquals("jeton", sessions.cookie(residence.adresse!!, "access_token"))
    }

    @Test
    fun renoncerSurLAppareilNOuvreRienEtNeDitRien() = runTest {
        serveur.repondre(200, defi)
        assertFalse(connexion.connecterParPasskey(residence) { null })
        assertEquals(1, serveur.requestCount)
        assertNull(sessions.cookie(residence.adresse!!, "access_token"))
    }

    /** Les refus du serveur (passkey non reconnue, indisponible ici) disent leur phrase ; 429, trop d'essais. */
    @Test
    fun lesRefusDeLaPasskeyDisentLaPhraseServie() = runTest {
        serveur.repondre(200, defi)
        serveur.repondre(400, """{"detail":"Phrase servie du refus."}""")
        assertEquals(ErreurService.Refus("Phrase servie du refus.", 400), echecPasskey())
        serveur.repondre(409, """{"detail":"Phrase servie de l'indisponibilité."}""")
        assertEquals(ErreurService.Refus("Phrase servie de l'indisponibilité.", 409), echecPasskey())
        serveur.repondre(429)
        assertSame(ErreurService.TropDEssais, echecPasskey())
        // L'appareil qui n'en a aucune : son erreur passe telle quelle.
        serveur.repondre(200, defi)
        assertSame(ErreurService.AucunePasskey, echecPasskey { throw ErreurService.AucunePasskey })
        // Une réponse de l'appareil illisible ne part pas.
        serveur.repondre(200, defi)
        assertSame(ErreurService.PasskeyImpossible, echecPasskey { "pas du JSON" })
    }

    /** Comme l'iOS : un défi d'un autre domaine que l'hôte appelé ne se signe pas — rien ne part, l'appareil n'est pas sollicité. */
    @Test
    fun unDefiDUnAutreDomaineNeSeSignePas() = runTest {
        var sollicite = false
        val appareil = Authentificateur { sollicite = true; reponse }
        serveur.repondre(200, defi.replace("residence.exemple.test", "autre.exemple.test"))
        assertSame(ErreurService.PasskeyImpossible, echecPasskey(appareil))
        serveur.repondre(200, """{"challenge":"ZGVmaQ"}""")
        assertSame("sans domaine non plus", ErreurService.PasskeyImpossible, echecPasskey(appareil))
        assertFalse(sollicite)
        assertEquals(2, serveur.requestCount)
        // La casse ne compte pas.
        serveur.repondre(200, defi.replace("residence.exemple.test", "Residence.Exemple.Test"))
        serveur.repondre(200, FixturesProfil.MOI)
        assertTrue(connexion.connecterParPasskey(residence, appareil))
    }

    private suspend fun echecPasskey(appareil: Authentificateur = Authentificateur { reponse }): ErreurService = try {
        connexion.connecterParPasskey(residence, appareil)
        error("connexion acceptée")
    } catch (erreur: ErreurService) {
        erreur
    }

    private suspend fun echecDuCode(): ErreurService = try {
        connexion.ouvrirParCode(residence, "code-remis", "v".repeat(43))
        error("connexion acceptée")
    } catch (erreur: ErreurService) {
        erreur
    }

    /** #698 : le code du navigateur et le secret de l'app ouvrent la session du mot de passe, en cookies de l'hôte. */
    @Test
    fun leCodeDuNavigateurOuvreLaSession() = runTest {
        serveur.repondre(200, FixturesProfil.MOI, "Set-Cookie" to "access_token=jeton; Path=/; HttpOnly")
        connexion.ouvrirParCode(residence, "code-remis", "v".repeat(43))
        val envoi = serveur.takeRequest()
        assertEquals("/api/auth/app/session", envoi.url.encodedPath)
        assertEquals("""{"code":"code-remis","code_verifier":"${"v".repeat(43)}"}""", envoi.body?.utf8())
        assertEquals("jeton", sessions.cookie(residence.adresse!!, "access_token"))
        serveur.repondre(401, """{"detail":"Phrase servie de l'expiration."}""")
        assertEquals(ErreurService.Refus("Phrase servie de l'expiration.", 401), echecDuCode())
    }

    /** #698 : présenté deux fois, le code fermerait la session neuve — rien ne le renvoie, OkHttp compris. */
    @Test
    fun leCodeNePartQuUneFois() = runTest {
        // Une connexion déjà ouverte vers l'hôte : c'est sur elle qu'OkHttp renvoie seul.
        serveur.repondre(200)
        connexion.connecter(residence, "a@exemple.test", "secret")
        serveur.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build())
        assertSame(ErreurService.Injoignable, echecDuCode())
        assertEquals("connexion coupée après l'envoi", 2, serveur.requestCount)
        for ((statut, entete) in listOf(503 to ("Retry-After" to "0"), 408 to ("Connection" to "close"), 421 to ("X-Essai" to "1"))) {
            val avant = serveur.requestCount
            serveur.repondre(statut, "{}", entete)
            echecDuCode()
            assertEquals("HTTP $statut", avant + 1, serveur.requestCount)
        }
    }
}
