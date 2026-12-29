// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** « À confirmer » (#779) : ce qui s'offre selon l'installation, et la date de fin d'un dossier qui en sort clos (coprofirst#4298). */
class AConfirmerTest {
    private val serveur = MockWebServer().apply { start() }
    private val service = ServiceAffairesApi(
        SessionOuverte(
            Installation("https://residence.exemple.test", "Les Glycines", versionContrat = VERSION_CONTRAT_PLANCHER),
            SessionsParHote(OkHttpClient()), Dispatchers.Unconfined, { _: AdresseInstallation -> serveur.url("/api").toString() },
        ),
    )

    @After
    fun arreter() = serveur.close()

    private suspend fun servis(aProposer: Boolean): ReferentielsAffaires {
        fun etat(code: String, clos: Boolean, colonne: String?, proposable: Boolean, propose: Boolean) =
            """{"code": "$code", "libelle": "$code", "clos": $clos, "proposable": $proposable, "colonne_kanban": ${colonne?.let { "\"$it\"" }}""" +
                (if (aProposer) """, "a_proposer": $propose}""" else "}")
        val statuts = listOf(
            etat("ouvert", false, "cs", true, true), etat("a_confirmer", false, "cs", false, true),
            etat("résolu", true, "termine", true, true), etat("fermé", true, "termine", false, false),
        )
        serveur.enqueue(reponseJson(200, """{"categories": [], "statuts": $statuts, "colonnes_kanban": [], "natures": []}"""))
        return service.referentiels()
    }

    private fun fiche(servis: ReferentielsAffaires, statut: String = "a_confirmer", depuis: Instant? = Instant.parse("2026-12-20T23:30:00Z")) = DetailAffaire(
        id = 4, numero = "A-4", titre = "T", description = "", categorie = "panne", statut = statut,
        creeLe = Instant.parse("2026-12-01T09:00:00Z"), referentiels = servis, aConfirmerLe = depuis,
    )

    @Test
    fun lEtatSOffreSiLeServeurLeDitSinonCeQuUneLectureGardeeProposait() = runTest {
        val neuve = fiche(servis(aProposer = true), "ouvert")
        assertEquals(listOf("ouvert", "a_confirmer", "résolu"), SaisieSuite.etats(neuve).map { it.code })
        assertEquals("gardée hors ligne d'avant `a_proposer`, elle se lit faux partout : rien ne doit disparaître",
            listOf("ouvert", "résolu"), SaisieSuite.etats(fiche(servis(aProposer = false), "ouvert")).map { it.code })
        assertEquals("une carte glissée au conseil s'ouvre", "ouvert", neuve.referentiels.statutPourColonne("cs")?.code)
    }

    @Test
    fun laDateDeFinNeSeChoisitQuEnSortantClosDAConfirmer() = runTest {
        val servis = servis(aProposer = true)
        val fin = FinDeDossier.de(fiche(servis))
        assertEquals("le jour de Paris", LocalDate.of(2026, 12, 21), fin?.proposee)
        assertEquals(LocalDate.of(2026, 12, 1), fin?.ouverture)
        assertEquals("né à confirmer : depuis son ouverture", LocalDate.of(2026, 12, 1), FinDeDossier.de(fiche(servis, depuis = null))?.proposee)
        assertNull("un autre état", FinDeDossier.de(fiche(servis, "ouvert")))
        val saisie = SaisieSuite("a_confirmer", fin = fin)
        assertNull("un commentaire", saisie.finMontree)
        assertNull("un état qui ne clôt pas", saisie.choisir("ouvert").finMontree)
        assertNotNull(saisie.choisir("résolu").finMontree)
    }

    @Test
    fun laDateNePartQueSiElleDiffereDeCelleDuServeur() = runTest {
        val fin = FinDeDossier.de(fiche(servis(aProposer = true)))!!
        serveur.takeRequest()
        suspend fun envoye(suite: SaisieSuite): List<String?> {
            serveur.enqueue(reponseJson(201, EVOLUTION))
            service.ajouterSuite(4, suite)
            val corps = Json.parseToJsonElement(serveur.takeRequest().body?.utf8().orEmpty()).jsonObject
            return listOf("nouveau_statut", "date_fin").map { corps[it]?.jsonPrimitive?.contentOrNull }
        }
        val autre = SaisieSuite("a_confirmer", fin = fin.copy(choisie = LocalDate.of(2026, 12, 24)))
        assertEquals(listOf("résolu", null), envoye(SaisieSuite("a_confirmer", "résolu", fin = fin)))
        assertEquals(listOf("résolu", "2026-12-24"), envoye(autre.choisir("résolu")))
        assertEquals("choisie puis abandonnée : le serveur la refuserait", listOf("ouvert", null), envoye(autre.choisir("résolu").choisir("ouvert")))
        assertEquals("l'état neuf part", listOf("a_confirmer", null), envoye(SaisieSuite("ouvert", "a_confirmer")))
    }

    private companion object {
        const val EVOLUTION = """{"id": 11, "type": "etat", "cree_le": "2026-12-28T10:00:00Z", "ticket_id": 4,
            "etat_propose_libelle": "", "nouveau_statut_libelle": "", "perimetre_precise_libelle": ""}"""
    }
}
