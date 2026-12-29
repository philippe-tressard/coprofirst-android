// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.api.modeles.RaisonSuppression
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

/** Ce qui part quand on supprime son compte, et ce que l'app lit de la réponse (#772), par le client GÉNÉRÉ. */
class SuppressionEnvoyeeTest {
    private fun banc(vararg reponses: Pair<Int, String>, corps: suspend (ServiceProfil, () -> String) -> Unit) = runTest {
        MockWebServer().use { serveur ->
            serveur.start()
            reponses.forEach { serveur.enqueue(reponseJson(it.first, it.second)) }
            val session = SessionOuverte(
                Installation("https://residence.test", "Les Glycines", versionContrat = VERSION_CONTRAT_PLANCHER),
                SessionsParHote(OkHttpClient()),
                Dispatchers.Unconfined,
            ) { _: AdresseInstallation -> serveur.url("/api").toString() }
            corps(ServiceProfilApi(session)) {
                serveur.takeRequest().let { r -> listOfNotNull(r.method, r.url.encodedPath + (r.url.encodedQuery?.let { "?$it" } ?: ""), r.body?.utf8()?.ifEmpty { null }).joinToString(" ") }
            }
        }
    }

    /** La lecture ET l'envoi l'annoncent, la raison et le commentaire partent. */
    @Test
    fun lEffacementImmediatSAnnonce() = banc(
        200 to FixturesProfil.ETAT_IMMEDIAT.replace("\"raisons\": [", RAISON_INCONNUE), 201 to FixturesProfil.COMPTE_EFFACE,
    ) { service, recue ->
        val etat = service.etatSuppression()
        assertEquals("GET /api/auth/demande-suppression?effacement_immediat=true", recue())
        assertEquals("un code inconnu ne se propose pas", listOf("Vente", "Départ du locataire", "Autre"), etat.raisons.map { it.libelle })
        assertEquals(IssueSuppression.Efface, service.demanderSuppression(SaisieSuppression("secret", " Je déménage ", RaisonSuppression.VENTE)))
        assertEquals(
            """POST /api/auth/demande-suppression {"mot_de_passe":"secret","effacement_immediat":true,"raison":"vente","motif":"Je déménage"}""",
            recue(),
        )
    }

    /** Une réponse qui ne dit pas l'effacement n'en est jamais un : ni la session fermée, ni « Démonstration ». */
    @Test
    fun uneReponseQuiNeDitPasLEffacementResteUneDemande() = banc(201 to FixturesProfil.DEMANDE) { service, _ ->
        assertEquals(IssueSuppression.Demandee, service.demanderSuppression(SaisieSuppression("secret", "", null)))
    }

    /** La démonstration accepte le geste et garde le compte : la session reste. */
    @Test
    fun laDemonstrationGardeLeCompte() = banc(201 to FixturesProfil.COMPTE_CONSERVE) { service, _ ->
        assertEquals(IssueSuppression.Conserve, service.demanderSuppression(SaisieSuppression("secret", "", null)))
    }

    private companion object {
        /** Une raison qu'une installation plus récente que l'app ajouterait. */
        const val RAISON_INCONNUE = """"raisons": [{"code": "plus_recente", "libelle": "Plus récente"},"""
    }
}
