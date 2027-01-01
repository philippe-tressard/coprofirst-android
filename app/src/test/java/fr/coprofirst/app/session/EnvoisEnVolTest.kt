// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.routes.ConfigApi
import fr.coprofirst.api.routes.NotificationsApi
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.repartiteur
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** #823 : ce qui compte pour un envoi parti — toute écriture du client HTTP, et la préparation d'un `Envoi` — et le compte rendu quoi qu'il arrive. */
@OptIn(ExperimentalCoroutinesApi::class)
class EnvoisEnVolTest {
    /** Le compte avant l'essai : il est commun à toute l'app. */
    private val avant = EnvoisEnVol.nombre.value
    private fun nombre() = EnvoisEnVol.nombre.value - avant

    private val pendant: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** La session a expiré : la requête suivante est refusée, celles d'après passent. */
    @Volatile
    private var expiree = false
    private val serveur = MockWebServer().apply {
        dispatcher = repartiteur { methode, _, _ ->
            pendant += "$methode ${nombre()}"
            (if (expiree) 401 else 200).also { expiree = false } to "{}"
        }
        start()
    }
    private val client = OkHttpClient.Builder().addInterceptor(EnvoisEnVol).build()

    @After
    fun fermer() = serveur.close()

    private fun demander(methode: String, chemin: String = "/x") = client.newCall(
        Request.Builder().url(serveur.url("/api$chemin")).method(methode, if (methode == "GET") null else "{}".toRequestBody()).build(),
    ).execute().close()

    @Test
    fun uneEcritureCompteUneLectureJamais() {
        listOf("GET", "POST", "PATCH", "DELETE").forEach { demander(it) }
        assertEquals(listOf("GET 0", "POST 1", "PATCH 1", "DELETE 1"), pendant)
        assertEquals(0, nombre())
    }

    /** Ce que l'app envoie sans qu'on le demande ne retient personne ; ce qui s'écrit à côté, si. */
    @Test
    fun uneRequeteAutomatiqueNeCompteJamais() {
        listOf(
            "/telemetry/collect", "/auth/refresh", "/appareils", "/appareils/a1b2/jeton-lecture", "/montres", "/montres/3/renouveler",
            "/perimetres/libelle", "/lectures/apercu", "/noms/affiche",
        ).forEach { demander("POST", it) }
        demander("PATCH", "/notifications/3/lue")
        assertEquals(List(9) { "POST 0" } + "PATCH 0", pendant)
        pendant.clear()
        demander("DELETE", "/montres/3")
        demander("POST", "/annonces")
        assertEquals(listOf("DELETE 1", "POST 1"), pendant)
    }

    /** Une écriture dont la session expire compte encore pendant le renouvellement, et jusqu'à sa vraie réponse ; une lecture, non. */
    @Test
    fun uneEcritureCompteJusquAuBoutDuRenouvellement() = runTest {
        val session = SessionOuverte(
            Installation("https://residence.exemple.test", "Les Glycines"), SessionsParHote(OkHttpClient()), Dispatchers.Unconfined,
        ) { serveur.url("/api").toString() }
        expiree = true
        session.appeler { base, client -> NotificationsApi(base, client).deleteNotificationsNotifId(3) }
        // Le rejeu compte aussi pour lui-même : ce qui importe est de ne jamais retomber à 0.
        assertEquals(listOf("DELETE 1", "POST 1", "DELETE 2"), pendant)
        pendant.clear()
        expiree = true
        session.appeler { base, client -> ConfigApi(base, client).getConfig() }
        assertEquals(listOf("GET 0", "POST 0", "GET 0"), pendant)
        assertEquals(0, nombre())
    }

    @Test
    fun uneCoupureRendLeCompte() {
        serveur.close()
        assertThrows(IOException::class.java) { demander("POST") }
        assertEquals(0, nombre())
    }

    @Test
    fun unEnvoiCompteDesSaPreparationEtMemeAnnule() {
        val portee = TestScope(UnconfinedTestDispatcher())
        Envoi(portee).lancer { CompletableDeferred<Unit>().await() }
        assertEquals(1, nombre())
        portee.cancel()
        assertEquals(0, nombre())
        Envoi(portee).lancer { }
        assertEquals("parti d'un écran déjà quitté", 0, nombre())
    }
}
