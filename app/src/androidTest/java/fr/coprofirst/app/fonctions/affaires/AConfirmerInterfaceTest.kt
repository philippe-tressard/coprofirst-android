// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.CalendrierDeSaisie
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** « À confirmer » (#779), à l'écran : l'état se propose, et la date de fin se choisit en clôturant un dossier qui y était. */
@RunWith(AndroidJUnit4::class)
class AConfirmerInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private fun ouvrirLaSuite(statut: String): AffairesSimulees {
        val service = AffairesSimulees().apply { aConfirmerLe = Instant.parse("2026-11-20T10:00:00Z") }
        service.affaires = service.affaires.map { if (it.id == 1) it.copy(statut = statut, creeLe = Instant.parse("2026-11-02T10:00:00Z")) else it }
        val avis = AvisDuGeste()
        val fiche = ContexteFiche(service, SessionOuverte(residenceSimulee(), SessionsParHote()), true, avis, null) { null }
        ecran.setContent { ThemeCoproFirst { AvisEphemere(avis) { FicheAffaire(1, fiche) } } }
        ecran.toucherTag(repereGeste(GesteAffaire.Suite))
        ecran.attendreTag(ReperesFeuilles.suiteEtat("en_cours"), useUnmergedTree = true)
        return service
    }

    private fun enregistrer(service: AffairesSimulees): SaisieSuite {
        ecran.toucherTag(ReperesFeuilles.SUITE_ENREGISTRER)
        ecran.attendreTexte("Statut mis à jour", useUnmergedTree = true)
        return service.suites.single().second
    }

    private fun jour(texte: String) = ecran.onNode(hasText(texte, substring = true), useUnmergedTree = true)

    @Test
    fun aConfirmerSeProposeEtPart() {
        val service = ouvrirLaSuite("ouvert")
        ecran.toucherTag(ReperesFeuilles.suiteEtat("a_confirmer"))
        ecran.onNodeWithTag(ReperesFeuilles.SUITE_FIN).assertDoesNotExist()
        assertEquals("a_confirmer", enregistrer(service).statut)
    }

    @Test
    fun laDateProposeeSuffitAClore() {
        val service = ouvrirLaSuite("a_confirmer")
        ecran.onNodeWithTag(ReperesFeuilles.SUITE_FIN).assertDoesNotExist()
        ecran.toucherTag(ReperesFeuilles.suiteEtat("résolu"))
        ecran.attendreTexte("20/11/2026", useUnmergedTree = true)
        ecran.toucherTag(ReperesFeuilles.suiteEtat("ouvert"))
        ecran.attendreDisparitionTag(ReperesFeuilles.SUITE_FIN)
        ecran.toucherTag(ReperesFeuilles.suiteEtat("résolu"))
        assertNull("le serveur la retient déjà", enregistrer(service).finMontree?.envoyee)
    }

    @Test
    fun uneAutreDateSeChoisitAuCalendrier() {
        val service = ouvrirLaSuite("a_confirmer")
        ecran.toucherTag(ReperesFeuilles.suiteEtat("résolu"))
        ecran.toucherTag(ReperesFeuilles.SUITE_FIN)
        // Ouvert le 2 novembre : la veille ne se choisit pas.
        jour(" 1 novembre 2026").assertIsNotEnabled()
        ecran.toucherTexte("24 novembre 2026", substring = true)
        ecran.toucherTexte("OK")
        ecran.attendreTexte("24/11/2026", useUnmergedTree = true)
        assertEquals(LocalDate.of(2026, 11, 24), enregistrer(service).finMontree?.envoyee)
    }

    /** Les bornes du calendrier commun : le premier et le dernier jour permis en sont, leurs voisins non. */
    @Test
    fun leCalendrierNOffreQueLesJoursPermis() {
        ecran.setContent {
            ThemeCoproFirst { CalendrierDeSaisie(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 24), {}, {}) }
        }
        for (permis in listOf(" 3 novembre 2026", " 24 novembre 2026")) jour(permis).assertIsEnabled()
        for (refuse in listOf(" 2 novembre 2026", " 25 novembre 2026")) jour(refuse).assertIsNotEnabled()
    }
}
