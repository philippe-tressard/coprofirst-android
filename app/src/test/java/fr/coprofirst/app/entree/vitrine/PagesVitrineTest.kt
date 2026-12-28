// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree.vitrine

import fr.coprofirst.app.commun.LangueDeLInterface
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** La copie embarquée de `contenu.json` (scripts/importer-vitrine.sh) et sa mise en pages. */
class PagesVitrineTest {
    private val embarque = File("src/main/assets/vitrine/contenu.json").readText()

    /** La copie embarquée d'une langue de l'interface (#475). */
    private fun embarquee(langue: String) = File("src/main/assets/${ContenuVitrine.source(langue).embarquee}").readText()

    /** #475 : chaque langue que l'app parle a sa copie embarquée, complète — hors ligne, jamais une vitrine d'une autre langue. */
    @Test
    fun chaqueLangueDeLInterfaceASaCopieEmbarqueeComplete() {
        LangueDeLInterface.LANGUES.forEach { langue ->
            val pages = PagesVitrine.lire(embarquee(langue), langue)
            assertNotNull("copie embarquée $langue incomplète", pages)
            assertEquals(langue, ContenuVitrine.rangees, pages!!.enSavoirPlus.rangees.map { it.id })
        }
        assertNotEquals(
            "l'anglais n'est pas le français",
            PagesVitrine.lire(embarquee(LangueDeLInterface.FRANCAIS), LangueDeLInterface.FRANCAIS)!!.enSavoirPlus.titre,
            PagesVitrine.lire(embarquee(LangueDeLInterface.ANGLAIS), LangueDeLInterface.ANGLAIS)!!.enSavoirPlus.titre,
        )
    }

    /** Un contenu d'une autre langue que celle demandée ne donne pas de pages : jamais de français dans la vitrine anglaise. */
    @Test
    fun unContenuDUneAutreLangueSeRefuse() {
        assertNull(PagesVitrine.lire(embarquee(LangueDeLInterface.FRANCAIS), LangueDeLInterface.ANGLAIS))
        assertNull(PagesVitrine.lire(embarquee(LangueDeLInterface.ANGLAIS), LangueDeLInterface.FRANCAIS))
    }

    /** Un contenu qui ne dit pas sa langue ne donne pas de pages, dans aucune langue : comme l'iOS (coprofirst-ios#637, #580). */
    @Test
    fun unContenuSansLangueSeRefuse() {
        LangueDeLInterface.LANGUES.forEach { langue ->
            val sans = JsonObject(Json.parseToJsonElement(embarquee(langue)).jsonObject - "langue").toString()
            assertNotNull("la copie $langue se lit", PagesVitrine.lire(embarquee(langue), langue))
            assertNull("sans langue, $langue", PagesVitrine.lire(sans, langue))
        }
    }

    /** Le français, la langue par défaut, garde l'adresse, la copie et le cache d'avant #475 ; chaque langue a les siens. */
    @Test
    fun chaqueLangueASesSourcesEtLeFrancaisGardeLesSiennes() {
        val francais = ContenuVitrine.source(LangueDeLInterface.FRANCAIS)
        assertEquals("https://coprofirst.fr/contenu.json", francais.adresse)
        assertEquals("vitrine/contenu.json", francais.embarquee)
        assertEquals("contenu-vitrine.json", francais.cache)
        assertEquals("https://coprofirst.fr/demo.html", francais.identifiantsDemo)
        assertEquals("https://coprofirst.fr/en/contenu.json", ContenuVitrine.source(LangueDeLInterface.ANGLAIS).adresse)
        assertEquals("https://coprofirst.fr/en/demo.html", ContenuVitrine.source(LangueDeLInterface.ANGLAIS).identifiantsDemo)
        val sources = LangueDeLInterface.LANGUES.map(ContenuVitrine::source)
        listOf(SourceVitrine::adresse, SourceVitrine::embarquee, SourceVitrine::cache, SourceVitrine::identifiantsDemo).forEach { champ ->
            assertEquals("deux langues, une même source", sources.size, sources.map(champ).toSet().size)
        }
        sources.forEach { assertTrue(it.adresse, it.adresse.startsWith("https://coprofirst.fr/")) }
        assertEquals("une langue inconnue : le français", francais, ContenuVitrine.source("de"))
    }

    @Test
    fun laCopieEmbarqueePorteChaqueIdDontLAppDepend() {
        val contenu = ContenuDuSite.lire(embarque)
        assertNotNull("contenu.json embarqué illisible", contenu)
        contenu!!
        ContenuVitrine.idsRequis.forEach { chemin ->
            val (section, element) = chemin.split('/').let { it[0] to it.getOrNull(1) }
            val bloc = contenu.section(section)
            assertNotNull("section $section", bloc)
            if (element != null) assertNotNull("élément $chemin", bloc!!.element(element))
        }
    }

    @Test
    fun laCopieEmbarqueeDonneDesPagesCompletes() {
        val pages = PagesVitrine.lire(embarque, LangueDeLInterface.FRANCAIS)!!
        assertEquals(ContenuVitrine.rangees, pages.enSavoirPlus.rangees.map { it.id })
        assertEquals(listOf("user-cs", "user-copro", "user-loc"), pages.demo.personnages.map { it.code })
        // Le chapeau est la PREMIÈRE phrase du texte du site.
        assertTrue(pages.enSavoirPlus.chapeau.endsWith("."))
        assertTrue(pages.demo.avertissement.isNotBlank())
    }

    /** Un contenu auquel manque un id requis ne donne pas de pages, jamais un écran à moitié vide ; un id de plus ne gêne pas (#762). */
    @Test
    fun unIdRequisManquantNeDonnePasDePages() {
        val racine = Json.parseToJsonElement(embarque).jsonObject
        fun id(objet: JsonObject) = objet["id"]!!.jsonPrimitive.content
        fun sans(retire: String): PagesVitrine? {
            val sections = racine["sections"]!!.jsonArray.map { section ->
                val objet = section.jsonObject
                if (id(objet) != ContenuVitrine.DEMO) return@map objet
                JsonObject(objet + ("elements" to JsonArray(objet["elements"]!!.jsonArray.filter { id(it.jsonObject) != retire })))
            }
            return PagesVitrine.lire(JsonObject(racine + ("sections" to JsonArray(sections))).toString(), LangueDeLInterface.FRANCAIS)
        }
        ContenuVitrine.roles.forEach { assertNull(it.id, sans(it.id)) }
        assertNotNull("une carte que l'app ne montre pas ne lui manque pas", sans("administrateur"))
    }

    @Test
    fun unFormatPlusRecentOuUnTexteIllisibleSeRefusent() {
        val racine = Json.parseToJsonElement(embarque).jsonObject
        assertNull(ContenuDuSite.lire(JsonObject(racine + ("format" to JsonPrimitive(2))).toString()))
        assertNull(PagesVitrine.lire("pas du JSON", LangueDeLInterface.FRANCAIS))
    }

    @Test
    fun laPremierePhraseNeCoupePasUneQuestion() {
        assertEquals("Une phrase.", premierePhrase("Une phrase. Une autre."))
        assertEquals("« Où en est ma demande ? »", premierePhrase("« Où en est ma demande ? »"))
        assertEquals("Vraiment ?", premierePhrase("Vraiment ? Oui."))
        assertEquals("Sans fin", premierePhrase("Sans fin"))
        assertEquals("Avant l'insécable.", premierePhrase("Avant l'insécable.\u00A0Après."))
    }
}
