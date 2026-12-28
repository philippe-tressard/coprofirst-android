// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import fr.coprofirst.api.modeles.RaisonSuppression
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ce qui part quand on supprime son compte, et ce que l'app lit de la réponse (#772), par le client GÉNÉRÉ. */
class SuppressionEnvoyeeTest {
    private fun banc(contrat: String, vararg reponses: Pair<Int, String>, corps: suspend (ServiceProfil, () -> String) -> Unit) = runTest {
        MockWebServer().use { serveur ->
            serveur.start()
            reponses.forEach { serveur.enqueue(reponseJson(it.first, it.second)) }
            val session = SessionOuverte(
                Installation("https://residence.test", "Les Glycines", versionContrat = contrat),
                SessionsParHote(OkHttpClient()),
                Dispatchers.Unconfined,
            ) { _: AdresseInstallation -> serveur.url("/api").toString() }
            corps(ServiceProfilApi(session)) {
                serveur.takeRequest().let { r -> listOfNotNull(r.method, r.url.encodedPath + (r.url.encodedQuery?.let { "?$it" } ?: ""), r.body?.utf8()?.ifEmpty { null }).joinToString(" ") }
            }
        }
    }

    /** L'installation efface aussitôt : la lecture ET l'envoi l'annoncent, la raison et le commentaire partent. */
    @Test
    fun lEffacementImmediatSAnnonce() = banc(
        VersionContrat.SUPPRESSION_IMMEDIATE.toString(),
        200 to FixturesProfil.ETAT_IMMEDIAT.replace("\"raisons\": [", RAISON_INCONNUE), 201 to FixturesProfil.COMPTE_EFFACE,
    ) { service, recue ->
        val etat = service.etatSuppression()
        assertEquals("GET /api/auth/demande-suppression?effacement_immediat=true", recue())
        assertTrue(etat.immediat)
        assertEquals("un code inconnu ne se propose pas", listOf("Vente", "Départ du locataire", "Autre"), etat.raisons.map { it.libelle })
        assertEquals(IssueSuppression.Efface, service.demanderSuppression(SaisieSuppression("secret", " Je déménage ", RaisonSuppression.VENTE, etat.immediat)))
        assertEquals(
            """POST /api/auth/demande-suppression {"mot_de_passe":"secret","motif":"Je déménage","effacement_immediat":true,"raison":"vente"}""",
            recue(),
        )
    }

    /** Une installation plus ancienne : rien de neuf ne part, et sa réponse est une demande. */
    @Test
    fun rienNeSAnnonceAUneInstallationPlusAncienne() = banc("4.38.0", 200 to FixturesProfil.ETAT_SANS_DEMANDE, 201 to FixturesProfil.DEMANDE) { service, recue ->
        val etat = service.etatSuppression()
        assertEquals("GET /api/auth/demande-suppression", recue())
        assertFalse(etat.immediat)
        assertEquals(IssueSuppression.Demandee, service.demanderSuppression(SaisieSuppression("secret", "", null, etat.immediat)))
        assertEquals("""POST /api/auth/demande-suppression {"mot_de_passe":"secret"}""", recue())
    }

    /** La démonstration accepte le geste et garde le compte : la session reste. */
    @Test
    fun laDemonstrationGardeLeCompte() = banc(VersionContrat.SUPPRESSION_IMMEDIATE.toString(), 201 to FixturesProfil.COMPTE_CONSERVE) { service, _ ->
        assertEquals(IssueSuppression.Conserve, service.demanderSuppression(SaisieSuppression("secret", "", null, true)))
    }

    private companion object {
        /** Une raison qu'une installation plus récente que l'app ajouterait. */
        const val RAISON_INCONNUE = """"raisons": [{"code": "plus_recente", "libelle": "Plus récente"},"""
    }
}
