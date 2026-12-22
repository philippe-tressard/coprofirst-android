// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.session.Authentificateur
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #638 : « Se connecter avec une passkey » — offerte là où l'installation sert les routes
 * (`VersionContrat.PASSKEYS`, contrat 3.20.0), jamais en démonstration ; la passkey présentée,
 * la résidence s'ouvre comme après le mot de passe (le compte lu d'abord, #391).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ParcoursPasskeyTest : BancEntree() {
    private val appareil = Authentificateur { """{"id":"cGs","type":"public-key","response":{}}""" }

    /** La résidence reconnue, servant le contrat `contrat` ; aucun identifiant saisi. */
    private fun TestScope.reconnue(contrat: String, hote: String = "connue.exemple.test") {
        serveur.enqueue(reponseJson(200, """{"site_nom": "Les Glycines", "version_contrat": "$contrat"}"""))
        parcours.entrer()
        parcours.saisir(hote)
        advanceUntilIdle()
    }

    @Test
    fun laPasskeyNEstOfferteQueLaOuLInstallationLaSert() = test {
        reconnue("3.19.0")
        assertFalse("contrat 3.19.0 : pas de passkey", parcours.etat.value.passkeyServie)
        parcours.seConnecterParPasskey(appareil)
        advanceUntilIdle()
        assertEquals("rien ne part", 1, serveur.requestCount)
    }

    @Test
    fun laDemonstrationNOffrePasDePasskey() = test {
        reconnue("3.25.0", "demo.coprofirst.fr")
        assertFalse(parcours.etat.value.passkeyServie)
    }

    @Test
    fun laPasskeyOuvreLaResidenceSansMotDePasse() = test {
        connues.retenir(Installation("https://connue.exemple.test", "Les Glycines"))
        reconnue("3.25.0")
        assertTrue(parcours.etat.value.passkeyServie)
        serveur.enqueue(reponseJson(200, """{"challenge":"ZGVmaQ","rpId":"connue.exemple.test"}""")) // POST /auth/passkeys/connexion/defi
        serveur.enqueue(reponseJson(200, FixturesProfil.MOI)) // POST /auth/passkeys/connexion : le compte, comme le site
        parcours.seConnecterParPasskey(appareil)
        advanceUntilIdle()
        val chemins = List(serveur.requestCount) { serveur.takeRequest().url.encodedPath }
        assertEquals(listOf("/api/config", "/api/auth/passkeys/connexion/defi", "/api/auth/passkeys/connexion", "/api/auth/me"), chemins)
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertFalse(parcours.etat.value.connexionEnCours)
    }

    @Test
    fun renoncerLaisseLaConnexionSansRienDire() = test {
        reconnue("3.25.0")
        serveur.enqueue(reponseJson(200, """{"challenge":"ZGVmaQ","rpId":"connue.exemple.test"}"""))
        parcours.seConnecterParPasskey { null }
        advanceUntilIdle()
        assertEquals(EcranEntree.Connexion, parcours.etat.value.ecran)
        assertFalse(parcours.etat.value.connexionEnCours)
        assertNull(parcours.etat.value.erreurConnexion)
    }

    @Test
    fun unAppareilSansPasskeyLeDit() = test {
        reconnue("3.25.0")
        serveur.enqueue(reponseJson(200, """{"challenge":"ZGVmaQ","rpId":"connue.exemple.test"}"""))
        parcours.seConnecterParPasskey { throw ErreurService.AucunePasskey }
        advanceUntilIdle()
        assertSame(ErreurService.AucunePasskey, parcours.etat.value.erreurConnexion)
        assertFalse(parcours.etat.value.connexionEnCours)
    }
}
