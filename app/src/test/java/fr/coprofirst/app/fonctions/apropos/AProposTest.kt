// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.apropos

import fr.coprofirst.api.modeles.TexteLegalServi
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.HorsLigneException
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** « À propos » (#27) : la mention du pied, les deux routes publiques, les composants tiers. */
class AProposTest {
    private val serveur = MockWebServer().apply { start() }

    @After
    fun arreter() {
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        serveur.close()
    }

    @Test
    fun laMentionDeLAnneeSuitLeSite() {
        assertEquals("© 2026", AProposResidence.mentionAnnee(null, 2026))
        assertEquals("© 2026", AProposResidence.mentionAnnee(2026, 2026))
        assertEquals("© 2024–2026", AProposResidence.mentionAnnee(2024, 2026))
    }

    @Test
    fun lesClesServiesSontLuesEtUnTexteVideSeTait() {
        val mentions = TexteLegal("<p>Éditeur</p>", "fr")
        val lu = AProposResidence.depuis(mapOf(TextesDuPied.cleAnneeDebut to " 2025 ", TextesDuPied.cleTexte to "  "), mentions, null)
        assertEquals(AProposResidence(2025, null, mentions, null), lu)
        assertNull(TexteLegal.depuis(TexteLegalServi("mentions_legales", "fr", "fr", " ")))
    }

    @Test
    fun laMentionAssembleLAnneeLeTexteEtLaVersion() {
        assertEquals("© 2026 ·\u00A0app 0.8.13", AProposResidence.mention(null, 2026, "0.8.13"))
        val lu = AProposResidence(anneeDebut = 2025, texte = "Syndicat des Glycines")
        assertEquals("© 2025–2026 ·\u00A0Syndicat des Glycines", AProposResidence.mention(lu, 2026, null))
    }

    /** Les lectures partent ensemble : chaque réponse se sert selon sa route. */
    private fun service(client: OkHttpClient = OkHttpClient(), legal: (String) -> Pair<Int, String>): ServiceAProposApi {
        serveur.dispatcher = repartiteur(requete = true) { _, chemin, _ ->
            demandes += chemin
            if ("/config/legal" in chemin) legal(chemin) else 200 to """{"site_nom": "Les Glycines", "pied_de_page_annee_debut": "2024"}"""
        }
        return ServiceAProposApi(
            SessionOuverte(
                Installation("https://residence.exemple.test", "Les Glycines"),
                SessionsParHote(client),
                Dispatchers.Unconfined,
            ) { _: AdresseInstallation -> serveur.url("/api").toString() },
        )
    }

    private val demandes = CopyOnWriteArrayList<String>()

    /** #752 : les deux textes se demandent dans la langue de l'interface, et ce que l'app en dit est servi. */
    @Test
    fun lesTextesSeLisentDansLaLangueDeLInterface() = runTest {
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        val service = service { chemin ->
            200 to if ("mentions_legales" in chemin) {
                """{"cle": "mentions_legales", "langue": "en", "langue_interface": "en", "fait_foi": "fr", "html": "<p>Publisher</p>",
                   "avis": "The French version prevails.", "lien_version_qui_fait_foi": "Read the French version"}"""
            } else {
                """{"cle": "politique_confidentialite", "langue": "fr", "langue_interface": "en", "html": "<p>Droits</p>", "avis": "In French only."}"""
            }
        }
        assertEquals(
            AProposResidence(
                2024, null,
                TexteLegal("<p>Publisher</p>", "en", "The French version prevails.", "Read the French version", "fr"),
                TexteLegal("<p>Droits</p>", "fr", "In French only."),
            ),
            service.aPropos(),
        )
        assertEquals(
            setOf("/api/config", "/api/config/legal/mentions_legales?langue=en", "/api/config/legal/politique_confidentialite?langue=en"),
            demandes.toSet(),
        )
    }

    /** Une installation sans la page par langue, qu'elle le dise d'une phrase ou non, reste lisible : l'ancienne route. */
    @Test
    fun uneInstallationPlusAncienneSertLeFrancaisDAvant() = runTest {
        for (refus in listOf("""{"detail": "Not Found"}""", "<html></html>")) {
            val service = service { chemin ->
                if (chemin.endsWith("/config/legal")) 200 to """{"mentions_legales": "<p>Éditeur</p>", "politique_confidentialite": ""}""" else 404 to refus
            }
            assertEquals(AProposResidence(2024, null, TexteLegal("<p>Éditeur</p>", "fr"), null), service.aPropos())
        }
    }

    /** Hors ligne, l'appareil n'a gardé que l'ancienne lecture : elle se montre, comme avant #752. */
    @Test
    fun horsLigneLaLectureGardeeDAvantSeMontre() = runTest {
        val coupe = OkHttpClient.Builder().addInterceptor { chaine ->
            if ("/config/legal/" in chaine.request().url.encodedPath) throw HorsLigneException()
            chaine.proceed(chaine.request())
        }.build()
        val service = service(coupe) { 200 to """{"mentions_legales": "<p>Éditeur</p>"}""" }
        assertEquals(TexteLegal("<p>Éditeur</p>", "fr"), service.texteLegal(TexteLegal.MENTIONS, "en"))
    }

    /** Une panne n'est pas une route absente : elle se dit, et l'ancienne route n'est pas demandée. */
    @Test
    fun unePanneNePassePasPourUneInstallationAncienne() = runTest {
        val service = service { 500 to "{}" }
        val erreur = runCatching { service.texteLegal(TexteLegal.MENTIONS, "fr") }.exceptionOrNull()
        assertEquals(ErreurService.Inattendue, erreur)
        assertEquals(listOf("/api/config/legal/mentions_legales?langue=fr"), demandes.toList())
    }

    @Test
    fun leParagrapheLogicielLibreEchappeCeQuIlRecoit() {
        assertEquals("a &amp; b &lt;c&gt; &quot;d&quot;", echapper("a & b <c> \"d\""))
    }

    @Test
    fun laDeclarationGenereeSeLit() {
        val (okhttp) = ComposantsTiers.lire(
            """{"composants": [{"nom": "OkHttp", "licences": ["Apache-2.0", "MPL-2.0"], "role": "Le transport.",
               "modules": ["com.squareup.okhttp3:okhttp"], "textes": ["avis.txt", "Apache-2.0.txt", "MPL-2.0.txt"]}]}""",
        )
        assertEquals("OkHttp", okhttp.nom)
        assertEquals(listOf("Apache-2.0", "MPL-2.0"), okhttp.licences)
        assertEquals(listOf("avis.txt", "Apache-2.0.txt", "MPL-2.0.txt"), okhttp.textes)
    }
}
