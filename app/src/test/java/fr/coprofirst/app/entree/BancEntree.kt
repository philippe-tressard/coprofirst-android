// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.commun.ChaineGardee
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.session.Connexion
import fr.coprofirst.app.session.Decouverte
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.InstallationsConnues
import fr.coprofirst.app.session.PreuveHote
import fr.coprofirst.app.session.SessionsParHote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.QueueDispatcher
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before

/**
 * Le banc des tests du parcours d'entrée : un serveur local, le parcours qui lui parle, les
 * résidences connues en mémoire. Le serveur répond dans l'ordre de sa file, sauf GET /auth/me,
 * lu sitôt connecté (#391) : il sert [compte], ou 404 — le compte ne se lit pas, la résidence
 * s'ouvre quand même.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class BancEntree {
    protected val serveur = MockWebServer().apply {
        dispatcher = object : QueueDispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.url.encodedPath == "/api/auth/me") reponseJson(compte?.let { 200 } ?: 404, compte ?: "{}") else super.dispatch(request)
        }
    }
    protected val ordonnanceur = StandardTestDispatcher()
    private val stockage = object : ChaineGardee {
        var valeur: String? = null
        override fun lire() = valeur
        override fun ecrire(valeur: String) { this.valeur = valeur }
    }
    protected val connues = InstallationsConnues(stockage)
    protected var preuve = PreuveHote.Declaree

    /** L'installation déclare-t-elle l'app pour ses passkeys (`PreuveHote.passkeysDeclarees`) ? */
    protected var declaree: Boolean? = true

    /** Ce que sert GET /auth/me ; `null` : 404. */
    @Volatile
    protected var compte: String? = null
    protected lateinit var parcours: ParcoursEntree
    protected lateinit var sessions: SessionsParHote

    @Before
    fun preparer() {
        Dispatchers.setMain(ordonnanceur)
        serveur.start()
        construire()
    }

    /** Les secondes de l'appareil, pour la demande confiée au navigateur (#698). */
    protected var secondes = 1_000L

    /** L'état d'instance : il survit à l'app que le système arrête, et reconstruite (`construire`). */
    protected val etatDInstance = object : ChaineGardee {
        var valeur: String? = null
        override fun lire() = valeur
        override fun ecrire(valeur: String) { this.valeur = valeur }
    }

    protected fun construire(avantSortie: suspend () -> Unit = {}, apresSortie: (Installation) -> Unit = {}) {
        // Toute adresse mène au serveur local : seule la base de l'API change.
        val base = { _: Any -> serveur.url("/api").toString() }
        val decouverte = Decouverte(OkHttpClient(), Dispatchers.Unconfined, base)
        sessions = SessionsParHote(OkHttpClient())
        val connexion = Connexion(sessions, Dispatchers.Unconfined, base) { declaree }
        val demande = DemandeNavigateur(etatDInstance) { secondes * 1_000 }
        parcours = ParcoursEntree(
            decouverte, sessions, connexion, connues, baseApi = base, avantSortie = avantSortie, apresSortie = apresSortie, demande = demande,
        ) { preuve }
    }

    @After
    fun ranger() {
        serveur.close()
        Dispatchers.resetMain()
    }

    protected fun residence(nom: String) = serveur.enqueue(reponseJson(200, """{"site_nom": "$nom"}"""))

    protected fun ok() = serveur.enqueue(reponseJson(200, "{}"))

    /** Reconnaît la résidence et remplit les identifiants. */
    protected fun TestScope.pret(hote: String) {
        residence("Les Glycines")
        parcours.entrer()
        parcours.saisir(hote)
        advanceUntilIdle()
        parcours.saisirEmail("a@exemple.test")
        parcours.saisirMotDePasse("secret")
    }

    protected fun test(corps: suspend TestScope.() -> Unit) = runTest(ordonnanceur) { corps() }
}
