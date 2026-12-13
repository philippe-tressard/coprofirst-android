// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree.vitrine

import fr.coprofirst.app.commun.LangueDeLInterface
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** La relecture de coprofirst.fr (#153), comme l'iOS (`Vitrine.actualiser`) : une fois par lancement réussie, le cache sinon l'embarquée. */
class VitrineDuSiteTest {
    private companion object {
        const val FR = LangueDeLInterface.FRANCAIS
        const val EN = LangueDeLInterface.ANGLAIS
    }

    @get:Rule
    val dossier = TemporaryFolder()

    private val embarque = File("src/main/assets/vitrine/contenu.json").readText()
    private val embarquees = checkNotNull(PagesVitrine.lire(embarque, FR))

    /** Le contenu du site, avec un titre changé : ce que la relecture doit montrer. */
    private val du_site = embarque.replaceFirst(embarquees.enSavoirPlus.titre, "Titre relu sur le site")
    private val relues = checkNotNull(PagesVitrine.lire(du_site, FR))

    private fun vitrine(cache: File? = null, vararg reponses: Pair<Int, ByteArray>?): Pair<VitrineDuSite, MutableList<Int>> =
        vitrineEn(FR, embarquees, cache, *reponses)

    private fun vitrineEn(
        langue: String, embarquees: PagesVitrine, cache: File?, vararg reponses: Pair<Int, ByteArray>?,
    ): Pair<VitrineDuSite, MutableList<Int>> {
        val appels = mutableListOf<Int>()
        val file = ArrayDeque(reponses.toList())
        return VitrineDuSite(embarquees, langue, lecteur = { appels += 1; file.removeFirstOrNull() }, cache = cache) to appels
    }

    /**
     * #475 : la vitrine anglaise refuse un contenu français — servi par erreur, ou le cache de
     * l'autre langue — et n'écrit pas son cache ; hors ligne, elle reste l'embarquée anglaise.
     */
    @Test
    fun laVitrineAnglaiseNeSeRemplitJamaisDeFrancais() = runTest {
        val anglais = File("src/main/assets/${ContenuVitrine.source(EN).embarquee}").readText()
        val embarqueesEn = checkNotNull(PagesVitrine.lire(anglais, EN))
        val cacheFr = File(dossier.root, ContenuVitrine.source(FR).cache).apply { writeText(du_site) }
        val cacheEn = File(dossier.root, ContenuVitrine.source(EN).cache)
        assertEquals("le cache français ne se lit pas en anglais", embarqueesEn, vitrineEn(EN, embarqueesEn, cacheFr).first.pages.value)
        val (v, _) = vitrineEn(EN, embarqueesEn, cacheEn, 200 to du_site.toByteArray(), null)
        v.actualiser()
        assertEquals(embarqueesEn, v.pages.value)
        assertFalse("un contenu français ne s'écrit pas au cache anglais", cacheEn.isFile)
        v.actualiser()
        assertEquals("hors ligne : l'embarquée anglaise", embarqueesEn, v.pages.value)
        assertEquals("le cache français est intact", du_site, cacheFr.readText())
    }

    @Test
    fun sansCacheLEmbarqueePuisLeSiteQuiLaRemplaceEtSeGarde() = runTest {
        val cache = File(dossier.root, "contenu-vitrine.json")
        val (v, _) = vitrine(cache, 200 to du_site.toByteArray())
        assertEquals(embarquees, v.pages.value)
        v.actualiser()
        assertEquals(relues, v.pages.value)
        assertTrue("la lecture se garde pour le prochain lancement", cache.isFile)
        val (suivante, _) = vitrine(cache)
        assertEquals("au lancement suivant : le cache", relues, suivante.pages.value)
    }

    @Test
    fun uneSeuleLectureReussieParLancement() = runTest {
        val (v, appels) = vitrine(null, 200 to du_site.toByteArray(), 200 to du_site.toByteArray())
        v.actualiser()
        v.actualiser()
        assertEquals(1, appels.size)
    }

    /** Hors ligne, refusée, trop lourde, incomplète : rien ne change, et la lecture se retente. */
    @Test
    fun unEchecNeChangeRien() = runTest {
        val incomplet = embarque.replace("\"titre\"", "\"x\"")
        for (reponse in listOf(null, 404 to du_site.toByteArray(), 200 to ByteArray(VitrineDuSite.TAILLE_MAX + 1), 200 to incomplet.toByteArray())) {
            val cache = File(dossier.root, "c-${reponse?.first}-${reponse?.second?.size}.json")
            val (v, _) = vitrine(cache, reponse, 200 to du_site.toByteArray())
            v.actualiser()
            assertEquals(reponse?.first.toString(), embarquees, v.pages.value)
            assertFalse(cache.isFile)
            v.actualiser()
            assertEquals("la suivante réussit", relues, v.pages.value)
        }
    }

    /** La lecture elle-même : un GET sans cookie ni jeton, le statut rendu, le corps plafonné. */
    @Test
    fun laLectureNEnvoieRienEtSeBorne() = runTest {
        MockWebServer().use { serveur ->
            serveur.start()
            serveur.enqueue(MockResponse.Builder().code(200).body(Buffer().write(ByteArray(VitrineDuSite.TAILLE_MAX + 50))).build())
            val (statut, corps) = checkNotNull(VitrineDuSite.lire(OkHttpClient(), serveur.url("/contenu.json").toString()))
            val requete = serveur.takeRequest()
            assertEquals("GET", requete.method)
            assertEquals(null, requete.headers["Cookie"])
            assertEquals(null, requete.headers["Authorization"])
            assertEquals(200, statut)
            assertEquals("plafonné à TAILLE_MAX + 1 : refusé ensuite", VitrineDuSite.TAILLE_MAX + 1, corps.size)
        }
    }

    @Test
    fun unCacheIllisibleCedeALEmbarquee() = runTest {
        val cache = dossier.newFile("abime.json").apply { writeText("{ pas du json") }
        assertEquals(embarquees, vitrine(cache).first.pages.value)
    }
}
