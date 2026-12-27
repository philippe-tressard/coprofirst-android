// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.validations.ReperesValidations
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #740 (coprofirst#4132) : « Départs », sous la file de l'Espace CS, ouvre la page du site dès que l'installation ferme les
 * comptes des personnes parties ; une installation plus ancienne n'en dit rien.
 */
@RunWith(AndroidJUnit4::class)
class DepartsAuSiteInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }
    private val ouvertes = mutableListOf<String>()
    private val navigateur = object : UriHandler {
        override fun openUri(uri: String) {
            ouvertes += uri
        }
    }

    @After
    fun fermer() {
        // La suite partage le processus : un anglais resté ici parlerait dans les tests suivants.
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        serveur.close()
    }

    private fun ouvrir(contrat: String, langue: String = LangueDeLInterface.FRANCAIS) {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat)))
        val parlant = LangueAppliquee.envelopper(InstrumentationRegistry.getInstrumentation().targetContext, langue)
        ecran.setContent {
            CompositionLocalProvider(LocalContext provides parlant, LocalUriHandler provides navigateur) { ThemeCoproFirst { EcranEspaceCS(contexte) } }
        }
        ecran.attendreTag(ReperesValidations.compte(501)) // la file est lue : ce qui manque manque vraiment
    }

    private fun ouvreLaPageDuSite(langue: String, titre: String, geste: String) {
        ouvrir(VersionContrat.DEPARTS.toString(), langue)
        ecran.amener(hasText(titre) and isHeading())
        ecran.attendreTexte(geste)
        ecran.toucherTag(ReperesEspaceCS.DEPARTS_SITE)
        assertEquals(listOf("https://residence.test/espace-cs"), ouvertes)
        assertTrue("aucune route des départs n'est appelée", residence.recues.none { "/departs" in it })
    }

    @Test
    fun enFrancais() = ouvreLaPageDuSite("fr", "Départs", "Voir ces comptes, en garder un ouvert ou le fermer plus tôt se fait sur le site.")

    @Test
    fun enAnglais() = ouvreLaPageDuSite("en", "Departures", "Viewing these accounts, keeping one open or closing it sooner is done on the site.")

    @Test
    fun uneInstallationPlusAncienneNEnDitRien() {
        ouvrir(VERSION_CONTRAT_PLANCHER)
        assertTrue(ecran.onAllNodes(hasTestTag(ReperesEspaceCS.DEPARTS_SITE)).fetchSemanticsNodes().isEmpty())
        assertTrue(ecran.onAllNodes(hasText("Départs")).fetchSemanticsNodes().isEmpty())
    }
}
