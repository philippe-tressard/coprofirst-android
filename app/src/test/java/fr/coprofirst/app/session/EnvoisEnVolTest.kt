// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.repartiteur
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
    private val serveur = MockWebServer().apply {
        dispatcher = repartiteur { methode, _, _ ->
            pendant += "$methode ${nombre()}"
            200 to "{}"
        }
        start()
    }
    private val client = OkHttpClient.Builder().addInterceptor(EnvoisEnVol).build()

    @After
    fun fermer() = serveur.close()

    private fun demander(methode: String) = client.newCall(
        Request.Builder().url(serveur.url("/api/x")).method(methode, if (methode == "GET") null else "{}".toRequestBody()).build(),
    ).execute().close()

    @Test
    fun uneEcritureCompteUneLectureJamais() {
        listOf("GET", "POST", "PATCH", "DELETE").forEach(::demander)
        assertEquals(listOf("GET 0", "POST 1", "PATCH 1", "DELETE 1"), pendant)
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
