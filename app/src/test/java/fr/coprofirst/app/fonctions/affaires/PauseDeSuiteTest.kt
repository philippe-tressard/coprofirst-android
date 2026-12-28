// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le stand-by d'un dossier (#778) : à qui la coche s'offre, ce qu'elle exige, ce qui part — la règle du site (coprofirst#4298). */
class PauseDeSuiteTest {
    private fun fiche(categorie: String = "panne", standBy: LocalDate? = null) = DetailAffaire(
        id = 4, numero = "A-4", titre = "T", description = "", categorie = categorie, statut = "ouvert", creeLe = Instant.EPOCH, standBy = standBy,
    )

    private fun residence(contrat: String) = Installation("https://residence.exemple.test", "Les Glycines", versionContrat = contrat)
    private val alheure = residence(VersionContrat.STAND_BY.toString())

    @Test
    fun laCocheNeSOffreQuAuConseilSurUnDossierDUneInstallationQuiLaConnait() {
        assertNotNull(PauseDeSuite.offerte(fiche(), conseil = true, alheure))
        assertNull("un résident", PauseDeSuite.offerte(fiche(), conseil = false, alheure))
        assertNull("une actualité", PauseDeSuite.offerte(fiche("actualite"), conseil = true, alheure))
        assertNull("un serveur plus ancien l'ignorerait sans le dire", PauseDeSuite.offerte(fiche(), conseil = true, residence(VERSION_CONTRAT_PLANCHER)))
        assertEquals(PauseDeSuite(JOUR, cochee = true, reprise = JOUR), PauseDeSuite.offerte(fiche(standBy = JOUR), conseil = true, alheure))
    }

    @Test
    fun mettreEnPauseExigeUnJourDeRepriseEtUnCommentaire() {
        val cochee = SaisieSuite("ouvert", pause = PauseDeSuite(null, cochee = true))
        assertFalse("sans jour ni mot", cochee.prete)
        assertFalse("sans jour", cochee.copy(contenu = "Devis attendu").prete)
        val datee = cochee.copy(pause = PauseDeSuite(null, true, JOUR))
        assertFalse("sans mot", datee.prete)
        assertFalse("un nouvel état n'en dispense pas", datee.copy(statut = "en_cours").prete)
        assertTrue(datee.copy(contenu = "Devis attendu").prete)
    }

    @Test
    fun changerDEtatDecocheEtYRevenirRendLaCoche() {
        val enPause = SaisieSuite("ouvert", pause = PauseDeSuite(JOUR))
        val ailleurs = enPause.choisir("en_cours")
        assertEquals(false, ailleurs.pause?.cochee)
        assertNull("l'état suffit : le serveur lève la pause", ailleurs.pauseEnvoyee)
        assertTrue("un changement d'état seul reste possible sans mot", ailleurs.prete)
        assertEquals(enPause, ailleurs.choisir("ouvert"))
        assertEquals("sans pause au départ, rien ne se coche", false, SaisieSuite("ouvert", pause = PauseDeSuite(null)).choisir("en_cours").choisir("ouvert").pause?.cochee)
    }

    @Test
    fun ceQuiPartSuitLaCoche() {
        val sans = SaisieSuite("ouvert", pause = PauseDeSuite(null))
        val enPause = SaisieSuite("ouvert", pause = PauseDeSuite(JOUR))
        assertNull(sans.pauseEnvoyee)
        assertNull("une pause inchangée ne se renvoie pas", enPause.pauseEnvoyee)
        assertEquals(PauseEnvoyee(true, JOUR), sans.copy(pause = PauseDeSuite(null, true, JOUR)).pauseEnvoyee)
        assertEquals("repoussée", PauseEnvoyee(true, JOUR.plusDays(7)), enPause.copy(pause = PauseDeSuite(JOUR, true, JOUR.plusDays(7))).pauseEnvoyee)
        assertEquals("levée", PauseEnvoyee(false), enPause.copy(pause = PauseDeSuite(JOUR, false)).pauseEnvoyee)
        assertEquals("gardée avec un nouvel état, elle se repose", PauseEnvoyee(true, JOUR), enPause.copy(statut = "en_cours").pauseEnvoyee)
    }

    @Test
    fun laCocheSeCacheSousUnEtatQuiClot() {
        val servis = ReferentielsAffaires(
            emptyList(),
            listOf(ReferentielsAffaires.Statut("ouvert", "Ouvert", false, "cs", true), ReferentielsAffaires.Statut("résolu", "Résolu", true, null, true)),
            emptyList(),
        )
        val saisie = SaisieSuite("ouvert", pause = PauseDeSuite(JOUR))
        assertNotNull(saisie.pauseMontree(servis))
        assertNull(saisie.choisir("résolu").pauseMontree(servis))
    }

    /** Le corps envoyé et le jour servi, par le client généré. */
    @Test
    fun laPausePartEtSeLitParLeContrat() = runTest {
        val serveur = MockWebServer().apply { start() }
        try {
            val session = SessionOuverte(alheure, SessionsParHote(OkHttpClient()), Dispatchers.Unconfined, { _: AdresseInstallation -> serveur.url("/api").toString() })
            val service = ServiceAffairesApi(session)
            val pause = SaisieSuite("ouvert", contenu = "Devis attendu", pause = PauseDeSuite(null, true, JOUR))
            val envois = listOf(pause, pause.copy(pause = PauseDeSuite(JOUR, false)), pause.copy(pause = null)).map {
                serveur.enqueue(reponseJson(201, EVOLUTION))
                service.ajouterSuite(4, it)
                val corps = Json.parseToJsonElement(serveur.takeRequest().body?.utf8().orEmpty()).jsonObject
                listOf("stand_by", "stand_by_reprise").map { cle -> corps[cle]?.takeIf { valeur -> valeur != JsonNull }?.toString() }
            }
            assertEquals(listOf(listOf("true", "\"2027-01-15\""), listOf("false", null), listOf(null, null)), envois)
            serveur.enqueue(reponseJson(200, "[${ticket(4, "\"2027-01-15\"")}, ${ticket(5, "null")}]"))
            assertEquals(listOf(JOUR, null), service.affaires().map { it.standBy })
        } finally {
            serveur.close()
        }
    }

    private companion object {
        val JOUR: LocalDate = LocalDate.of(2027, 1, 15)
        const val EVOLUTION = """{"id": 11, "type": "commentaire", "cree_le": "2026-12-28T10:00:00Z", "ticket_id": 4,
            "etat_propose_libelle": "", "nouveau_statut_libelle": "", "perimetre_precise_libelle": ""}"""

        fun ticket(id: Int, standBy: String) = """{"id": $id, "numero": "A-000$id", "titre": "Fuite $id", "description": "", "categorie": "panne",
            "statut": "ouvert", "priorite": "normale", "cree_le": "2026-11-02T09:00:00Z", "urgente": false, "categorie_libelle": "Panne",
            "statut_libelle": "Ouvert", "suivi_actualite_libelle": "", "close": false, "colonne_kanban": null, "frequence_libelle": "",
            "nouveau": false, "nom_proprietaire": "", "perimetre_libelle": "", "archivee": false, "suivi_kanban": true, "prestataires": [],
            "peut_archiver": true, "peut_deplacer_au_kanban": true, "a_la_main": "CS", "stand_by_reprise": $standBy}"""
    }
}
