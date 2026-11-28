// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import fr.coprofirst.api.modeles.AgendaServi
import fr.coprofirst.api.modeles.LiensAgenda
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** #412 (coprofirst#3164) : le rendez-vous servi, et quand « Ajouter à mon agenda » s'offre. */
class RendezVousAffaireTest {
    private val fiche = DetailAffaire(id = 2, numero = "A-0002", titre = "AG", description = "", categorie = "evenement", statut = "ouvert", creeLe = Instant.EPOCH)

    @Test
    fun lAgendaSOffreSeulementSiLeServeurLeProposeAuContrat215() {
        val proposee = fiche.copy(agendaPropose = true)
        assertTrue(agendaOffert(proposee, VersionContrat.AGENDA))
        assertTrue(agendaOffert(proposee, VersionContrat(3, 0, 0)))
        assertFalse("sous le contrat 2.15.0", agendaOffert(proposee, VersionContrat(2, 14, 9)))
        assertFalse("contrat illisible", agendaOffert(proposee, null))
        assertFalse("non proposé", agendaOffert(fiche, VersionContrat.AGENDA))
    }

    /** La porte ne vit qu'au-dessus du plancher : le plancher qui l'atteint la rend morte (#282). */
    @Test
    fun laPorteDeLAgendaEstAuDessusDuPlancher() {
        assertTrue("le plancher sert l'agenda : retirer VersionContrat.AGENDA et la greffe", VersionContrat.PLANCHER < VersionContrat.AGENDA)
    }

    @Test
    fun leRendezVousGardeLesInstantsServisEtComposeSesNotes() {
        val debut = OffsetDateTime.of(2027, 1, 14, 17, 30, 0, 0, ZoneOffset.UTC)
        val servi = AgendaServi(
            uid = "affaire-2@residence.exemple.test", titre = "AG", debut = debut, fin = debut.plusHours(1), lieu = "",
            description = "Ordre du jour", lien = "https://residence.exemple.test/tickets/2",
            liens = LiensAgenda("https://google.exemple.test/x", "https://outlook.exemple.test/x", "http://m365.exemple.test/x", "javascript:alert(1)"),
        )
        val rdv = RendezVous.depuis(servi)
        // Les pages servies, dans l'ordre du site ; une page hors HTTPS ne s'ouvre pas.
        assertEquals(mapOf(AgendaEnLigne.Google to "https://google.exemple.test/x", AgendaEnLigne.Outlook to "https://outlook.exemple.test/x"), rdv.enLigne)
        assertEquals(listOf("Google Agenda", "Outlook.com", "Outlook — Microsoft 365", "Yahoo Agenda"), AgendaEnLigne.entries.map { it.libelle })
        assertEquals(Instant.parse("2027-01-14T17:30:00Z"), rdv.debut)
        assertEquals(Instant.parse("2027-01-14T18:30:00Z"), rdv.fin)
        assertEquals("Ordre du jour\n\nhttps://residence.exemple.test/tickets/2", rdv.notes)
        // Réservée au conseil : le serveur sert une description vide — le lien seul part.
        assertEquals("https://residence.exemple.test/tickets/2", RendezVous.depuis(servi.copy(description = "")).notes)
    }
}
