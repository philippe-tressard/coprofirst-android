// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Profil › Mes TV (#431) : ce qui part par le client généré (routes greffées, contrat 2.18.0), et la règle de la saisie. */
class TelevisionsTest {
    private val serveur = MockWebServer().apply { start() }
    private val base = { _: AdresseInstallation -> serveur.url("/api").toString() }
    private val session = SessionOuverte(
        Installation("https://residence.exemple.test", "Les Glycines", versionContrat = VersionContrat.TELEVISIONS.toString()),
        SessionsParHote(OkHttpClient()), Dispatchers.Unconfined, base,
    )
    private val service = ServiceTelevisionsApi(session)

    @After
    fun arreter() = serveur.close()

    private fun repondre(code: Int, corps: String = "") =
        serveur.enqueue(MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(corps).build())

    @Test
    fun lesTVSeLisentSansLeurJeton() = runTest {
        repondre(
            200,
            """[{"id": 4, "nom": "Salon", "cree_le": "2026-11-02T10:00:00Z", "vu_le": null, "expire_le": "2026-12-30T10:00:00Z"}]""",
        )
        val tv = service.televisions().single()
        assertEquals("GET /api/televisions", serveur.takeRequest().let { "${it.method} ${it.url.encodedPath}" })
        assertEquals(TelevisionDuCompte(4, "Salon", Instant.parse("2026-11-02T10:00:00Z"), null, Instant.parse("2026-12-30T10:00:00Z")), tv)
        assertNull(tv.vuLe)
    }

    @Test
    fun lAppairageEnvoieLesLettresEtLeNom() = runTest {
        repondre(201, """{"nom": "Salon"}""")
        assertEquals("Salon", service.appairer(SaisieTelevision(" bcdf-ghjk ", "  Salon ")))
        val requete = serveur.takeRequest()
        assertEquals("POST /api/televisions", "${requete.method} ${requete.url.encodedPath}")
        val corps = Json.parseToJsonElement(requete.body!!.utf8()).jsonObject
        assertEquals("BCDFGHJK", corps["code_court"]!!.jsonPrimitive.content)
        assertEquals("Salon", corps["nom"]!!.jsonPrimitive.content)
    }

    @Test
    fun unCodeInconnuRendLaPhraseDuServeur() = runTest {
        repondre(422, """{"detail": "Code inconnu ou expiré — affichez un nouveau code sur la TV."}""")
        try {
            service.appairer(SaisieTelevision("BCDFGHJK", "Salon"))
            fail("un code inconnu passe")
        } catch (e: ErreurService.Refus) {
            assertEquals("Code inconnu ou expiré — affichez un nouveau code sur la TV.", e.phraseServie)
        }
    }

    @Test
    fun leRetraitViseSaTV() = runTest {
        repondre(204)
        service.retirer(4)
        assertEquals("DELETE /api/televisions/4", serveur.takeRequest().let { "${it.method} ${it.url.encodedPath}" })
    }

    /** La règle `complet` du site : huit lettres (tiret, espaces et casse libres) et un nom. */
    @Test
    fun laSaisieEstCompleteAvecHuitLettresEtUnNom() {
        assertTrue(SaisieTelevision("bcdf-ghjk", "Salon").complete)
        assertFalse("sept lettres", SaisieTelevision("BCDF-GHJ", "Salon").complete)
        assertFalse("sans nom", SaisieTelevision("BCDFGHJK", "   ").complete)
        assertEquals("BCDFGHJK", SaisieTelevision("b c d f - g h j k 1").lettres)
    }

    /** Le plafond du nom est celui du contrat greffé (`TelevisionDemandee.nom`, `maxLength`) : une release qui le change se voit ici. */
    @Test
    fun lePlafondDuNomEstCeluiDuContrat() {
        val contrat = Json.parseToJsonElement(File("../contrat/au-dessus/openapi.json").readText()).jsonObject
        val nom = contrat["components"]!!.jsonObject["schemas"]!!.jsonObject["TelevisionDemandee"]!!.jsonObject["properties"]!!.jsonObject["nom"]!!.jsonObject
        assertEquals(SaisieTelevision.NOM_MAX, nom["maxLength"]!!.jsonPrimitive.int)
    }

    /**
     * 🔴 Se déconnecter ne retire pas la TV (décision du 29/11/2026) : le retrait n'est appelé
     * que par `ServiceTelevisions` — jamais par la sortie, à l'inverse de la montre.
     */
    @Test
    fun seuleLaPageDesTVLesRetire() {
        val appelants = File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }
            .filter { "deleteTelevisionsTelevisionId" in it.readText() }.map { it.name }.toList()
        assertEquals(listOf("ServiceTelevisions.kt"), appelants)
    }
}
