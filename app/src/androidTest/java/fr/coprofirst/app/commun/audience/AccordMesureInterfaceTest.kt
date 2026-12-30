// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.audience

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.NavigationEntree
import fr.coprofirst.app.entree.ParcoursEntree
import fr.coprofirst.app.entree.ReperesGarde
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.entree.entrerDansLaResidence
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.navigation.ouvrirLaPageDePlus
import fr.coprofirst.app.session.SessionsGardees
import fr.coprofirst.app.session.SessionsGardeesEnMemoire
import fr.coprofirst.app.session.audience.AppareilAudience
import fr.coprofirst.app.session.audience.MesureAudience
import fr.coprofirst.app.session.audience.ServiceAudienceApi
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La question de la mesure d'audience (#757), contre un serveur qui se souvient de la réponse : posée à l'ouverture sans rien
 * de choisi, fermée sans répondre, répondue dans la fenêtre puis changée au Profil.
 */
@RunWith(AndroidJUnit4::class)
class AccordMesureInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()
    private val reponses = CopyOnWriteArrayList<String>()
    private val fermetures = CopyOnWriteArrayList<String>()
    private val reports = CopyOnWriteArrayList<String>()

    @Volatile
    private var champs = "\"opt_out_telemetrie\": true, \"telemetrie_a_demander\": true, \"telemetrie_question_a_poser\": true"
    private val mesure = MesureAudience(
        ServiceAudienceApi { AppareilAudience.TELEPHONE },
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        // Rien ne part de lui-même pendant l'essai : la file se lit.
        intervalle = 10.minutes,
    )

    @After
    fun fermer() = serveur.close()

    private lateinit var parcours: ParcoursEntree

    private fun ouvrir(gardees: SessionsGardees = SessionsGardees.Indisponibles) {
        serveur.serveur.dispatcher = repartiteur { methode, chemin, corps ->
            when {
                chemin.endsWith("/config") -> 200 to """{"site_nom": "Les Glycines", "version_contrat": "$VERSION_CONTRAT_PLANCHER"}"""
                chemin.endsWith("/auth/login") -> 200 to "{}"
                chemin.endsWith("/auth/me/opt-out-telemetrie") && methode == "PATCH" -> {
                    reponses += corps.replace(" ", "")
                    champs = corps.trim().removePrefix("{").removeSuffix("}") + ", \"telemetrie_a_demander\": false"
                    200 to moi()
                }
                chemin.endsWith("/auth/question-mesure/fermer") && methode == "POST" -> {
                    fermetures += chemin
                    500 to """{"detail": "Panne."}"""
                }
                chemin.endsWith("/auth/question-mesure/plus-tard") && methode == "POST" -> {
                    reports += chemin
                    500 to """{"detail": "Panne."}"""
                }
                chemin.endsWith("/auth/me") -> 200 to moi()
                else -> 404 to """{"detail": "Introuvable."}"""
            }
        }
        parcours = serveur.parcours(gardees = gardees)
        ecran.setContent { NavigationEntree(serveur.apparence(), parcours, mesure) }
        ecran.entrerDansLaResidence("residence.exemple.test", "Les Glycines")
    }

    private fun moi() = FixturesProfil.MOI.replace("\"opt_out_telemetrie\": false", champs)

    @Test
    fun laReponseSeDonneALOuverturePuisSeChangeAuProfil() {
        ouvrir()
        ecran.attendreTexte("Mesure d’audience")
        ecran.attendreTexte(QUESTION)
        ecran.onNodeWithTag(ReperesMesure.OUI).assertIsNotSelected()
        ecran.onNodeWithTag(ReperesMesure.NON).assertIsNotSelected()
        // À quoi sert un Oui, puis les droits de la personne, sous les deux réponses (coprofirst#4255).
        ecran.attendreTexte("Votre accord aide à voir ce qui sert vraiment")
        ecran.attendreTexte("Conformément au RGPD, vous pouvez exercer vos droits")
        ecran.amenerTag(ReperesMesure.POLITIQUE)
        assertEquals(
            "le lien au bord du texte qui le précède (#799)",
            ecran.onNodeWithText("Vos droits (RGPD)").getUnclippedBoundsInRoot().left.value,
            ecran.onNodeWithText("Politique de confidentialité", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value, 0.6f,
        )
        assertTrue("une page vue avant la réponse attend dans la file", mesure.file.isNotEmpty())
        ecran.toucherTag(ReperesMesure.OUI)
        ecran.attendreTexte("Votre accord est enregistré.")
        ecran.attendreDisparition(hasText(QUESTION))
        assertEquals("elle ne porte pas le compte : jetée", emptyList<String>(), mesure.file)

        ecran.ouvrirLaPageDePlus("profil")
        ecran.attendreTexte("Camille EXEMPLE")
        ecran.amenerTag(ReperesMesure.OUI).assertIsSelected()
        ecran.toucherTag(ReperesMesure.NON)
        ecran.attendreTexte("C’est noté : vos visites sont comptées sans votre nom, et vos données de navigation sont effacées.")
        ecran.amenerTag(ReperesMesure.NON).assertIsSelected()
        ecran.amenerTag(ReperesMesure.OUI).assertIsNotSelected()
        assertEquals(listOf("""{"opt_out_telemetrie":false,"anonyme":true}""", """{"opt_out_telemetrie":true,"anonyme":true}"""), reponses.toList())
    }

    /** #769 : l'ancien « Non » se redemande, en disant pourquoi ; rien n'est coché, et rien ne part avant la réponse. */
    @Test
    fun laQuestionReposeeDitPourquoiPuisCompteSansLeNom() {
        champs = "\"opt_out_telemetrie\": true, \"telemetrie_a_demander\": false, \"telemetrie_muette\": true, \"telemetrie_question_reposee\": true"
        ouvrir()
        ecran.attendreTexte("La mesure d’audience change : avec « Non », vos visites sont désormais comptées de façon anonyme. Merci de répondre à nouveau.")
        ecran.attendreTexte("vos visites sont seulement comptées, sans votre nom")
        ecran.onNodeWithTag(ReperesMesure.NON).assertIsNotSelected().assertTextEquals("Non, anonyme")
        ecran.onNodeWithTag(ReperesMesure.OUI).assertIsNotSelected().assertTextEquals("Oui, avec mon nom")
        assertEquals("un « Non » d'avant : rien ne part", emptyList<String>(), mesure.file)
        ecran.toucherTag(ReperesMesure.NON)
        ecran.attendreTexte("C’est noté : vos visites sont comptées sans votre nom, et vos données de navigation sont effacées.")
        ecran.attendreDisparition(hasText(QUESTION))
        assertEquals(listOf("""{"opt_out_telemetrie":true,"anonyme":true}"""), reponses.toList())
        ecran.ouvrirLaPageDePlus("profil")
        ecran.attendreTexte("Camille EXEMPLE")
        ecran.amenerTag(ReperesMesure.NON).assertIsSelected()
        assertTrue("les pages partent, sans le nom", mesure.file.isNotEmpty())
        assertFalse("« Plus tard » ne vaut que dans la fenêtre", existe(ReperesMesure.PLUS_TARD))
    }

    /** #769 : « Plus tard » remet la question, sans rien répondre ; un échec ne se dit pas. */
    @Test
    fun plusTardNEstNiUneReponseNiUneFermeture() {
        ouvrir()
        ecran.attendreTexte(QUESTION)
        assertFalse("la question ne change que pour qui avait répondu", existe(ReperesMesure.REPOSEE))
        ecran.toucherTag(ReperesMesure.PLUS_TARD)
        ecran.attendreDisparition(hasText(QUESTION))
        ecran.attendreQue("le report envoyé") { reports.size == 1 }
        ecran.waitForIdle()
        assertFalse("un échec ne se dit pas", ecran.onAllNodes(hasText("Panne.", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertTrue(reponses.toString() + fermetures, reponses.isEmpty() && fermetures.isEmpty())
    }

    @Test
    fun fermerLaFenetreNEstPasRepondre() {
        ouvrir()
        ecran.attendreTexte(QUESTION)
        ecran.toucherTag(ReperesMesure.FERMER)
        ecran.attendreDisparition(hasText(QUESTION))
        ecran.ouvrirLaPageDePlus("profil")
        ecran.attendreTexte("Camille EXEMPLE")
        ecran.amenerTag(ReperesMesure.OUI).assertIsNotSelected()
        ecran.amenerTag(ReperesMesure.NON).assertIsNotSelected()
        assertTrue(reponses.toString(), reponses.isEmpty())
    }

    /** Le serveur retient la fermeture ; un échec ne se dit pas (coprofirst#4255). */
    @Test
    fun laFenetreFermeeSeDitAuServeur() {
        ouvrir()
        ecran.attendreTexte(QUESTION)
        ecran.toucherTag(ReperesMesure.FERMER)
        ecran.attendreDisparition(hasText(QUESTION))
        ecran.attendreQue("la fermeture envoyée") { fermetures.size == 1 }
        ecran.waitForIdle()
        assertFalse("un échec ne se dit pas", ecran.onAllNodes(hasText("Panne.", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertTrue(reponses.toString(), reponses.isEmpty())
    }

    /** À la première venue, le serveur ne la fait pas poser : la résidence s'ouvre seule, et le choix reste au Profil. */
    @Test
    fun aLaPremiereVenueLaQuestionNeSePosePas() {
        champs = "\"opt_out_telemetrie\": true, \"telemetrie_a_demander\": true"
        ouvrir()
        ecran.ouvrirLaPageDePlus("profil")
        ecran.attendreTexte("Camille EXEMPLE")
        assertFalse(existe(ReperesMesure.FERMER))
        ecran.amenerTag(ReperesMesure.OUI).assertIsNotSelected()
    }

    /** À la première connexion, « Garder la session ? » d'abord, la question ensuite : jamais deux fenêtres l'une sur l'autre. */
    @Test
    fun laQuestionAttendLaGardeDeLaSession() {
        ouvrir(gardees = SessionsGardeesEnMemoire())
        ecran.attendreTag(ReperesGarde.PLUS_TARD)
        // Le compte est lu avant d'ouvrir : la question serait déjà là si elle n'attendait pas.
        ecran.waitForIdle()
        assertFalse(existe(ReperesMesure.OUI))
        ecran.toucherTag(ReperesGarde.PLUS_TARD)
        ecran.attendreTexte(QUESTION)
        assertFalse(existe(ReperesGarde.PLUS_TARD))
    }

    /** Un lien ou une notification mène d'abord à son écran : la question déjà posée se ferme, sans réponse. */
    @Test
    fun unLienFermeLaQuestionPosee() {
        ouvrir()
        ecran.attendreTexte(QUESTION)
        ecran.runOnUiThread { parcours.suivreLien("https://residence.exemple.test/tickets/12") }
        ecran.attendreDisparition(hasText(QUESTION))
        ecran.attendreTexte("Dossier")
        assertTrue(reponses.toString(), reponses.isEmpty())
    }

    private fun existe(repere: String) = ecran.onAllNodes(hasTestTag(repere)).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val QUESTION = "Acceptez-vous que les pages que vous ouvrez soient rattachées à votre compte ? L'administration du site voit " +
            "alors qui utilise le site et quels comptes ne viennent plus. Ces données restent sur le site et ne sont jamais partagées " +
            "avec des tiers."
    }
}
