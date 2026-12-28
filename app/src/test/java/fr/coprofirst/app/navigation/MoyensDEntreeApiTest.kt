// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import fr.coprofirst.app.commun.repondre
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ce qui ouvre le compte sans mot de passe (#758) : ses deux lectures, et la réponse, par leurs routes. */
class MoyensDEntreeApiTest {
    private val serveur = MockWebServer().apply { start() }
    private val service = ServiceCompteApi(
        SessionOuverte(
            Installation("https://residence.exemple.test", "Les Glycines"),
            SessionsParHote(OkHttpClient()),
            Dispatchers.Unconfined,
        ) { _: AdresseInstallation -> serveur.url("/api").toString() },
    )

    @After
    fun arreter() = serveur.close()

    private fun requete() = serveur.takeRequest().let { "${it.method} ${it.url.encodedPath} ${it.body?.utf8().orEmpty()}".trim() }

    @Test
    fun lesPasskeysPuisLesComptesLiesChacunSaReponse() = runTest {
        serveur.repondre(200, FixturesMoyens.PASSKEYS)
        serveur.repondre(200, FixturesMoyens.IDENTITES)
        val moyens = service.moyensDEntree()
        assertEquals("GET /api/auth/passkeys", requete())
        assertEquals("GET /api/auth/identites", requete())
        assertEquals("le même numéro, deux moyens", listOf("passkey-3", "identite-3"), moyens.map { it.cle })
        assertEquals(listOf("Téléphone d'essai", "Google"), moyens.map { it.nom })
        assertEquals("jamais utilisé : pas de date", listOf(true, false), moyens.map { it.utiliseLe != null })

        serveur.repondre(200, FixturesMoyens.compte(aRevoir = false))
        assertEquals(false, service.repondreAuxMoyens("un-secret", mapOf(moyens[0] to true, moyens[1] to false)).moyensARevoir)
        assertEquals(
            """POST /api/auth/moyens-d-entree/revue {"mot_de_passe":"un-secret","garder":[{"genre":"passkey","id":3}],"retirer":[{"genre":"identite","id":3}]}""",
            requete(),
        )
    }

    /** Une liste illisible n'en fait pas une à moitié lue : le serveur refuserait la réponse, et la personne en croirait la moitié. */
    @Test
    fun uneListeIllisibleNeRendRien() = runTest {
        serveur.repondre(200, FixturesMoyens.PASSKEYS)
        serveur.repondre(500, "{}")
        assertTrue(runCatching { service.moyensDEntree() }.exceptionOrNull() is ErreurService)
    }
}
