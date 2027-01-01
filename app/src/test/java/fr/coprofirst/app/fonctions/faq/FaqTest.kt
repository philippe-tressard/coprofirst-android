// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.faq

import fr.coprofirst.app.commun.repondre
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


    private fun question(id: Int, categorie: String, libelle: String) =
        """{"id": $id, "categorie": "$categorie", "question": "Q$id", "reponse": "<p>R$id</p>", "ordre": $id, "actif": true,
            "cree_le": "2026-11-01T10:00:00Z", "mis_a_jour_le": "2026-11-01T10:00:00Z", "categorie_libelle": "$libelle"}"""

    @Test
    fun laFaqSeLitEtSeRegroupeDansLOrdreDuServeur() = runTest {
        serveur.repondre(200, "[${question(1, "vie", "🏠 Vie en résidence")}, ${question(3, "acces", "🔑 Accès")}, " +
            "${question(2, "vie", "🏠 Vie en résidence")}, ${question(4, "", "")}]")
        serveur.repondre(200, """{"peut_rediger": true}""")
        val lue = ReglesFaq.lire(service, "Général")
        assertEquals("GET /api/faq", serveur.takeRequest().let { "${it.method} ${it.url.encodedPath}" })
        assertEquals("GET /api/faq/gestes", serveur.takeRequest().let { "${it.method} ${it.url.encodedPath}" })
        assertEquals(listOf("🏠 Vie en résidence", "🔑 Accès", "Général"), lue.categories.map { it.nom })
        assertEquals(listOf(1, 2), lue.categories[0].questions.map { it.id })
        assertTrue(lue.peutRediger)
    }

    /** #833 : tous les mots, sans accents ni casse, dans la question, la réponse sans ses balises et la catégorie. */
    @Test
    fun laRechercheLitLaQuestionLaReponseEtLaCategorie() {
        val categories = listOf(
            CategorieFaq("🔑 Accès", listOf(QuestionFaq(1, "", "Commander un badge", "<p>Par <strong>Mes accès</strong>.</p>"), QuestionFaq(2, "", "Perdu ?", "<p>Déclarez-le.</p>"))),
            CategorieFaq("🏠 Vie en résidence", listOf(QuestionFaq(3, "", "Où déposer les encombrants ?", "<p>Au local, près des accès.</p>"))),
        )
        fun trouvees(recherche: String) = ReglesFaq.chercher(categories, recherche).map { c -> c.nom to c.questions.map { it.id } }
        assertEquals("la catégorie compte pour chacune de ses questions", listOf("🔑 Accès" to listOf(1, 2), "🏠 Vie en résidence" to listOf(3)), trouvees("ACCES"))
        assertEquals("tous les mots, dans n'importe quel ordre", listOf("🏠 Vie en résidence" to listOf(3)), trouvees("local encombrants"))
        assertEquals("une balise n'est pas du texte", emptyList<Any>(), trouvees("strong"))
        assertEquals(categories, ReglesFaq.chercher(categories, "  "))
    }

    @Test
    fun unDroitIllisibleVautNonEtLaFaqSeLitQuandMeme() = runTest {
        serveur.repondre(200, "[${question(1, "vie", "Vie")}]")
        serveur.repondre(500, "{}")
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

    /**
     * #485, #471 : le manuel de la langue de l'interface, SANS PORTE — le plancher (v3.149.3) sert le
     * manuel anglais (v3.147.0) : une installation qui ne dit pas son logiciel l'ouvre aussi.
     */
    @Test
    fun leManuelSuitLaLangueSansPorte() {
        fun manuel(langue: String, logiciel: String?) = LiensFaq.depuis("/faq", residence(logiciel), langue).manuel
        val francais = "https://residence.test/copro/manuel-utilisateur.html"
        val anglais = "https://residence.test/copro/manuel-utilisateur.en.html"
        assertEquals("logiciel absent", anglais, manuel(LangueDeLInterface.ANGLAIS, null))
        assertEquals("au plancher", anglais, manuel(LangueDeLInterface.ANGLAIS, VERSION_LOGICIELLE_PLANCHER))
        assertEquals("logiciel illisible", anglais, manuel(LangueDeLInterface.ANGLAIS, "3.147"))
        assertEquals(francais, manuel(LangueDeLInterface.FRANCAIS, null))
        assertEquals(francais, manuel(LangueDeLInterface.FRANCAIS, VERSION_LOGICIELLE_PLANCHER))
    }

    /** Le manuel anglais (v3.147.0, #485) est au plancher : sa porte ne doit pas revenir. */
    @Test
    fun leManuelAnglaisEstAuPlancher() {
        val plancher = requireNotNull(VersionContrat.lire(VERSION_LOGICIELLE_PLANCHER))
        assertTrue("le plancher ne sert plus le manuel anglais : lui remettre une porte", plancher >= VersionContrat(3, 147, 0))
    }
}
