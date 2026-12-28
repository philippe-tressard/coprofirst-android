// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.session.Installation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import mockwebserver3.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Le parcours d'entrée à la sortie : se déconnecter, tout oublier, sur les choix de l'iOS (#535 : sortis de ParcoursEntreeTest). */
@OptIn(ExperimentalCoroutinesApi::class)
class SortieEntreeTest : BancEntree() {
    @Test
    fun oublierToutRevientALAccueilCommeNeuve() = test {
        connues.retenir(Installation("https://connue.exemple.test", "Connue"))
        pret("connue.exemple.test")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        ok() // POST /auth/logout
        parcours.oublierTout()
        advanceUntilIdle()
        assertEquals(EtatEntree(), parcours.etat.value)
        assertEquals(emptyList<Installation>(), connues.liste)
    }

    /**
     * #177 : comme `Parcours.oublierTout` de l'iOS, CHAQUE résidence connue reçoit POST
     * /auth/logout — pas seulement l'ouverte —, et l'écran n'a rien à dire quand toutes répondent.
     */
    @Test
    fun oublierToutFermeLaSessionDeChaqueResidence() = test {
        connues.retenir(Installation("https://autre.exemple.test", "Autre"))
        connues.retenir(Installation("https://connue.exemple.test", "Connue"))
        pret("connue.exemple.test")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        ok() // POST /auth/logout, la résidence ouverte
        ok() // POST /auth/logout, l'autre
        parcours.oublierTout()
        advanceUntilIdle()
        val sorties = List(serveur.requestCount) { serveur.takeRequest().url.encodedPath }.filter { it.endsWith("/auth/logout") }
        assertEquals(2, sorties.size)
        assertNull(parcours.etat.value.avisSortie)
    }

    /** #177 : une résidence qui ne répond pas est dite (« Certaines résidences n'ont pas répondu… ») ; tout est effacé quand même. */
    @Test
    fun oublierToutDitLesResidencesInjoignables() = test {
        connues.retenir(Installation("https://autre.exemple.test", "Autre"))
        connues.retenir(Installation("https://connue.exemple.test", "Connue"))
        serveur.enqueue(MockResponse.Builder().code(503).build())
        ok()
        parcours.oublierTout()
        advanceUntilIdle()
        assertEquals(AvisSortie.ResidencesInjoignables, parcours.etat.value.avisSortie)
        assertEquals(emptyList<Installation>(), connues.liste)
    }

    /** #177 : une session déjà morte côté serveur (401) n'est pas un serveur injoignable. */
    @Test
    fun seDeconnecterSurUneSessionDejaMorteNeDitRien() = test {
        connues.retenir(Installation("https://connue.exemple.test", "Connue"))
        pret("connue.exemple.test")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        serveur.enqueue(reponseJson(401))
        parcours.deconnecter()
        advanceUntilIdle()
        assertNull(parcours.etat.value.avisSortie)
    }

    /** #177 : un serveur injoignable à la déconnexion est dit sur l'écran de connexion ; la connexion suivante l'efface. */
    @Test
    fun seDeconnecterSansReponseLeDitPuisLaConnexionLEfface() = test {
        connues.retenir(Installation("https://connue.exemple.test", "Connue"))
        pret("connue.exemple.test")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        serveur.enqueue(MockResponse.Builder().code(503).build())
        parcours.deconnecter()
        advanceUntilIdle()
        assertEquals(AvisSortie.SessionInjoignable, parcours.etat.value.avisSortie)
        pret("connue.exemple.test")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertNull("une connexion réussie efface l'avis", parcours.etat.value.avisSortie)
    }

    /**
     * #772 : le compte effacé, l'app revient à la connexion de la résidence et le dit ; rien ne part de plus, le courriel et les
     * rôles s'oublient, la résidence reste connue. Un refus tardif d'une requête en vol ne le remplace pas.
     */
    @Test
    fun leCompteSupprimeRevientALaConnexionEtLeDit() = test {
        val fermees = mutableListOf<String>()
        connues.retenir(Installation("https://connue.exemple.test", "Les Glycines"))
        construire(apresSortie = { fermees += it.nom })
        pret("connue.exemple.test")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        val ouverte = parcours.etat.value.ouverte!!
        parcours.noterRoles(ouverte, "locataire", emptyList())
        val envoyees = serveur.requestCount
        parcours.compteSupprime()
        sessions.signalerRefus(ouverte.adresse!!)
        advanceUntilIdle()
        val etat = parcours.etat.value
        assertEquals(EcranEntree.Connexion, etat.ecran)
        assertEquals(AvisSortie.CompteSupprime, etat.avisSortie)
        assertNull("la session n'a pas expiré : le compte est supprimé", etat.erreurConnexion)
        assertNull(etat.ouverte)
        assertEquals("connue.exemple.test", etat.saisie)
        assertEquals("", etat.email)
        assertNull(connues.identifiant(ouverte))
        assertNull(connues.roles(ouverte))
        assertEquals(listOf(ouverte.url), connues.liste.map { it.url })
        assertEquals(listOf(ouverte.nom), fermees)
        assertEquals("aucune requête de plus", envoyees, serveur.requestCount)
    }
}
