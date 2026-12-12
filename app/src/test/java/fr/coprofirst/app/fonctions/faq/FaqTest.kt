// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.faq

import fr.coprofirst.api.VERSION_LOGICIELLE_PLANCHER
import fr.coprofirst.app.commun.ConstantesDuServeur
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La FAQ : ses routes, son regroupement, et le droit de la rédiger, SERVI (#37). */
class FaqTest {
    private val serveur = MockWebServer().apply { start() }
    private val service = ServiceFaqApi(
        SessionOuverte(
            Installation("https://residence.exemple.test", "Les Glycines"),
            SessionsParHote(OkHttpClient()),
            Dispatchers.Unconfined,
        ) { _: AdresseInstallation -> serveur.url("/api").toString() },
    )

    @After
    fun arreter() = serveur.close()

    private fun repondre(code: Int, corps: String) = serveur.enqueue(
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(corps).build(),
    )

    private fun question(id: Int, categorie: String, libelle: String) =
        """{"id": $id, "categorie": "$categorie", "question": "Q$id", "reponse": "<p>R$id</p>", "ordre": $id, "actif": true,
            "cree_le": "2026-11-01T10:00:00Z", "mis_a_jour_le": "2026-11-01T10:00:00Z", "categorie_libelle": "$libelle"}"""

    @Test
    fun laFaqSeLitEtSeRegroupeDansLOrdreDuServeur() = runTest {
        repondre(200, "[${question(1, "vie", "🏠 Vie en résidence")}, ${question(3, "acces", "🔑 Accès")}, " +
            "${question(2, "vie", "🏠 Vie en résidence")}, ${question(4, "", "")}]")
        repondre(200, """{"peut_rediger": true}""")
        val lue = ReglesFaq.lire(service, "Général")
        assertEquals("GET /api/faq", serveur.takeRequest().let { "${it.method} ${it.url.encodedPath}" })
        assertEquals("GET /api/faq/gestes", serveur.takeRequest().let { "${it.method} ${it.url.encodedPath}" })
        assertEquals(listOf("🏠 Vie en résidence", "🔑 Accès", "Général"), lue.categories.map { it.nom })
        assertEquals(listOf(1, 2), lue.categories[0].questions.map { it.id })
        assertTrue(lue.peutRediger)
    }

    @Test
    fun unDroitIllisibleVautNonEtLaFaqSeLitQuandMeme() = runTest {
        repondre(200, "[${question(1, "vie", "Vie")}]")
        repondre(500, "{}")
        val lue = ReglesFaq.lire(service, "Général")
        assertFalse(lue.peutRediger)
        assertEquals(1, lue.categories.single().questions.size)
    }

    private fun residence(logiciel: String?) = Installation("https://residence.test/copro", "Les Glycines", versionLogicielle = logiciel)

    @Test
    fun lesLiensSontSousLAdresseDeLaResidence() {
        val liens = LiensFaq.depuis("/faq", residence(null), LangueDeLInterface.FRANCAIS)
        assertEquals("https://residence.test/copro/faq", liens.faq)
        assertEquals("https://residence.test/copro/faq#faq-7", liens.question(7))
        assertEquals("https://residence.test/copro/manuel-utilisateur.html", liens.manuel)
    }

    /** #485, #497 : chaque langue de l'app a son manuel dans la constante du serveur, qui n'en nomme pas d'autre. */
    @Test
    fun chaqueLangueDeLAppASonManuel() {
        assertEquals(LangueDeLInterface.LANGUES.toSet(), ConstantesDuServeur.cheminsDuManuel.keys)
        assertEquals(LangueDeLInterface.LANGUES.size, ConstantesDuServeur.cheminsDuManuel.values.toSet().size)
    }

    /** #485 : le manuel anglais à qui lit en anglais, si le serveur le sert (v3.147.0) ; le français sinon. */
    @Test
    fun leManuelSuitLaLangueQuandLeServeurLeSert() {
        fun manuel(langue: String, logiciel: String?) = LiensFaq.depuis("/faq", residence(logiciel), langue).manuel
        val francais = "https://residence.test/copro/manuel-utilisateur.html"
        val anglais = "https://residence.test/copro/manuel-utilisateur.en.html"
        assertEquals(anglais, manuel(LangueDeLInterface.ANGLAIS, "3.147.0"))
        assertEquals(anglais, manuel(LangueDeLInterface.ANGLAIS, "4.0.0"))
        assertEquals("v3.146.0 : 404", francais, manuel(LangueDeLInterface.ANGLAIS, "3.146.0"))
        assertEquals("logiciel absent", francais, manuel(LangueDeLInterface.ANGLAIS, null))
        assertEquals("logiciel illisible", francais, manuel(LangueDeLInterface.ANGLAIS, "3.147"))
        assertEquals(francais, manuel(LangueDeLInterface.FRANCAIS, "3.147.0"))
        assertEquals(francais, manuel(LangueDeLInterface.FRANCAIS, null))
    }

    /** La porte du manuel anglais vit au-dessus du plancher : quand il l'atteint, on la retire. */
    @Test
    fun laPorteDuManuelAnglaisEstAuDessusDuPlancher() {
        val plancher = requireNotNull(VersionContrat.lire(VERSION_LOGICIELLE_PLANCHER))
        assertTrue("le plancher sert le manuel anglais : retirer MANUEL_ANGLAIS et sa porte", plancher < LiensFaq.MANUEL_ANGLAIS)
    }
}
