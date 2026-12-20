// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.lecture.Lecture
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * coprofirst#3733 : l'auteur d'un dossier Bug tranche la proposition de reclassement de l'éditeur,
 * comme le site (`PropositionReclassement.svelte`) — l'encart, la confirmation, la décision, puis
 * l'encart parti. La proposition est la réponse simulée de la route (`AffairesSimulees`).
 */
@RunWith(AndroidJUnit4::class)
class ReclassementInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private fun ouvrir(proposee: Boolean = true): AffairesSimulees {
        val service = AffairesSimulees()
        if (proposee) service.propositions[2] = PROPOSITION
        val avis = AvisDuGeste()
        val session = SessionOuverte(residenceSimulee(), SessionsParHote())
        val fiche = ContexteFiche(service, session, false, avis, null, moi = 7) { "https://residence.exemple.test/tickets/$it" }
        ecran.setContent { ThemeCoproFirst { AvisEphemere(avis) { FicheAffaire(2, fiche) } } }
        ecran.attendreTexte("Ascenseur du bâtiment B en panne")
        return service
    }

    private fun present(repere: String) = ecran.onAllNodes(hasTestTag(repere), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun reclasserSeConfirmePuisLEncartPart() {
        val service = ouvrir()
        ecran.attendreTag(ReperesAffaires.RECLASSEMENT)
        ecran.amenerTag(ReperesAffaires.RECLASSEMENT)
        ecran.attendreTexte(
            "L’éditeur propose de reclasser ce dossier en « Question » : il ne semble pas concerner le site, mais la copropriété.",
        )
        ecran.attendreTexte("Reclassé, il sera lu par : Tous les résidents.")
        assertTrue("la ligne de qui lira, repérée comme l'iOS", present(ReperesAffaires.RECLASSEMENT_LECTURE))
        ecran.toucherTag(ReperesAffaires.RECLASSER)
        ecran.attendreTexte("Reclasser ce dossier")
        ecran.attendreTexte(
            "Il passera en « Question » et sera lu comme les autres dossiers de cette catégorie, avec tout son fil : Tous les résidents.",
        )
        ecran.toucherTag(ReperesAffaires.CONFIRMER_RECLASSEMENT)
        ecran.attendreQue("la décision envoyée") { synchronized(service.propositions) { service.decisions.isNotEmpty() } }
        assertEquals(listOf(2 to true), service.decisions)
        ecran.attendreDisparitionTag(ReperesAffaires.RECLASSEMENT)
    }

    @Test
    fun garderPriveSeConfirmeEtClotLeDossier() {
        val service = ouvrir()
        ecran.attendreTag(ReperesAffaires.GARDER_PRIVE)
        ecran.toucherTag(ReperesAffaires.GARDER_PRIVE)
        ecran.attendreTexte("Garder ce dossier privé")
        ecran.attendreTexte(
            "Il restera lu du seul gestionnaire du site, et il sera clos. Pour une demande à la copropriété, vous ouvrirez un nouveau dossier.",
        )
        ecran.toucherTag(ReperesAffaires.CONFIRMER_RECLASSEMENT)
        ecran.attendreQue("la décision envoyée") { synchronized(service.propositions) { service.decisions.isNotEmpty() } }
        assertEquals(listOf(2 to false), service.decisions)
        ecran.attendreDisparitionTag(ReperesAffaires.RECLASSEMENT)
    }

    @Test
    fun annulerNeDecideRien() {
        val service = ouvrir()
        ecran.attendreTag(ReperesAffaires.RECLASSER)
        ecran.toucherTag(ReperesAffaires.RECLASSER)
        ecran.attendreTag(ReperesAffaires.CONFIRMER_RECLASSEMENT)
        ecran.toucherTexte("Annuler")
        ecran.attendreDisparitionTag(ReperesAffaires.CONFIRMER_RECLASSEMENT)
        assertTrue("aucune décision", synchronized(service.propositions) { service.decisions.isEmpty() })
        assertTrue("l'encart reste", present(ReperesAffaires.RECLASSEMENT))
    }

    /** Comme l'iOS : l'échec se dit DANS l'encart, avec la phrase servie ; l'encart reste. */
    @Test
    fun unRefusSeDitDansLEncart() {
        val service = ouvrir()
        service.refusDecision = ErreurService.Refus("Aucun reclassement n'est proposé pour ce dossier", 404)
        ecran.attendreTag(ReperesAffaires.RECLASSER)
        ecran.toucherTag(ReperesAffaires.RECLASSER)
        ecran.toucherTag(ReperesAffaires.CONFIRMER_RECLASSEMENT)
        ecran.attendreTag(ReperesAffaires.RECLASSEMENT_ECHEC, useUnmergedTree = true)
        ecran.attendreTexte("Aucun reclassement n'est proposé pour ce dossier", useUnmergedTree = true)
        assertTrue("aucune décision reçue", synchronized(service.propositions) { service.decisions.isEmpty() })
        assertTrue("l'encart reste", present(ReperesAffaires.RECLASSEMENT))
    }

    @Test
    fun sansPropositionAucunEncart() {
        ouvrir(proposee = false)
        ecran.attendreTag(ReperesAffaires.message(41), useUnmergedTree = true)
        assertTrue("aucun encart", !present(ReperesAffaires.RECLASSEMENT))
    }

    private companion object {
        val PROPOSITION = PropositionDeReclassement(
            "question", "Question",
            Lecture("tous", listOf("users"), "Tous", "Tous les résidents", false, "Lue par tous les résidents.", "", true),
        )
    }
}
