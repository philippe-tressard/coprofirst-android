// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.fil

import fr.coprofirst.app.commun.repondre
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.fil.CibleDuFil
import fr.coprofirst.app.commun.fil.DossierTrouve
import fr.coprofirst.app.commun.fil.ElementDuFil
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

/** Le fil part par SA route du contrat (GET /flux), par le client généré, et ses erreurs se disent. */
class ServiceFilApiTest {
    private val serveur = MockWebServer().apply { start() }
    private val base = { _: AdresseInstallation -> serveur.url("/api").toString() }
    private fun session(contrat: String? = null) = SessionOuverte(
        Installation("https://residence.example.com", "Les Glycines", versionContrat = contrat),
        SessionsParHote(OkHttpClient()),
        Dispatchers.Unconfined,
        base,
    )
    private val service = ServiceFilApi(session())

    @After
    fun arreter() = serveur.close()

    /** #835 : où le mot est trouvé et le passage, un dossier une fois ; un endroit né après cette version garde son passage. */
    @Test
    fun laRechercheDuFilLitLesCorrespondances() = runTest {
        serveur.repondre(200, """[
            {"ticket_id": 5, "ou": "suite", "date": "2026-12-30T10:00:00", "auteur": "Conseil syndical",
             "extrait": [{"texte": "Le plombier confirme une ", "surligne": false}, {"texte": "fuite", "surligne": true}]},
            {"ticket_id": 5, "ou": "titre", "extrait": []},
            {"ticket_id": 2, "ou": "endroit_a_venir", "auteur": " ", "extrait": [{"texte": "fuite", "surligne": true}]}
        ]""")
        val trouves = service.dossiersTrouves("fuite")
        assertEquals("GET /api/tickets/recherche?q=fuite", serveur.takeRequest().let { "${it.method} ${it.url.encodedPath}?${it.url.encodedQuery}" })
        assertEquals(listOf(5 to DossierTrouve.Endroit.Suite, 2 to null), trouves.map { it.id to it.ou })
        assertEquals("Conseil syndical", trouves.first().auteur)
        assertEquals(listOf(DossierTrouve.Morceau("Le plombier confirme une ", false), DossierTrouve.Morceau("fuite", true)), trouves.first().passage)
        assertEquals(null to listOf(DossierTrouve.Morceau("fuite", true)), trouves.last().let { it.auteur to it.passage })
    }

    @Test
    fun leFilSeLitDuContrat() = runTest {
        serveur.repondre(200, """{"delai_recent_jours": 7, "items": [
                 {"type": "ticket_ouvert", "id": "41", "date": "2026-11-15T08:30:00Z", "titre": "Fuite au parking",
                  "detail": "<p>Niveau -1</p>", "badges": ["urgent"], "registre": "urgent", "icon": "", "lien": "/tickets/41",
                  "meta": {"ticket_id": 41, "affaire": {"natures": ["activite"]}}, "me_concerne": true},
                 {"type": "point_conseil", "id": "2", "date": "2026-11-14T17:00:00Z", "titre": "Point avec le syndic"}
               ], "sante": null}""")
        val fil = service.fil()
        assertEquals("GET /api/flux", serveur.takeRequest().let { "${it.method} ${it.url.encodedPath}" })
        assertEquals(listOf("ticket_ouvert:41", "point_conseil:2"), fil.map { it.id })
        assertTrue(fil.first().urgent)
        assertEquals(CibleDuFil.Affaire(41), fil.first().cible)
        assertEquals(CibleDuFil.Resume(null), fil.last().cible)
    }

    /**
     * #423, #409 : le registre SERVI (au plancher) dit l'urgence, au fil comme à la semaine du
     * carnet ; le badge « urgent » d'une affaire ne la recompose jamais.
     */
    @Test
    fun leRegistreServiDitLUrgence() = runTest {
        val corps = """{"delai_recent_jours": 7, "items": [
             {"type": "ticket_ouvert", "id": "41", "date": "2026-11-15T08:30:00Z", "titre": "Fuite au parking",
              "badges": ["urgent"], "registre": "fil", "meta": {"ticket_id": 41}}
           ]}"""
        val service = ServiceFilApi(session(VERSION_CONTRAT_PLANCHER))
        serveur.repondre(200, corps)
        assertFalse(service.fil().single().urgent)
        serveur.repondre(200, corps)
        assertFalse(service.periode(LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-22")).single().urgent)
        serveur.repondre(200, corps.replace("\"registre\": \"fil\"", "\"registre\": \"urgent\""))
        assertTrue(service.fil().single().urgent)
    }

    /** #286 : la semaine du carnet part en jours de Paris (`du`, `au`), et chaque carte garde son jour SERVI. */
    @Test
    fun laPeriodeSeDemandeEtSonJourServiSeGarde() = runTest {
        serveur.repondre(200, """{"delai_recent_jours": 7, "items": [
                 {"type": "ticket_ouvert", "id": "41", "date": "2026-11-16T08:30:00Z", "titre": "Ramonage",
                  "meta": {"ticket_id": 41}, "jour": "2026-11-19"}
               ]}""")
        val semaine = service.periode(LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-22"))
        val requete = serveur.takeRequest()
        assertEquals("/api/flux", requete.url.encodedPath)
        assertEquals("2026-11-16", requete.url.queryParameter("du"))
        assertEquals("2026-11-22", requete.url.queryParameter("au"))
        assertEquals("2026-11-19", semaine.single().jour)
    }

    @Test
    fun unFilSansElementEstVide() = runTest {
        serveur.repondre(200, """{"delai_recent_jours": 7}""")
        assertEquals(emptyList<ElementDuFil>(), service.fil())
    }

    @Test
    fun uneSessionExpireeSeDit() = runTest {
        serveur.repondre(401, "{}")
        serveur.repondre(401, "{}") // POST /auth/refresh refusé (#13)
        try {
            service.fil()
            fail("refusé")
        } catch (e: ErreurService) {
            assertEquals(ErreurService.SessionExpiree, e)
        }
    }
}
