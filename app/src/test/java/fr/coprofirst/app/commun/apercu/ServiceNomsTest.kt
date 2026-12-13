// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.apercu

import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** Le nom d'une saisie, rendu par le serveur (POST /noms/affiche), par le client GÉNÉRÉ. */
class ServiceNomsTest {
    private val serveur = MockWebServer().apply { start() }
    private val service = ServiceNomsApi(
        SessionOuverte(Installation("https://residence.test", "Les Glycines"), SessionsParHote(OkHttpClient()), Dispatchers.Unconfined) {
            _: AdresseInstallation -> serveur.url("/api").toString()
        },
    )

    @After
    fun arreter() = serveur.close()

    @Test
    fun leNomVientDuServeur() = runTest {
        serveur.enqueue(
            reponseJson(200, """{"nom_affiche": "Jean-Baptiste EXEMPLE"}"""),
        )
        assertEquals("Jean-Baptiste EXEMPLE", service.nomAffiche("jean-baptiste", "exemple"))
        val requete = serveur.takeRequest()
        assertEquals("POST", requete.method)
        assertEquals("/api/noms/affiche", requete.url.encodedPath)
        assertEquals("""{"prenom":"jean-baptiste","nom":"exemple"}""", requete.body?.utf8())
    }

    @Test
    fun unChampVideNePartPas() = runTest {
        serveur.enqueue(reponseJson(200, """{"nom_affiche": "EXEMPLE"}"""))
        assertEquals("EXEMPLE", service.nomAffiche(null, "exemple"))
        assertEquals("""{"nom":"exemple"}""", serveur.takeRequest().body?.utf8())
    }
}
