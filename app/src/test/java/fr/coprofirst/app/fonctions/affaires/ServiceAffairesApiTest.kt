// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import fr.coprofirst.app.commun.MainDuDossier
import fr.coprofirst.app.commun.CibleSignalement
import fr.coprofirst.app.commun.masquages.AuteurAMasquer
import fr.coprofirst.app.commun.perimetres.Perimetre
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Chaque lecture et chaque geste part par SA route du contrat, par le client généré. */
class ServiceAffairesApiTest {
    private val serveur = MockWebServer().apply { start() }
    private val session = SessionOuverte(
        Installation("https://residence.exemple.test", "Les Glycines"),
        SessionsParHote(OkHttpClient()),
        Dispatchers.Unconfined,
        { _: AdresseInstallation -> serveur.url("/api").toString() },
    )
    private val service = ServiceAffairesApi(session)
    private val recues = mutableListOf<String>()

    @After
    fun arreter() = serveur.close()

    /** Le serveur répond par route ; ce qui n'est pas prévu répond 404. */
    private fun routes(vararg reponses: Pair<String, Pair<Int, String>>) {
        val table = reponses.toMap()
        serveur.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val cle = "${request.method} ${request.url.encodedPath}"
                synchronized(recues) { recues += "$cle ${request.body?.utf8().orEmpty()}".trim() }
                val (code, corps) = table[cle] ?: (404 to """{"detail": "Introuvable"}""")
                return reponseJson(code, corps)
            }
        }
    }

    @Test
    fun laListeEtLesReferentielsSeLisentDuContrat() = runTest {
        routes(
            "GET /api/tickets" to (200 to "[${ticket(3, archivee = true)}, ${ticket(4, colonne = "\"cs\"")}]"),
            "GET /api/tickets/referentiels" to (200 to REFERENTIELS),
        )
        val affaires = service.affaires()
        assertEquals(listOf(3, 4), affaires.map { it.id })
        assertTrue(affaires[0].archivee)
        assertEquals("cs", affaires[1].colonne)
        assertEquals("Bât. A", affaires[1].lieu)
        assertEquals(listOf("Ascenseurs du Parc"), affaires[1].prestataires)
        val r = service.referentiels()
        assertEquals(listOf("cs", "termine"), r.colonnes.map { it.id })
        assertEquals("résolu", r.statutPourColonne("termine")?.code)
    }

    /** Le nombre de suites se lit tel que servi (coprofirst#3853) ; absent d'une installation plus ancienne : 0. */
    @Test
    fun leNombreDeSuitesSeLitTelQueServi() = runTest {
        val tickets = listOf(ticket(3), ticket(4, suites = """, "nombre_suites": 0"""),
            ticket(5, suites = """, "nombre_suites": 1"""), ticket(6, suites = """, "nombre_suites": 12"""))
        routes("GET /api/tickets" to (200 to tickets.joinToString(prefix = "[", postfix = "]")))
        assertEquals(listOf(0, 0, 1, 12), service.affaires().map { it.suites })
    }

    /** Qui a la main se lit tel que servi (#714) ; vide, le dossier n'est chez personne. */
    @Test
    fun quiALaMainSeLitTelQueServi() = runTest {
        val tickets = listOf(ticket(3, main = ""), ticket(4, main = "Syndic", suites = """, "prestataires_en_main": """""),
            ticket(5, main = "Prestataire", suites = """, "prestataires_en_main": "Ascenseurs du Parc", "fusionnee": true"""),
            ticket(6, categorie = "actualite", main = "Résolu", suites = """, "suivi_actualite": "résolu""""))
        routes("GET /api/tickets" to (200 to tickets.joinToString(prefix = "[", postfix = "]")))
        assertEquals(
            listOf(
                MainDuDossier("", "ouvert"), MainDuDossier("Syndic", "ouvert"), MainDuDossier("Prestataire", "ouvert", "Ascenseurs du Parc", fusionnee = true),
                MainDuDossier("Résolu", "résolu"),
            ),
            service.affaires().map { it.main },
        )
    }

    @Test
    fun laRechercheRendLesIdentifiantsSansDoublon() = runTest {
        routes("GET /api/tickets/recherche" to (200 to """[{"ticket_id": 5, "ou": "titre"}, {"ticket_id": 2, "ou": "suite"}, {"ticket_id": 5, "ou": "message"}]"""))
        assertEquals(listOf(5, 2), service.rechercher("fuite"))
        assertTrue(recues.single().startsWith("GET /api/tickets/recherche"))
    }

    @Test
    fun meConcerneSeTaitSurUnEchec() = runTest {
        routes("GET /api/lots/mes-perimetres" to (500 to "{}"))
        assertEquals(false, service.offrirMeConcerne())
        routes("GET /api/lots/mes-perimetres" to (200 to """{"batiments": ["bat-a"], "desservis": []}"""))
        assertEquals(true, service.offrirMeConcerne())
    }

    @Test
    fun deplacerEstUneSuiteDEtatQuiNAvertitPersonne() = runTest {
        routes("POST /api/tickets/4/evolutions" to (201 to EVOLUTION))
        service.deplacer(4, "résolu")
        val corps = recues.single()
        assertTrue(corps, corps.startsWith("POST /api/tickets/4/evolutions"))
        assertTrue(corps, "\"type\":\"etat\"" in corps && "\"nouveau_statut\":\"résolu\"" in corps && "\"notifier\":false" in corps)
    }

    @Test
    fun archiverPoseArchiveManuel() = runTest {
        routes("PATCH /api/tickets/4" to (200 to ticket(4, archivee = true)))
        val lue = service.archiver(4)
        // Rien d'autre ne part : un null envoyé serait appliqué (les affaires liées, #99).
        assertEquals("PATCH /api/tickets/4 {\"archive_manuel\":true}", recues.single())
        assertTrue(lue.archivee)
    }

    @Test
    fun creerEnvoieLaSaisieEnHtmlDuSite() = runTest {
        routes("POST /api/tickets" to (201 to ticket(9)))
        val creee = service.creer(SaisieAffaire("panne", " Fuite ", "Au local\n<vélos>", urgente = true, perimetre = "bat-a"))
        assertEquals(9, creee.id)
        val corps = recues.single()
        assertTrue(corps, "\"titre\":\"Fuite\"" in corps && "\"categorie\":\"panne\"" in corps && "\"urgente\":true" in corps)
        assertTrue(corps, "\"perimetre_cible\":[\"bat-a\"]" in corps && "&lt;vélos&gt;" in corps)
    }

    @Test
    fun lesGestesDeLaFichePartentParLeursRoutes() = runTest {
        routes(
            "POST /api/tickets/4/messages" to (201 to """{"id": 1, "ticket_id": 4, "contenu": "<p>Merci</p>", "interne": false, "cree_le": "2026-11-05T10:00:00Z"}"""),
            "POST /api/tickets/4/evolutions" to (201 to EVOLUTION),
            "PATCH /api/tickets/4" to (200 to ticket(4)),
            "GET /api/perimetres" to (200 to "[]"),
        )
        service.repondre(4, " Merci ")
        service.ajouterSuite(4, SaisieSuite("ouvert", contenu = "Vu"))
        service.ajouterSuite(4, SaisieSuite("ouvert", statut = "en_cours"))
        service.regler(4, TablesAffaires.options.first { it.cle == "epingle" }, true)
        service.regler(4, TablesAffaires.options.first { it.cle == "urgente" }, false)
        assertEquals(emptyList<Perimetre>(), service.perimetres())
        assertTrue(recues[0], recues[0].startsWith("POST /api/tickets/4/messages") && "\"contenu\":\"<p>Merci</p>\"" in recues[0])
        assertTrue(recues[1], "\"type\":\"commentaire\"" in recues[1] && champ(recues[1], "nouveau_statut") == null)
        assertTrue(recues[2], "\"type\":\"etat\"" in recues[2] && "\"nouveau_statut\":\"en_cours\"" in recues[2] && champ(recues[2], "contenu") == null)
        assertTrue(recues[3], "\"epingle\":true" in recues[3])
        assertTrue(recues[4], "\"urgente\":false" in recues[4])
    }

    @Test
    fun corrigerUneSuiteLitCeQueLAffaireNAPasSuivi() = runTest {
        val nonSuivie = EVOLUTION.replace("\"ancien_statut\"", "\"affaire_suivie\": false, \"affaire_suivie_libelle\": \"L'affaire a avancé depuis.\", \"etat_propose\": \"ouvert\", \"ancien_statut\"")
        routes(
            "PATCH /api/tickets/4/evolutions/11" to (200 to nonSuivie),
            "DELETE /api/tickets/4/evolutions/11" to (204 to ""),
        )
        val issue = service.corrigerSuite(4, 11, CorrectionSuite(suivi = CorrectionSuite.Suivi("etat", "en_cours")))
        assertEquals(IssueCorrection("L'affaire a avancé depuis.", "ouvert", null), issue)
        assertTrue(recues[0], "\"type\":\"etat\"" in recues[0] && "\"nouveau_statut\":\"en_cours\"" in recues[0] && champ(recues[0], "contenu") == null)
        service.supprimerSuite(4, 11)
        assertTrue(recues[1], recues[1].startsWith("DELETE /api/tickets/4/evolutions/11"))
    }

    /** #281 : SON message se corrige (le texte seul, écrit comme le site) et se supprime, par les routes du contrat. */
    @Test
    fun sonMessageSeCorrigeEtSeSupprime() = runTest {
        routes(
            "PATCH /api/tickets/4/messages/41" to (200 to MESSAGE),
            "DELETE /api/tickets/4/messages/41" to (204 to ""),
        )
        service.corrigerMessage(4, 41, " Merci,\nà jeudi ")
        assertEquals("PATCH /api/tickets/4/messages/41 {\"contenu\":\"<p>Merci,<br>à jeudi</p>\"}", recues[0])
        service.supprimerMessage(4, 41)
        assertTrue(recues[1], recues[1].startsWith("DELETE /api/tickets/4/messages/41"))
    }

    /** #282 : signaler une affaire ou une suite, masquer et démasquer un auteur — par le client généré, greffe comprise. */
    @Test
    fun signalerEtMasquerPartentParLeursRoutes() = runTest {
        routes(
            "POST /api/signalements" to (201 to "{}"),
            "GET /api/masquages" to (200 to """[{"auteur_id": 31, "auteur": "Dominique EXEMPLE", "cree_le": "2026-11-12T18:30:00Z"}]"""),
            "POST /api/masquages" to (201 to """{"auteur_id": 31, "auteur": "Dominique EXEMPLE", "cree_le": "2026-11-18T20:00:00Z"}"""),
            "DELETE /api/masquages/31" to (204 to ""),
        )
        service.signalerAuConseil(CibleSignalement.affaire(4), "Propos blessants")
        assertTrue(recues[0], recues[0].startsWith("POST /api/signalements ") && "\"cible_type\":\"affaire\"" in recues[0] &&
            "\"cible_id\":4" in recues[0] && "\"motif\":\"Propos blessants\"" in recues[0])
        service.signalerAuConseil(CibleSignalement.suite(11), "Hors sujet")
        assertTrue(recues[1], "\"cible_type\":\"suite\"" in recues[1] && "\"cible_id\":11" in recues[1])
        assertEquals(listOf(31 to "Dominique EXEMPLE"), service.masques().map { it.auteurId to it.auteur })
        service.masquer(AuteurAMasquer(31, "Dominique EXEMPLE"))
        assertEquals("POST /api/masquages {\"auteur_id\":31}", recues[3])
        service.demasquer(31)
        assertTrue(recues[4], recues[4].startsWith("DELETE /api/masquages/31"))
    }

    @Test
    fun enregistrerNEnvoieQueLesChampsChanges() = runTest {
        routes("PATCH /api/tickets/4" to (200 to ticket(4)))
        service.enregistrer(4, EditionAffaire(titre = "Fuite d'eau", perimetres = emptyList()))
        assertEquals("PATCH /api/tickets/4 {\"titre\":\"Fuite d'eau\",\"perimetre_cible\":[]}", recues.single())
    }

    /** #182 : les prestataires d'une affaire partent par `prestataire_ids`, dans l'ordre. */
    @Test
    fun lesPrestatairesPartentParLeursIdentifiants() = runTest {
        routes("PATCH /api/tickets/4" to (200 to ticket(4)))
        service.enregistrer(4, EditionAffaire(prestataires = listOf(5, 3)))
        assertEquals("PATCH /api/tickets/4 {\"prestataire_ids\":[5,3]}", recues.single())
    }

    @Test
    fun unRefusDuServeurDitSaPhrase() = runTest {
        routes("PATCH /api/tickets/4" to (403 to """{"detail": "Seul le conseil syndical peut archiver."}"""))
        try {
            service.archiver(4)
            fail("refus attendu")
        } catch (e: ErreurService.Refus) {
            assertEquals("Seul le conseil syndical peut archiver.", e.phraseServie)
        }
    }

    @Test
    fun laFicheLitSesRubriquesEtTolereLesComptesRendusIllisibles() = runTest {
        routes(
            "GET /api/tickets/4" to (200 to ticket(4, close = true)),
            "GET /api/tickets/4/evolutions" to (200 to "[$EVOLUTION]"),
            "GET /api/tickets/4/messages" to (200 to """[{"id": 9, "ticket_id": 4, "contenu": "<p>Merci</p>", "interne": false, "cree_le": "2026-11-05T10:00:00Z", "est_auteur": true}]"""),
            "GET /api/tickets/referentiels" to (200 to REFERENTIELS),
            "GET /api/points-conseil/affaires/4" to (500 to "{}"),
            "GET /api/tickets/4/synthese" to (200 to """{"synthese": {"id": 1, "ticket_id": 4, "statut": "validee", "synthese": "<p>Réparé</p>"}}"""),
        )
        val fiche = service.affaire(4)
        assertEquals("A-0004", fiche.numero)
        assertEquals(1, fiche.suites.size)
        assertEquals("Ouvert →\u00A0Résolu", fiche.suites.single().changementDEtat(fiche.referentiels))
        assertTrue(fiche.messages.single().deMoi)
        assertNull(fiche.comptesRendus)
        assertEquals(true, fiche.synthese?.validee)
    }

    @Test
    fun uneActualiteNeLitPasDeMessages() = runTest {
        routes(
            "GET /api/tickets/4" to (200 to ticket(4, categorie = "actualite")),
            "GET /api/tickets/4/evolutions" to (200 to "[]"),
            "GET /api/tickets/referentiels" to (200 to REFERENTIELS),
            "GET /api/points-conseil/affaires/4" to (200 to "[]"),
        )
        val fiche = service.affaire(4)
        assertTrue(fiche.estActualite)
        assertTrue(recues.none { it.contains("/messages") })
    }

    /**
     * #412 : `agenda_propose` (au plancher depuis #409) se lit à son défaut (faux) quand il est
     * absent ; le rendez-vous garde ses instants UTC, suffixés `Z` (ce
     * que la v3.128.0 sert) ou sans fuseau.
     */
    @Test
    fun lAgendaProposeSeLitEtLeRendezVousGardeSesInstants() = runTest {
        val fiche = { corps: String ->
            routes(
                "GET /api/tickets/4" to (200 to corps),
                "GET /api/tickets/4/evolutions" to (200 to "[]"),
                "GET /api/tickets/4/messages" to (200 to "[]"),
                "GET /api/tickets/referentiels" to (200 to REFERENTIELS),
                "GET /api/points-conseil/affaires/4" to (200 to "[]"),
            )
        }
        fiche(ticket(4))
        assertEquals(false, service.affaire(4).agendaPropose)
        fiche(ticket(4).trimEnd().removeSuffix("}") + ", \"agenda_propose\": true}")
        assertEquals(true, service.affaire(4).agendaPropose)
        for (servi in listOf("2026-12-20T23:30:00Z", "2026-12-20T23:30:00")) {
            fiche(ticket(4, suites = """, "a_confirmer_le": "$servi""""))
            assertEquals("à confirmer depuis (#779)", Instant.parse("2026-12-20T23:30:00Z"), service.affaire(4).aConfirmerLe)
        }

        listOf("2027-01-14T17:30:00Z" to "2027-01-14T18:30:00Z", "2027-01-14T17:30:00" to "2027-01-14T18:30:00").forEach { (debut, fin) ->
            routes(
                "GET /api/tickets/4/agenda" to (
                    200 to """{"uid": "affaire-4@residence.exemple.test", "titre": "AG", "debut": "$debut", "fin": "$fin",
                    "lieu": "1 rue des Glycines", "description": "", "lien": "https://residence.exemple.test/tickets/4",
                    "liens": {"google": "g", "outlook": "o", "microsoft365": "m", "yahoo": "y"}}"""
                    ),
            )
            val rdv = service.agenda(4)
            assertEquals(Instant.parse("2027-01-14T17:30:00Z"), rdv.debut)
            assertEquals(Instant.parse("2027-01-14T18:30:00Z"), rdv.fin)
            assertEquals("https://residence.exemple.test/tickets/4", rdv.notes)
        }
    }

    /**
     * #500 (coprofirst#3389, v3.150.0) : l'état d'une affaire arrive dans la langue de la requête.
     * L'app l'affiche TEL QUE SERVI — liste, fiche, Suite, issue d'une correction — même quand les
     * référentiels, servis à part, parlent encore français (v3.150.0 et v3.150.1, avant coprofirst#3392) :
     * le libellé servi passe devant eux, aucune table de l'app ne le remplace.
     */
    @Test
    fun lEtatServiEnAnglaisSAfficheTelQuel() = runTest {
        val anglaise = ticket(4, statutLibelle = "Open", categorieLibelle = "Fault")
        val suite = EVOLUTION.replace("\"nouveau_statut_libelle\": \"\"", "\"nouveau_statut_libelle\": \"Resolved\"")
        val corrigee = suite.replace(
            "\"etat_propose_libelle\": \"\"",
            "\"affaire_suivie\": false, \"affaire_suivie_libelle\": \"The matter has moved on.\", \"etat_propose\": \"résolu\", \"etat_propose_libelle\": \"Resolved\"",
        )
        routes(
            "GET /api/tickets" to (200 to "[$anglaise]"),
            "GET /api/tickets/4" to (200 to anglaise),
            "GET /api/tickets/4/evolutions" to (200 to "[$suite]"),
            "GET /api/tickets/4/messages" to (200 to "[]"),
            "GET /api/tickets/referentiels" to (200 to REFERENTIELS),
            "GET /api/points-conseil/affaires/4" to (200 to "[]"),
            "PATCH /api/tickets/4/evolutions/11" to (200 to corrigee),
        )
        val affaire = service.affaires().single()
        assertEquals("Open" to "Fault", affaire.statutLibelle to affaire.categorieLibelle)
        val fiche = service.affaire(4)
        assertEquals("Open", fiche.etat?.libelle)
        // L'ancien état se lit aux référentiels, qu'un serveur antérieur à v3.150.2 sert en français.
        assertEquals("Ouvert →\u00A0Resolved", fiche.suites.single().changementDEtat(fiche.referentiels))
        val issue = service.corrigerSuite(4, 11, CorrectionSuite(suivi = CorrectionSuite.Suivi("etat", "en_cours")))
        assertEquals("Resolved", fiche.referentiels.libelle("résolu", issue?.etatProposeLibelle))
    }

    /**
     * #512 (coprofirst#3392, v3.150.2) : les référentiels arrivent eux aussi dans la langue de la requête.
     * Colonnes du Kanban (libellé et forme courte), états, catégories et leur description, options
     * « Suivi » et ancien état d'une Suite : tout se lit tel que servi, aucune traduction de l'app.
     */
    @Test
    fun lesReferentielsServisEnAnglaisSAffichentTelsQuels() = runTest {
        val anglais = REFERENTIELS.replace("\"Panne\", \"emoji\": \"🛠️\", \"description\": \"\"", "\"Fault\", \"emoji\": \"🛠️\", \"description\": \"Something broken\"")
            .replace("\"Ouvert\"", "\"Open\"").replace("\"Résolu\"", "\"Resolved\"")
            .replace("\"CS (en cours)\", \"libelle_court\": \"CS\"", "\"Board (ongoing)\", \"libelle_court\": \"Board\"")
            .replace("\"Terminé\", \"libelle_court\": \"Terminé\"", "\"Done\", \"libelle_court\": \"Done\"")
        val suite = EVOLUTION.replace("\"nouveau_statut_libelle\": \"\"", "\"nouveau_statut_libelle\": \"Resolved\"")
        val affaire = ticket(4, statutLibelle = "Open", categorieLibelle = "Fault")
        routes(
            "GET /api/tickets/referentiels" to (200 to anglais),
            "GET /api/tickets" to (200 to "[$affaire]"),
            "GET /api/tickets/4" to (200 to affaire),
            "GET /api/tickets/4/evolutions" to (200 to "[$suite]"),
            "GET /api/tickets/4/messages" to (200 to "[]"),
            "GET /api/points-conseil/affaires/4" to (200 to "[]"),
        )
        val r = service.referentiels()
        assertEquals(listOf("Board (ongoing)" to "Board", "Done" to "Done"), r.colonnes.map { it.libelle to it.libelleCourt })
        assertEquals(listOf("Open", "Resolved"), r.statuts.map { it.libelle })
        assertEquals("Fault" to "Something broken", r.categorie("panne")?.let { it.libelle to it.description })
        assertEquals(listOf("Open"), OptionDeSuivi.presentes(service.affaires(), r.statuts).map { it.libelle })
        val fiche = service.affaire(4)
        assertEquals("Open →\u00A0Resolved", fiche.suites.single().changementDEtat(fiche.referentiels))
    }

    /**
     * coprofirst#3733 : la proposition de reclassement se lit pour un dossier Bug ; un 200 qui porte `null` ou une erreur la taisent sans emporter la fiche.
     */
    @Test
    fun laPropositionDeReclassementSeLitDUnDossierBug() = runTest {
        suspend fun fiche(categorie: String, reponse: Pair<Int, String>): DetailAffaire {
            routes(
                "GET /api/tickets/4" to (200 to ticket(4, categorie = categorie)),
                "GET /api/tickets/4/evolutions" to (200 to "[]"), "GET /api/tickets/4/messages" to (200 to "[]"),
                "GET /api/points-conseil/affaires/4" to (200 to "[]"), "GET /api/tickets/4/reclassement" to reponse,
            )
            synchronized(recues) { recues.clear() }
            return service.affaire(4)
        }
        val lue = fiche("bug", 200 to PROPOSITION).reclassement
        assertEquals("question", lue?.categorie)
        assertEquals("Question", lue?.libelle)
        assertEquals("Tous les résidents", lue?.lecture?.titre)
        assertNull("un 200 qui porte null", fiche("bug", 200 to "null").reclassement)
        assertNull("une erreur tait l'encart", fiche("bug", 500 to "{}").reclassement)
        assertEquals("la fiche reste lue", "A-0004", fiche("bug", 500 to "{}").numero)
        assertNull(fiche("panne", 200 to PROPOSITION).reclassement)
        assertTrue("hors d'un dossier Bug : aucun appel", recues.none { it.contains("/reclassement") })
    }

    @Test
    fun laDecisionPartParSaRouteEtUnSecondToucherEstRefuse() = runTest {
        routes("POST /api/tickets/4/reclassement" to (200 to ticket(4, categorie = "question")))
        service.decider(4, accepter = true)
        service.decider(4, accepter = false)
        val envoyees = recues.filter { it.startsWith("POST /api/tickets/4/reclassement") }
        assertEquals(listOf("true", "false"), envoyees.map { champ(it, "accepter") })
        assertEquals("le seul champ du corps", listOf(setOf("accepter")), envoyees.take(1).map {
            Json.parseToJsonElement(it.substringAfter(' ').substringAfter(' ')).jsonObject.keys
        })
        // Plus rien à trancher (un second toucher) : le 404 et sa phrase servie, que l'avis dira.
        routes("POST /api/tickets/4/reclassement" to (404 to """{"detail": "Aucun reclassement n'est proposé pour ce dossier"}"""))
        try {
            service.decider(4, accepter = true)
            fail("plus de proposition : 404")
        } catch (e: ErreurService.Refus) {
            assertEquals(404, e.statut)
            assertEquals("Aucun reclassement n'est proposé pour ce dossier", e.phraseServie)
        }
    }

    /** Un champ du corps JSON d'une requête reçue : `null` s'il est absent. */
    private fun champ(recue: String, cle: String): String? =
        Json.parseToJsonElement(recue.substringAfter(' ').substringAfter(' ')).jsonObject[cle]
            ?.takeUnless { it is JsonNull }?.jsonPrimitive?.content

    private companion object {
        fun ticket(
            id: Int,
            archivee: Boolean = false,
            colonne: String = "null",
            close: Boolean = false,
            categorie: String = "panne",
            prestataires: String = """[{"id": 8, "nom": "Ascenseurs du Parc"}]""",
            statutLibelle: String = "Ouvert",
            categorieLibelle: String = "Panne",
            main: String = "CS",
            suites: String = "",
        ) = """{"id": $id, "numero": "A-000$id", "titre": "Fuite $id", "description": "<p>Une fuite</p>", "categorie": "$categorie",
            "statut": "ouvert", "priorite": "normale", "cree_le": "2026-11-02T09:00:00Z", "urgente": false,
            "categorie_libelle": "$categorieLibelle", "statut_libelle": "$statutLibelle", "suivi_actualite_libelle": "", "close": $close,
            "colonne_kanban": $colonne, "frequence_libelle": "", "nouveau": false, "nom_proprietaire": "",
            "perimetre_libelle": "Bât. A", "archivee": $archivee, "suivi_kanban": true, "prestataires": $prestataires,
            "peut_archiver": true, "peut_deplacer_au_kanban": true, "a_la_main": "$main"$suites}"""

        const val PROPOSITION = """{"categorie": "question", "libelle": "Question", "lecture": {"cle": "tous", "icones": ["users"],
            "court": "Tous", "long": "Tous les résidents", "titre": "Tous les résidents", "profils": [], "perimetre_reserve": false,
            "hors_perimetre": [], "du_perimetre": "", "phrase": "Lue par tous les résidents.", "exclus": "", "par_defaut": true,
            "avertissement": ""}}"""
        const val MESSAGE = """{"id": 41, "ticket_id": 4, "contenu": "<p>Merci,<br>à jeudi</p>", "interne": false, "cree_le": "2026-11-05T10:00:00Z", "est_auteur": true}"""
        const val EVOLUTION = """{"id": 11, "type": "etat", "cree_le": "2026-11-03T10:00:00Z", "ticket_id": 4,
            "etat_propose_libelle": "", "nouveau_statut_libelle": "", "perimetre_precise_libelle": "", "ancien_statut": "ouvert", "nouveau_statut": "résolu"}"""

        const val REFERENTIELS = """{"categories": [{"code": "panne", "libelle": "Panne", "emoji": "🛠️", "description": "",
            "carnet": true, "intervenant": true, "reservee": false, "permise": true, "en_tete": false, "sections_essentielles": []}],
            "statuts": [{"code": "ouvert", "libelle": "Ouvert", "clos": false, "proposable": true, "colonne_kanban": "cs"},
                        {"code": "résolu", "libelle": "Résolu", "clos": true, "proposable": true, "colonne_kanban": "termine"}],
            "colonnes_kanban": [{"code": "cs", "libelle": "CS (en cours)", "libelle_court": "CS"},
                                {"code": "termine", "libelle": "Terminé", "libelle_court": "Terminé"}],
            "natures": [{"code": "activite", "libelle": "Affaire"}]}"""
    }
}
