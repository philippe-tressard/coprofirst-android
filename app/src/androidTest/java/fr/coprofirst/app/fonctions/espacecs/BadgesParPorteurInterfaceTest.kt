// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Reconstruction
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.onglets.toucherLOnglet
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Le parc des badges plié par porteur (coprofirst#4423, `badges-par-porteur.spec.ts` du site) ; les règles : `ParcParPorteurTest`. */
@RunWith(AndroidJUnit4::class)
class BadgesParPorteurInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }
    private val reconstruction = Reconstruction(ecran)

    @After
    fun fermer() = serveur.close()

    private fun ouvrir() {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines")))
        ecran.setContent { ThemeCoproFirst { reconstruction.Contenu { EcranEspaceCS(contexte) } } }
        ecran.toucherLOnglet("badges")
        // Les demandes et le stock la précèdent : sur un petit écran, elle ne se compose qu'une fois amenée.
        ecran.amenerTag(ReperesEspaceCS.BADGES_RECHERCHE)
    }

    /** L'état que TalkBack lit sur la ligne d'un porteur. */
    private fun lireSurLaLigne(porteur: String, etat: String) {
        ecran.amenerTag(porteur)
        ecran.attendre(hasTestTag(porteur) and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, etat))
    }

    private fun aucun(vararg acces: String) = acces.forEach {
        assertTrue(it, ecran.onAllNodesWithTag(ReperesEspaceCS.badge(it)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun unSeulPorteurOuvertAvecBadgesEtTelecommandes() {
        ouvrir()
        lireSurLaLigne(BASILE, "Replié")
        lireSurLaLigne(ALIX, "Replié")
        ecran.attendreTag(ALIX, "2 accès")
        aucun("vigik-1", "vigik-2", "telecommande-3")

        ecran.toucherTag(ALIX)
        lireSurLaLigne(ALIX, "Déplié")
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-1")).assertIsDisplayed()
        ecran.amenerTag(ReperesEspaceCS.badge("telecommande-3")).assertIsDisplayed()

        ecran.toucherTag(BASILE)
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-2")).assertIsDisplayed()
        lireSurLaLigne(ALIX, "Replié")
        aucun("vigik-1", "telecommande-3")

        ecran.toucherTag(BASILE)
        lireSurLaLigne(BASILE, "Replié")
        aucun("vigik-2")
        // Le porteur que le serveur sert « — » se dit.
        ecran.amenerTag(PERSONNE)
        ecran.attendreTag(PERSONNE, "Porteur non renseigné")
    }

    /** #841 : la clé servie sépare deux homonymes ; l'un n'emporte ni les accès ni l'ouverture de l'autre. */
    @Test
    fun deuxHomonymesOntChacunLeurLigne() {
        residence.homonymeAuParc = true
        ouvrir()
        val homonyme = ReperesEspaceCS.badgesPorteur("vigik-9")
        ecran.amenerTag(ALIX)
        ecran.attendreTag(ALIX, "2 accès")
        // Sur un petit écran, la seconde ligne est sous le bord : la liste ne la compose qu'en y défilant.
        ecran.amenerTag(homonyme)
        ecran.attendreTag(homonyme, "1 accès")
        ecran.toucherTag(homonyme)
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-9")).assertIsDisplayed()
        lireSurLaLigne(ALIX, "Replié")
        aucun("vigik-1", "telecommande-3")
        ecran.toucherTag(ALIX)
        ecran.amenerTag(ReperesEspaceCS.badge("telecommande-3")).assertIsDisplayed()
        lireSurLaLigne(homonyme, "Replié")
        aucun("vigik-9")
    }

    @Test
    fun unPorteurSeulARepondreSOuvreSansGeste() {
        ouvrir()
        chercher("TC-0042")
        val alix = ReperesEspaceCS.badgesPorteur("telecommande-3")
        lireSurLaLigne(alix, "Déplié")
        ecran.amenerTag(ReperesEspaceCS.badge("telecommande-3")).assertIsDisplayed()
        ecran.toucherTag(alix)
        ecran.attendreDisparitionTag(ReperesEspaceCS.badge("telecommande-3"))
        // Replié à la main, il se rouvre à la recherche suivante, et au filtre suivant.
        chercher("4521")
        lireSurLaLigne(ALIX, "Déplié")
        ecran.toucherTag(ALIX)
        lireSurLaLigne(ALIX, "Replié")
        ecran.toucherTag(ReperesEspaceCS.badgesType(TypeAcces.Vigik.code))
        lireSurLaLigne(ALIX, "Déplié")
    }

    @Test
    fun lePorteurOuvertSurvitALaReconstruction() {
        ouvrir()
        ecran.toucherTag(ALIX)
        lireSurLaLigne(ALIX, "Déplié")
        reconstruction.reconstruire()
        lireSurLaLigne(ALIX, "Déplié")
        ecran.amenerTag(ReperesEspaceCS.badge("telecommande-3")).assertIsDisplayed()
    }

    /**
     * #539 : un porteur qui détient beaucoup — le stock — se compose à la fenêtre visible. Et l'accordéon (`standards/11` §18) : ouvert,
     * on descend, on ouvre le suivant ; deux cents accès quittent la liste au-dessus, la ligne touchée reste sous le doigt.
     */
    @Test
    fun ouvrirLeSuivantApresUnLongPorteurLeLaisseSousLeDoigt() {
        residence.grandParc = 200
        ouvrir()
        val long = ReperesEspaceCS.badgesPorteur("vigik-${FixturesEspaceCS.PREMIER_DU_GRAND_PARC}")
        ecran.toucherTag(long)
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-${FixturesEspaceCS.PREMIER_DU_GRAND_PARC}")).assertIsDisplayed()
        val dernier = "vigik-${FixturesEspaceCS.PREMIER_DU_GRAND_PARC + 199}"
        aucun(dernier)
        ecran.amenerTag(ReperesEspaceCS.badge(dernier)).assertIsDisplayed()

        val avant = ecran.amenerTag(PERSONNE).fetchSemanticsNode().boundsInRoot.top
        ecran.toucherTag(PERSONNE)
        ecran.attendre(hasTestTag(PERSONNE) and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Déplié"))
        // Sans défiler : c'est ce que voit qui vient de toucher.
        val apres = ecran.onNodeWithTag(PERSONNE).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        // Au début de la liste, rien ne la tiendrait plus bas : un écran plus haut que ce qui la précède la laisse remonter jusque-là.
        val auDebut = ecran.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasTestTag(PERSONNE))).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].value() == 0f
        if (!auDebut || apres > avant) assertEquals("la ligne touchée n'a pas bougé", avant, apres, 1f)
        aucun(dernier)
        lireSurLaLigne(long, "Replié")
    }

    private fun chercher(texte: String) = ecran.amenerTag(ReperesEspaceCS.BADGES_RECHERCHE).performTextReplacement(texte)

    private companion object {
        /** Une ligne se repère par le premier accès qu'elle montre. */
        val BASILE = ReperesEspaceCS.badgesPorteur("vigik-2")
        val ALIX = ReperesEspaceCS.badgesPorteur("vigik-1")
        val PERSONNE = ReperesEspaceCS.badgesPorteur("telecommande-5")
    }
}
