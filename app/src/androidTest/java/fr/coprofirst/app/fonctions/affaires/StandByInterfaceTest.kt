// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Le stand-by d'un dossier (#778), à l'écran : la pastille de la fiche, et la coche de la Suite. */
@RunWith(AndroidJUnit4::class)
class StandByInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private fun ouvrirLaSuite(standBy: LocalDate? = null, conseil: Boolean = true, contrat: String = VersionContrat.STAND_BY.toString()): AffairesSimulees {
        val service = AffairesSimulees()
        service.affaires = service.affaires.map { if (it.id == 1) it.copy(standBy = standBy) else it }
        val avis = AvisDuGeste()
        val session = SessionOuverte(residenceSimulee(contrat = contrat), SessionsParHote())
        val fiche = ContexteFiche(service, session, conseil, avis, null) { "https://residence.exemple.test/tickets/$it" }
        ecran.setContent { ThemeCoproFirst { AvisEphemere(avis) { FicheAffaire(1, fiche) } } }
        if (standBy != null) ecran.attendreTexte("Stand-by jusqu’au", useUnmergedTree = true)
        ecran.toucherTag(repereGeste(GesteAffaire.Suite))
        ecran.attendreTag(ReperesFeuilles.suiteEtat("en_cours"), useUnmergedTree = true)
        return service
    }

    private fun coche() = ecran.onNodeWithTag(ReperesFeuilles.SUITE_STAND_BY)
    private fun enregistrer() = ecran.onNodeWithTag(ReperesFeuilles.SUITE_ENREGISTRER)

    @Test
    fun leConseilMetEnPauseAvecUnJourEtUnMot() {
        val service = ouvrirLaSuite()
        coche().assertIsOff()
        ecran.toucherTag(ReperesFeuilles.SUITE_STAND_BY)
        ecran.onNodeWithTag(ReperesFeuilles.SUITE_TEXTE).performTextInput("Devis attendu")
        enregistrer().assertIsNotEnabled()
        // Sans date, le calendrier s'ouvre sur demain, le premier jour que le serveur accepte.
        ecran.toucherTag(ReperesFeuilles.SUITE_REPRISE)
        ecran.toucherTexte("OK")
        enregistrer().assertIsEnabled()
        ecran.toucherTag(ReperesFeuilles.SUITE_ENREGISTRER)
        ecran.attendreTexte("Commentaire ajouté", useUnmergedTree = true)
        assertEquals(PauseEnvoyee(true, PauseDeSuite.premierJour()), service.suites.single().second.pauseEnvoyee)
    }

    @Test
    fun changerDEtatDecocheEtYRevenirRendLaPause() {
        ouvrirLaSuite(standBy = PauseDeSuite.premierJour().plusDays(9))
        coche().assertIsOn()
        ecran.toucherTag(ReperesFeuilles.suiteEtat("en_cours"))
        coche().assertIsOff()
        ecran.attendreDisparitionTag(ReperesFeuilles.SUITE_REPRISE, useUnmergedTree = true)
        ecran.toucherTag(ReperesFeuilles.suiteEtat("ouvert"))
        coche().assertIsOn()
        ecran.toucherTag(ReperesFeuilles.suiteEtat("résolu"))
        ecran.attendreDisparitionTag(ReperesFeuilles.SUITE_STAND_BY, useUnmergedTree = true)
    }

    @Test
    fun unResidentNeLaVoitPas() {
        ouvrirLaSuite(conseil = false)
        coche().assertDoesNotExist()
    }

    @Test
    fun uneInstallationPlusAncienneNeLaProposePas() {
        ouvrirLaSuite(contrat = VERSION_CONTRAT_PLANCHER)
        coche().assertDoesNotExist()
    }
}
