// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

import fr.coprofirst.api.infrastructure.ApiClient
import fr.coprofirst.app.commun.repondre
import fr.coprofirst.app.fonctions.notifications.PastilleServie
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La dernière alerte lue par son seul jeton (#701, contrat 4.17.0) : ce qu'elle dit, et ce que devient un échec. */
class AlerteParJetonTest {
    private val serveur = MockWebServer().apply { start() }
    private val alerte = AlerteParJeton(serveur.url("/api").toString(), JetonLecture("jeton-de-lecture"), OkHttpClient())

    @After
    fun arreter() = serveur.close()

    private val servie = """{"notification_id": 9, "titre": "⚡ Coupure d'eau", "extrait": "Ce matin.", "urgente": true, "lien": "/tickets/12",
        "etiquettes": [{"texte": "🔴 Urgent", "teinte": "badge-red"}, {"texte": "Actualité", "teinte": "badge-neuf"}]}"""

    /** Une teinte que l'app ne connaît pas garde son texte ; le jeton ne va ni en cookie, ni aux autres requêtes (#264). */
    @Test
    fun lAlerteSeLitAvecLeJetonEnPorteurEtSansCookie() = runTest {
        serveur.repondre(200, servie)
        val lue = (alerte.lire() as LectureAlerte.Lue).alerte
        val requete = serveur.takeRequest()
        assertEquals("GET /api/appareils/avertissement", "${requete.method} ${requete.url.encodedPath}")
        assertEquals("Bearer jeton-de-lecture", requete.headers["Authorization"])
        assertNull(requete.headers["Cookie"])
        assertNull(ApiClient.accessToken)
        assertEquals("⚡ Coupure d'eau", lue.titre)
        assertEquals("Ce matin.", lue.extrait)
        assertEquals("/tickets/12", lue.lien)
        assertEquals(listOf("🔴 Urgent", "Actualité"), lue.pastilles.map { it.texte })
        assertEquals(PastilleServie("🔴 Urgent", "badge-red"), lue.pastilles.first())
    }

    @Test
    fun unEchecSeClasseEtNeSortJamais() = runTest {
        val attendus = mapOf(401 to LectureAlerte.JetonRefuse, 404 to LectureAlerte.Rien, 429 to LectureAlerte.Rien, 500 to LectureAlerte.Rien)
        attendus.forEach { (statut, attendu) ->
            serveur.repondre(statut, """{"detail": "Non"}""")
            assertEquals("$statut", attendu, alerte.lire())
        }
        serveur.repondre(200, "<html>")
        assertEquals("illisible", LectureAlerte.Rien, alerte.lire())
        serveur.close()
        assertEquals(LectureAlerte.SansReseau, alerte.lire())
    }
}
