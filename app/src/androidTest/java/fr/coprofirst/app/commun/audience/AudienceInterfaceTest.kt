// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.audience

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.NavigationEntree
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.entree.entrerDansLaResidence
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.navigation.ouvrirLaPageDePlus
import fr.coprofirst.app.session.audience.AppareilAudience
import fr.coprofirst.app.session.audience.MesureAudience
import fr.coprofirst.app.session.audience.ServiceAudienceApi
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La mesure d'audience branchée (#144), comme l'iOS : deux pages ouvertes, l'app passe en
 * arrière-plan, et le lot part au serveur local avec le canal `android` ; refusée par un « Non »
 * d'avant « Non, anonyme » (#769), rien ne part.
 */
@RunWith(AndroidJUnit4::class)
class AudienceInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()
    private val lots = CopyOnWriteArrayList<String>()

    /** Le cycle de vie de l'app, tenu par le test : `ON_STOP` est le passage en arrière-plan. */
    private val appli = object : LifecycleOwner {
        val registre = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registre
    }

    private fun residence(refus: Boolean) = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val chemin = request.url.encodedPath
            return when {
                chemin.endsWith("/config") -> reponseJson(200, """{"site_nom": "Les Glycines", "version_contrat": "$VERSION_CONTRAT_PLANCHER"}""")
                chemin.endsWith("/auth/login") -> reponseJson(200, "{}")
                chemin.endsWith("/auth/me") ->
                    reponseJson(200, FixturesProfil.MOI.replace("\"opt_out_telemetrie\": false", "\"opt_out_telemetrie\": $refus, \"telemetrie_muette\": $refus"))
                chemin.endsWith("/telemetry/collect") -> {
                    lots += request.body?.utf8().orEmpty()
                    MockResponse.Builder().code(204).build()
                }
                else -> reponseJson(404, """{"detail": "Introuvable."}""")
            }
        }
    }

    /** Ouvre la résidence, la première page de la barre, puis le Profil ; et passe en arrière-plan. */
    private fun deuxPagesPuisArrierePlan(refus: Boolean) {
        serveur.serveur.dispatcher = residence(refus)
        val mesure = MesureAudience(
            ServiceAudienceApi { AppareilAudience.TABLETTE },
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
        ecran.runOnUiThread { appli.registre.currentState = Lifecycle.State.RESUMED }
        ecran.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides appli) {
                NavigationEntree(serveur.apparence(), serveur.parcours(), mesure)
            }
        }
        ecran.entrerDansLaResidence("residence.exemple.test", "Les Glycines")
        ecran.ouvrirLaPageDePlus("profil")
        ecran.attendreTexte("Camille EXEMPLE")
        ecran.runOnUiThread { appli.registre.currentState = Lifecycle.State.CREATED }
    }

    @After
    fun fermer() = serveur.close()

    @Test
    fun lesPagesVuesPartentEnArrierePlanAvecLeCanalAndroid() {
        deuxPagesPuisArrierePlan(refus = false)
        ecran.waitUntil(DELAI_MS) { lots.isNotEmpty() }
        val lot = lots.joinToString()
        assertTrue(lot, "\"canal\":\"android\"" in lot.replace(" ", ""))
        assertTrue(lot, "\"appareil\":\"tablette\"" in lot.replace(" ", ""))
        assertTrue(lot, "\"/profil\"" in lot)
        assertTrue(lot, "\"view\"" in lot)
    }

    @Test
    fun refuseeAvantLeNonAnonymeRienNePart() {
        deuxPagesPuisArrierePlan(refus = true)
        // Le même délai que le cas précédent : un envoi aurait eu le temps de partir.
        Thread.sleep(ATTENTE_MS)
        ecran.waitForIdle()
        assertTrue(lots.joinToString(), lots.isEmpty())
    }

    private companion object {
        const val DELAI_MS = 10_000L
        const val ATTENTE_MS = 3_000L
    }
}
