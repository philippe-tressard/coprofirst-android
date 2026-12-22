// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * #638 : l'administrateur inscrit après coprofirst v4.17.0, sans passkey encore
 * (`passkey_a_enregistrer` de GET /auth/me), n'a que « Enregistrer votre passkey » et la
 * déconnexion. « Ouvrir le site » ouvre la page où il l'enregistre ; revenu dans l'app, le
 * compte se relit, le drapeau tombe et la résidence s'ouvre.
 */
@RunWith(AndroidJUnit4::class)
class PasskeyAEnregistrerInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()

    /** Les adresses ouvertes au navigateur. */
    private val ouvertes = mutableListOf<String>()
    private val navigateur = object : UriHandler {
        override fun openUri(uri: String) {
            ouvertes += uri
        }
    }

    /** Le premier plan de l'app, qu'on quitte pour le navigateur et qu'on retrouve. */
    private val premierPlan = object : LifecycleOwner {
        val registre = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registre
    }

    @After
    fun fermer() = serveur.close()

    private fun moi(passkey: Boolean) = FixturesProfil.MOI.replaceFirst("{", """{"passkey_a_enregistrer": $passkey, """)

    /** Les chemins demandés au serveur jusqu'ici (la file des requêtes se vide). */
    private fun chemins() = generateSequence { serveur.serveur.takeRequest(0, TimeUnit.SECONDS) }.map { it.url.encodedPath }.toList()

    /** Connecté, le compte lu avec le drapeau : la porte. */
    private fun jusquALaPorte() {
        ecran.runOnUiThread { premierPlan.registre.currentState = Lifecycle.State.RESUMED }
        ecran.setContent {
            CompositionLocalProvider(LocalUriHandler provides navigateur, LocalLifecycleOwner provides premierPlan) {
                NavigationEntree(serveur.apparence(), serveur.parcours())
            }
        }
        ecran.toucherTexte("Entrer dans ma résidence")
        serveur.residence("Les Glycines")
        ecran.onNodeWithTag(Reperes.RESIDENCE).performTextInput("initiale.exemple.test")
        ecran.attendreTexte("Les Glycines")
        ecran.onNodeWithTag(Reperes.EMAIL).performTextInput("admin@exemple.test")
        ecran.onNodeWithTag(Reperes.MOT_DE_PASSE).performTextInput("un-secret")
        ecran.toucherTag(Reperes.VALIDER)
        serveur.repondre(200) // POST /auth/login
        serveur.repondre(200, moi(passkey = true)) // GET /auth/me : le drapeau
        ecran.toucherTexte("Me connecter à cette adresse")
        ecran.attendreTag(ReperesPortePasskey.OUVRIR_LE_SITE)
    }

    @Test
    fun laPasskeySEnregistreSurLeSiteEtLaResidenceSOuvreAuRetour() {
        jusquALaPorte()
        ecran.attendreTexte("Enregistrer votre passkey")
        ecran.onNodeWithTag(ReperesPorte.DECONNECTER).assertExists()
        assertEquals("pas de « Plus » derrière la porte", 0, ecran.onAllNodes(hasText("Plus")).fetchSemanticsNodes().size)
        chemins()

        ecran.toucherTag(ReperesPortePasskey.OUVRIR_LE_SITE)
        ecran.waitForIdle()
        assertEquals(1, ouvertes.size)
        assertTrue("la page de la passkey, à l'adresse de la résidence : $ouvertes", ouvertes.single().endsWith("/auth/passkey-obligatoire"))
        assertTrue("en HTTPS : $ouvertes", ouvertes.single().startsWith("https://"))

        // Le navigateur au premier plan, puis le retour dans l'app : le compte se relit.
        serveur.repondre(200, moi(passkey = false)) // GET /auth/me relu : le drapeau tombé
        ecran.runOnUiThread { premierPlan.registre.currentState = Lifecycle.State.STARTED }
        ecran.runOnUiThread { premierPlan.registre.currentState = Lifecycle.State.RESUMED }

        ecran.attendreTexte("Rien de neuf")
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasText("Plus")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("le compte relu au retour", "/api/auth/me" in chemins())
    }

    @Test
    fun sansAvoirOuvertLeSiteLeRetourNeRelitRien() {
        jusquALaPorte()
        chemins()
        ecran.runOnUiThread { premierPlan.registre.currentState = Lifecycle.State.STARTED }
        ecran.runOnUiThread { premierPlan.registre.currentState = Lifecycle.State.RESUMED }
        ecran.waitForIdle()
        assertEquals("aucune relecture sans le site ouvert", emptyList<String>(), chemins().filter { it == "/api/auth/me" })
        ecran.onNodeWithTag(ReperesPortePasskey.OUVRIR_LE_SITE).assertExists()
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
