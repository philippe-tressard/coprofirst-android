// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.acces.DemandesSimulees
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.demandes.ReperesDemandes
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.VersionContrat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Ce que le conseil a commencé d'écrire sur une demande, et ce qui se passe à côté pendant ce temps (relecture de #812). */
@RunWith(AndroidJUnit4::class)
class SaisiesDesDemandesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val demandes = DemandesSimulees()
    private val conseil = ResidenceSimuleeCS().also { it.demandes = demandes }

    /** La lecture dont la réponse attend (`MÉTHODE /chemin?requête`, exacte), et ce qui la libère. */
    @Volatile
    private var retenue: Pair<String, CountDownLatch>? = null
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(requete = true) { methode, chemin, corps ->
            retenue?.takeIf { it.first == "$methode $chemin" }?.second?.await(20, TimeUnit.SECONDS)
            conseil.repondre(methode, chemin, corps)
        }
    }

    @After
    fun fermer() {
        lacher()
        serveur.close()
    }

    private fun retenir(lecture: String) {
        retenue = lecture to CountDownLatch(1)
    }

    private fun lacher() {
        retenue?.second?.countDown()
    }

    private fun ouvrir(sous: String? = null) {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = VersionContrat.DEMANDES_DE_BADGE.toString()))
        ecran.setContent { ThemeCoproFirst { EcranEspaceCS(contexteEspaceCS(session).copy(ongletVise = OngletVise("badges", sous))) } }
    }

    private fun geste(nom: String) = ReperesDemandes.geste(nom)

    /** Les lectures de la liste des demandes ouvertes. */
    private fun lectures() = conseil.recues.count { it.startsWith("GET /api/acces/demandes?") && "closes" !in it }

    private fun tirerPourActualiser() {
        val avant = lectures()
        ecran.waitForIdle()
        val liste = ecran.onAllNodes(hasScrollToNodeAction()).onFirst()
        liste.performScrollToIndex(0)
        liste.performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.95f) }
        ecran.attendreQue("la liste se relit") { lectures() > avant }
    }

    /** L'erreur d'une feuille part avec elle : la suivante s'ouvre sans. */
    @Test
    fun lErreurDUneFeuilleNePasseASaVoisine() {
        demandes.suite = listOf("facturation")
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.toucherTag(geste("facturation.relire"))
        ecran.attendreTexte("Votre badge")
        demandes.faiteAilleurs = true
        ecran.toucherTag(ReperesDemandes.APERCU)
        ecran.attendreTexte("Cette étape est déjà faite")
        ecran.toucherTexte("Annuler")
        ecran.attendreDisparitionTag(ReperesDemandes.APERCU)
        ecran.toucherTag(ReperesDemandes.STOCK_AJOUTER)
        ecran.attendreTag(ReperesDemandes.STOCK_ENREGISTRER)
        assertEquals(0, ecran.onAllNodes(hasText("Cette étape est déjà faite")).fetchSemanticsNodes().size)
    }

    /** L'entrée en stock enregistrée, les demandes se relisent encore : l'aperçu ouvert entre-temps se confirme sans les attendre. */
    @Test
    fun lApercuNAttendPasLesRelecturesDUneEntreeEnStock() {
        demandes.suite = listOf("facturation")
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.toucherTag(ReperesDemandes.STOCK_AJOUTER)
        ecran.amenerTag(ReperesDemandes.stockCase("telecommande-tous")).performTextReplacement("417D5927")
        retenir(LISTE)
        val avant = lectures()
        ecran.toucherTag(ReperesDemandes.STOCK_ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesDemandes.STOCK_ENREGISTRER)
        ecran.toucherTag(geste("facturation.relire"))
        ecran.attendreTexte("Votre badge")
        assertEquals("la relecture attend encore", avant, lectures())
        ecran.onNodeWithTag(ReperesDemandes.APERCU).assertIsEnabled()
        lacher()
    }

    /** Tirer la liste relit les demandes, et garde ce qui est commencé : le motif, le commentaire, le code. */
    @Test
    fun actualiserGardeCeQuiEstEcrit() {
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.toucherTag(geste("commentaire"))
        ecran.amenerTag(geste("commentaire.texte")).performTextReplacement("Déjà trois badges.")
        ecran.amenerTag(geste("code.autre")).performTextReplacement("V-9001")
        ecran.toucherTag(geste("refuser"))
        ecran.amenerTag(geste("refuser.motif")).performTextReplacement("Un badge par occupant.")
        // La liste revient la première : la demande dépliée se charge encore, ses champs ont quitté l'écran.
        retenir("GET /api/acces/demandes/$id")
        tirerPourActualiser()
        ecran.amenerTag(ReperesDemandes.carte(id))
        ecran.attendreDisparitionTag(geste("commentaire.texte"))
        ecran.onNodeWithTag(geste("refuser.motif")).assertDoesNotExist()
        lacher()
        ecran.amenerTag(geste("commentaire.texte")).assertTextContains("Déjà trois badges.")
        ecran.amenerTag(geste("code.autre")).assertTextContains("V-9001")
        ecran.amenerTag(geste("refuser.motif")).assertTextContains("Un badge par occupant.")
    }

    /** Un commentaire enregistré pendant qu'on corrige la remise ne referme pas la correction. */
    @Test
    fun commenterNeRefermePasLEtapeReprise() {
        demandes.suite = listOf("remise", "facturation")
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.toucherTag(geste("remise.par"))
        ecran.toucherTag(ReperesDemandes.remettant(2))
        ecran.toucherTag(ReperesDemandes.lieu("main_propre"))
        ecran.toucherTag(geste("remise.valider"))
        ecran.toucherTag(geste("remise.reprendre"))
        ecran.toucherTag(ReperesDemandes.lieu("bal_demandeur"))
        ecran.toucherTag(geste("commentaire"))
        ecran.amenerTag(geste("commentaire.texte")).performTextReplacement("Remis à la gardienne.")
        ecran.toucherTag(geste("commentaire.enregistrer"))
        ecran.attendreTexte("Commentaire enregistré")
        ecran.amenerTag(ReperesDemandes.lieu("bal_demandeur")).assertIsSelected()
        ecran.toucherTag(geste("remise.valider"))
        ecran.attendreTag(geste("facturation.relire"))
    }

    /** Le stock ne se lit pas : on le dit, et l'entrée demandée ne s'ouvre pas plus tard toute seule. */
    @Test
    fun unStockIllisibleNOuvreRienPlusTard() {
        demandes.vider(DemandesSimulees.VIGIK)
        val id = demandes.demander()
        demandes.enPanne = "GET /acces/stock"
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.toucherTag(geste("recu"))
        ecran.attendreTexte(PANNE)
        demandes.enPanne = null
        tirerPourActualiser()
        ecran.amenerTag(ReperesDemandes.STOCK_AJOUTER)
        assertEquals(0, ecran.onAllNodesWithTag(ReperesDemandes.STOCK_ENREGISTRER).fetchSemanticsNodes().size)
    }

    /** Un badge reçu sert à toutes les demandes qui l'attendaient, pas à la seule dépliée. */
    @Test
    fun lEntreeEnStockRelitLesAutresDemandes() {
        demandes.vider(DemandesSimulees.VIGIK)
        val premiere = demandes.demander()
        val seconde = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(premiere))
        ecran.toucherTag(geste("recu"))
        ecran.amenerTag(ReperesDemandes.stockCase("vigik-tous")).performTextReplacement("V-3001\nV-3002")
        ecran.toucherTag(ReperesDemandes.STOCK_ENREGISTRER)
        ecran.attendreTexte("Prendre V-3001")
        ecran.attendreQue("l'autre carte n'attend plus") {
            runCatching { ecran.amenerTag(ReperesDemandes.carte(seconde)).assert(hasText("En attente de stock", substring = true).not()) }.isSuccess
        }
    }

    /** Les demandes closes ne se lisent pas : le lien qui en vise une le dit, puis l'ouvre quand elles se lisent. */
    @Test
    fun leLienDUneDemandeCloseDitLaPanne() {
        val id = demandes.demander()
        demandes.repondre("POST", "/acces/demandes/$id/refus", "", """{"motif": "Doublon"}""")
        demandes.enPanne = "GET /acces/demandes?etat=closes"
        ouvrir(sous = "demande-acces-$id")
        ecran.attendreTexte(PANNE)
        demandes.enPanne = null
        tirerPourActualiser()
        ecran.attendreTexte("Doublon")
    }

    private companion object {
        const val LISTE = "GET /api/acces/demandes?etat=ouvertes"
        const val PANNE = "La résidence n'a pas pu répondre. Réessayez dans un instant."
    }
}
