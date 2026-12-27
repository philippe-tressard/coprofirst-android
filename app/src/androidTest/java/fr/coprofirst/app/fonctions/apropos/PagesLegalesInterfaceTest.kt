// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.apropos

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #752 (coprofirst#3303) : une page légale dans la langue de l'interface — la traduction et le chemin vers la version qui fait
 * foi, ou le français et l'avis qui le dit ; le texte est déclaré dans SA langue au lecteur d'écran.
 */
@RunWith(AndroidJUnit4::class)
class PagesLegalesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()

    @After
    fun fermer() {
        // La suite partage le processus : un anglais resté ici parlerait dans les tests suivants.
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        serveur.close()
    }

    private fun ouvrir(langue: String, fiche: String) {
        serveur.serveur.dispatcher = repartiteur(requete = true) { _, chemin, _ -> 200 to servi(chemin) }
        val parlant = LangueAppliquee.envelopper(InstrumentationRegistry.getInstrumentation().targetContext, langue)
        val service = ServiceAProposApi(serveur.session(residenceSimulee()))
        ecran.setContent { CompositionLocalProvider(LocalContext provides parlant) { ThemeCoproFirst { FicheTexteLegal(service, fiche) } } }
    }

    /** Une installation dont les mentions sont traduites, et la politique réécrite par la résidence : en français. */
    private fun servi(chemin: String): String = when {
        chemin.endsWith("/mentions_legales?langue=en") ->
            """{"cle": "mentions_legales", "langue": "en", "langue_interface": "en", "fait_foi": "fr", "html": "<p>The publisher.</p>",
               "avis": "The French version prevails.", "lien_version_qui_fait_foi": "Read the French version"}"""
        chemin.endsWith("/mentions_legales?langue=fr") ->
            """{"cle": "mentions_legales", "langue": "fr", "langue_interface": "fr", "html": "<p>L'éditeur.</p>"}"""
        chemin.endsWith("?langue=en") ->
            """{"cle": "politique_confidentialite", "langue": "fr", "langue_interface": "en", "avis": "Only available in French.",
               "html": "<p>Vos données : <a href=\"https://autorite.exemple.test/\">la CNIL</a>.</p>"}"""
        else -> """{"cle": "politique_confidentialite", "langue": "fr", "langue_interface": "fr",
               "html": "<p>Vos données : <a href=\"https://autorite.exemple.test/\">la CNIL</a>.</p>"}"""
    }

    private fun nombre(repere: String) = ecran.onAllNodes(hasTestTag(repere)).fetchSemanticsNodes().size

    private fun rendu(texte: String): List<AnnotatedString> =
        ecran.onNode(hasText(texte)).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text).orEmpty()

    private fun langueDeclaree(texte: String): List<String> = rendu(texte).flatMap { it.langues() }

    /** Déclarer la langue d'un texte garde ses liens : leur adresse, leur place, leur couleur. */
    private fun leLienTient() {
        val texte = rendu(DONNEES).single()
        val lien = texte.getLinkAnnotations(0, texte.length).single()
        val adresse = lien.item as LinkAnnotation.Url
        assertEquals("https://autorite.exemple.test/", adresse.url)
        assertEquals("la CNIL", texte.text.substring(lien.start, lien.end))
        assertTrue("le lien garde sa couleur", adresse.styles?.style?.color?.isSpecified == true)
    }

    private fun AnnotatedString.langues() = spanStyles.mapNotNull { it.item.localeList }.flatMap { l -> l.map { it.language } }

    @Test
    fun laTraductionMeneALaVersionQuiFaitFoi() {
        ouvrir("en", FichesAPropos.MENTIONS)
        ecran.attendreTexte("The publisher.")
        ecran.attendreTexte("The French version prevails.")
        assertEquals(listOf("en"), langueDeclaree("The publisher."))

        ecran.toucherTag(ReperesPageLegale.QUI_FAIT_FOI)
        ecran.attendreTexte("L'éditeur.")
        assertEquals(listOf("fr"), langueDeclaree("L'éditeur."))
        assertEquals("la version qui fait foi n'a pas d'avis", 0, nombre(ReperesPageLegale.AVIS))
    }

    @Test
    fun unTexteResteEnFrancaisLeDitEnAnglais() {
        ouvrir("en", FichesAPropos.CONFIDENTIALITE)
        ecran.attendreTexte(DONNEES)
        ecran.attendreTexte("Only available in French.")
        assertEquals(listOf("fr"), langueDeclaree(DONNEES))
        leLienTient()
        assertEquals("aucun lien sans traduction", 0, nombre(ReperesPageLegale.QUI_FAIT_FOI))
    }

    @Test
    fun enFrancaisLaPageEstCelleDAvant() {
        ouvrir("fr", FichesAPropos.CONFIDENTIALITE)
        ecran.attendreTexte(DONNEES)
        leLienTient()
        assertEquals(0, nombre(ReperesPageLegale.AVIS))
        assertEquals(0, nombre(ReperesPageLegale.QUI_FAIT_FOI))
    }

    private companion object {
        const val DONNEES = "Vos données : la CNIL."
    }
}
