// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.montre.audience

import fr.coprofirst.api.infrastructure.ApiClient
import fr.coprofirst.api.modeles.LotAudience
import fr.coprofirst.app.session.audience.AppareilAudience
import fr.coprofirst.montre.liaison.CoffreLiaison
import fr.coprofirst.montre.liaison.LiaisonGardee
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * #434 (coprofirst#3195) : la cloche vue part à `POST /telemetry/collect` avec la classe
 * `montre`, le canal `android` et le jeton de montre en porteur — et rien ne part tant que le
 * téléphone ne l'a pas permis.
 */
class VuesDeLaMontreTest {
    private val serveur = MockWebServer().apply { start() }
    private val echeance = Instant.now().plusSeconds(3600)

    // L'envoi de l'app, vers le serveur de test au lieu de l'adresse de la résidence.
    private val envoi: suspend (String, String, LotAudience) -> Unit = { _, jeton, lot ->
        TelemetrieParJeton(serveur.url("/api").toString(), jeton).envoyer(lot)
    }

    private class Coffre(var gardee: LiaisonGardee?) : CoffreLiaison {
        var effacee = false
        override fun lire() = gardee
        override fun garder(liaison: LiaisonGardee) { gardee = liaison }
        override fun effacer() { effacee = true; gardee = null }
    }

    private fun liaison(mesure: Boolean = true, expire: Instant = echeance) =
        LiaisonGardee("https://residence.exemple.test", "Les Tilleuls", "jeton-de-montre", expire, mesure)

    private fun vues(coffre: CoffreLiaison, actif: Boolean = true) =
        VuesDeLaMontre(coffre, { AppareilAudience.MONTRE }, envoi, actif)

    @After
    fun arreter() = serveur.close()

    @Test
    fun laClocheVuePartAvecLaClasseMontreEtLeJetonEnPorteur() = runTest {
        serveur.enqueue(MockResponse.Builder().code(204).build())
        vues(Coffre(liaison())).noter(VuesDeLaMontre.CLOCHE)
        val requete = serveur.takeRequest()
        assertEquals("POST /api/telemetry/collect", "${requete.method} ${requete.url.encodedPath}")
        assertEquals("Bearer jeton-de-montre", requete.headers["Authorization"])
        val corps = Json.parseToJsonElement(requete.body!!.utf8()).jsonObject
        assertEquals(setOf("events", "canal", "appareil"), corps.keys)
        assertEquals("android", corps["canal"]!!.jsonPrimitive.content)
        assertEquals("montre", corps["appareil"]!!.jsonPrimitive.content)
        val evenement = corps["events"]!!.jsonArray.single() as JsonObject
        assertEquals(mapOf("page" to "/notifications", "action" to "view"), evenement.mapValues { it.value.jsonPrimitive.content })
        // Le jeton se donne au client de CETTE instance, jamais au client global (#264).
        assertNull(ApiClient.accessToken)
    }

    @Test
    fun rienNePart_sansLaPermissionDuTelephone_niLiaisonValide_niDrapeau() = runTest {
        vues(Coffre(liaison(mesure = false))).noter(VuesDeLaMontre.CLOCHE)
        vues(Coffre(null)).noter(VuesDeLaMontre.CLOCHE)
        vues(Coffre(liaison(expire = Instant.now().minusSeconds(1)))).noter(VuesDeLaMontre.CLOCHE)
        vues(Coffre(liaison()), actif = false).noter(VuesDeLaMontre.CLOCHE)
        vues(Coffre(liaison())).noter("")
        assertNull(serveur.takeRequest(100, TimeUnit.MILLISECONDS))
    }

    /** Un refus du jeton, comme toute erreur, ne se dit pas et laisse la liaison : la cloche le constatera. */
    @Test
    fun unEchecNeGeneRien_laLiaisonReste() = runTest {
        serveur.enqueue(MockResponse.Builder().code(401).body("""{"detail": "Non authentifié"}""").build())
        val coffre = Coffre(liaison())
        vues(coffre).noter(VuesDeLaMontre.CLOCHE)
        assertNotNull(serveur.takeRequest(1, TimeUnit.SECONDS))
        assertEquals(false, coffre.effacee)
        assertNotNull(coffre.gardee)
    }
}
