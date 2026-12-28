// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.NavigationEntree
import fr.coprofirst.app.entree.REPERE_AVIS_SORTIE
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.entree.entrerDansLaResidence
import fr.coprofirst.app.navigation.ouvrirLaPageDePlus
import fr.coprofirst.app.session.VersionContrat
import java.util.concurrent.CopyOnWriteArrayList
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plus › Profil › Supprimer mon compte, là où l'installation efface aussitôt (#772) : l'écran le dit d'abord, le mot de passe
 * est exigé, et le compte effacé ramène à la connexion. L'écran d'une installation plus ancienne : `ProfilInterfaceTest`.
 */
@RunWith(AndroidJUnit4::class)
class SuppressionImmediateInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()
    private val envois = CopyOnWriteArrayList<String>()

    /** Le compte n'existe plus : toute requête de sa session est refusée. */
    @Volatile
    private var efface = false

    @Volatile
    private var demonstration = false

    private val residence = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val chemin = request.url.encodedPath
            return when {
                chemin.endsWith("/config") -> reponseJson(200, """{"site_nom": "Les Glycines", "version_contrat": "${VersionContrat.SUPPRESSION_IMMEDIATE}"}""")
                efface -> reponseJson(401, "{}")
                chemin.endsWith("/auth/login") -> reponseJson(200, "{}")
                chemin.endsWith("/auth/me") -> reponseJson(200, FixturesProfil.MOI)
                chemin.endsWith("/auth/demande-suppression") -> if (request.method == "POST") supprimer(request.body?.utf8().orEmpty()) else etat(request)
                else -> reponseJson(404, """{"detail": "Introuvable."}""")
            }
        }
    }

    /** Sans l'annonce, le serveur dirait la demande : l'écran ne lirait pas ses raisons. */
    private fun etat(request: RecordedRequest) =
        reponseJson(200, if (request.url.queryParameter("effacement_immediat") == "true") FixturesProfil.ETAT_IMMEDIAT else FixturesProfil.ETAT_SANS_DEMANDE)

    private fun supprimer(corps: String): MockResponse {
        envois += corps
        return when {
            "\"refuse\"" in corps -> reponseJson(400, FixturesProfil.MOT_DE_PASSE_INCORRECT)
            demonstration -> reponseJson(201, FixturesProfil.COMPTE_CONSERVE)
            else -> reponseJson(201, FixturesProfil.COMPTE_EFFACE).also { efface = true }
        }
    }

    @Before
    fun ouvrirLaFeuille() {
        serveur.serveur.dispatcher = residence
        val parcours = serveur.parcours()
        ecran.setContent { NavigationEntree(serveur.apparence(), parcours) }
        ecran.entrerDansLaResidence("residence.exemple.test", "Les Glycines")
        ecran.ouvrirLaPageDePlus("profil")
        ecran.amenerTag(ReperesProfil.SUPPRESSION_DEMANDER)
        ecran.attendreTexte("La suppression est prise en compte immédiatement, sans retour arrière.")
        ecran.toucherTag(ReperesProfil.SUPPRESSION_DEMANDER)
    }

    @After
    fun fermer() = serveur.close()

    private fun champ(repere: String) = ecran.onNodeWithTag(repere)

    @Test
    fun leCompteSEffaceEtLAppRevientALaConnexion() {
        ecran.attendreTexte("Les badges d'accès restent attachés à leur lot")
        // La page dessous a ses propres demandes (« Demander une modification ») : seules celles de la suppression comptent.
        listOf("demande de suppression", "demander la suppression", "confirmer la demande").forEach {
            assertTrue("l'écran dit encore « $it »", ecran.onAllNodes(hasText(it, substring = true, ignoreCase = true)).fetchSemanticsNodes().isEmpty())
        }
        ecran.amenerTag(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER)
        champ(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER).assertIsNotEnabled()

        // Un mot de passe refusé : la phrase du serveur, la feuille reste.
        champ(ReperesProfil.FEUILLE_SUPPRESSION_MOT_DE_PASSE).performTextInput("refuse")
        ecran.toucherTag(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER)
        ecran.attendreTexte("Mot de passe incorrect.")

        champ(ReperesProfil.FEUILLE_SUPPRESSION_MOT_DE_PASSE).performTextClearance()
        champ(ReperesProfil.FEUILLE_SUPPRESSION_MOT_DE_PASSE).performTextInput("secret")
        ecran.toucherTag(ReperesProfil.FEUILLE_SUPPRESSION_RAISON)
        ecran.toucherTexte("Départ du locataire")
        champ(ReperesProfil.FEUILLE_SUPPRESSION_MOTIF).performTextInput("Je déménage")
        ecran.toucherTag(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER)

        ecran.attendreTag(REPERE_AVIS_SORTIE)
        champ(REPERE_AVIS_SORTIE).assertTextContains("Votre compte a été supprimé.")
        assertTrue("la session n'a pas expiré", ecran.onAllNodes(hasText("expiré", substring = true)).fetchSemanticsNodes().isEmpty())
        assertEquals(
            """{"mot_de_passe":"secret","motif":"Je déménage","effacement_immediat":true,"raison":"depart_locataire"}""",
            envois.last().replace(Regex("\\s*([:,{}])\\s*"), "$1"),
        )
    }

    /** La démonstration garde ses comptes : elle le dit, et la session reste ouverte. */
    @Test
    fun laDemonstrationGardeLeCompteEtLaSession() {
        demonstration = true
        champ(ReperesProfil.FEUILLE_SUPPRESSION_MOT_DE_PASSE).performTextInput("secret")
        ecran.toucherTag(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER)
        ecran.attendreTexte("Démonstration : le compte est conservé.")
        ecran.amenerTag(ReperesProfil.SUPPRESSION_DEMANDER)
        assertEquals("aucune raison, aucun commentaire", """{"mot_de_passe":"secret","effacement_immediat":true}""", envois.single())
    }
}
