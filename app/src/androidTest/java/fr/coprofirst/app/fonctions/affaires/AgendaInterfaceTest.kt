// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #412 (coprofirst#3164) : « Partager » d'une affaire ouvre son menu ; « Ajouter à mon agenda »
 * n'y est que si le serveur le propose (`agenda_propose`) ET sert le contrat 2.15.0 — face à une
 * installation au plancher, rien ne change. L'Intent d'insertion se capture : aucun agenda
 * n'est requis sur l'émulateur.
 */
@RunWith(AndroidJUnit4::class)
class AgendaInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private val intentions = mutableListOf<Intent>()

    private fun ouvrir(contrat: String, proposes: Set<Int>): AffairesSimulees {
        val service = AffairesSimulees().apply { agendaProposes = proposes }
        val session = SessionOuverte(residenceSimulee(contrat = contrat), SessionsParHote())
        val avis = AvisDuGeste()
        val fiche = ContexteFiche(service, session, false, avis, null, moi = 7) { "https://residence.exemple.test/tickets/$it" }
        ecran.setContent {
            CompositionLocalProvider(LocalOuvrirAgenda provides { _, intention -> synchronized(intentions) { intentions += intention } }) {
                ThemeCoproFirst { AvisEphemere(avis) { FicheAffaire(2, fiche) } }
            }
        }
        ecran.attendreTag(repereGeste(GesteAffaire.Partager))
        ecran.toucherTag(repereGeste(GesteAffaire.Partager))
        ecran.attendreTag(ReperesPartage.COPIER, useUnmergedTree = true)
        return service
    }

    private fun present(repere: String) = ecran.onAllNodes(hasTestTag(repere), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun lAgendaProposeSAjouteALAgendaDeLAppareil() {
        val service = ouvrir(VersionContrat.AGENDA.toString(), setOf(2))
        assertTrue("copier le lien", present(ReperesPartage.COPIER))
        ecran.toucherTag(ReperesPartage.AGENDA, useUnmergedTree = true)
        ecran.attendreQue("l'Intent d'insertion") { synchronized(intentions) { intentions.isNotEmpty() } }
        assertTrue("le rendez-vous de l'affaire 2", service.agendasDemandes.isNotEmpty() && service.agendasDemandes.all { it == 2 })
        val intention = intentions.single()
        assertEquals(Intent.ACTION_INSERT, intention.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, intention.data)
        assertEquals("Ascenseur du bâtiment B en panne", intention.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals(AffairesSimulees.RENDEZ_VOUS.toEpochMilli(), intention.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals(AffairesSimulees.RENDEZ_VOUS.plusSeconds(3600).toEpochMilli(), intention.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0))
        assertEquals("1 rue des Glycines — Bâtiment B", intention.getStringExtra(CalendarContract.Events.EVENT_LOCATION))
        assertEquals(
            "Le détail de « Ascenseur du bâtiment B en panne ».\n\nhttps://residence.exemple.test/tickets/2",
            intention.getStringExtra(CalendarContract.Events.DESCRIPTION),
        )
    }

    /** Le rendez-vous se relit à chaque ouverture : une affaire modifiée part à jour (revue du 28/11). */
    @Test
    fun leRendezVousSeRelitACHaqueOuverture() {
        val service = ouvrir(VersionContrat.AGENDA.toString(), setOf(2))
        ecran.attendreQue("la première lecture") { synchronized(service.agendasDemandes) { service.agendasDemandes.isNotEmpty() } }
        ecran.toucherTag(ReperesPartage.COPIER, useUnmergedTree = true)
        service.affaires = service.affaires.map { if (it.id == 2) it.copy(titre = "Ascenseur réparé") else it }
        ecran.toucherTag(repereGeste(GesteAffaire.Partager))
        ecran.toucherTag(ReperesPartage.AGENDA, useUnmergedTree = true)
        ecran.attendreQue("l'Intent d'insertion") { synchronized(intentions) { intentions.isNotEmpty() } }
        assertEquals("Ascenseur réparé", intentions.single().getStringExtra(CalendarContract.Events.TITLE))
    }

    @Test
    fun autreAgendaOuvreLaPageServie() {
        ouvrir(VersionContrat.AGENDA.toString(), setOf(2))
        ecran.toucherTag(ReperesPartage.AUTRES, useUnmergedTree = true)
        ecran.attendreTag(ReperesPartage.enLigne(AgendaEnLigne.Yahoo), useUnmergedTree = true)
        ecran.attendreTexte("Outlook — Microsoft 365")
        ecran.toucherTag(ReperesPartage.enLigne(AgendaEnLigne.Google), useUnmergedTree = true)
        ecran.attendreQue("la page de Google Agenda") { synchronized(intentions) { intentions.isNotEmpty() } }
        val intention = intentions.single()
        assertEquals(Intent.ACTION_VIEW, intention.action)
        assertEquals("https://agenda.exemple.test/google?affaire=2", intention.dataString)
    }

    @Test
    fun uneAffaireSansAgendaProposeNeLOffrePas() {
        ouvrir(VersionContrat.AGENDA.toString(), emptySet())
        assertTrue("copier le lien", present(ReperesPartage.COPIER))
        assertTrue("agenda offert sans agenda_propose", !present(ReperesPartage.AGENDA) && !present(ReperesPartage.AUTRES))
    }

    @Test
    fun uneInstallationAuPlancherNOffreRienDePlus() {
        ouvrir(VersionContrat.PLANCHER.toString(), setOf(2))
        assertTrue("copier le lien", present(ReperesPartage.COPIER))
        assertTrue("agenda offert sous le contrat 2.15.0", !present(ReperesPartage.AGENDA) && !present(ReperesPartage.AUTRES))
    }
}
