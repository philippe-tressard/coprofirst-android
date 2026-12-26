// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.monlot.FixturesBauxCS
import fr.coprofirst.app.fonctions.monlot.FixturesHistorique
import fr.coprofirst.app.fonctions.monlot.ReperesMonLot
import fr.coprofirst.app.fonctions.monlot.ResidenceSimulee
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Espace CS › Baux (coprofirst#3918, #656) à l'écran, né des arrivants de #636 (coprofirst#3778) :
 * le conseil enregistre le locataire qui emménage, puis
 * corrige ou termine un bail sans bailleur — contre la résidence simulée, par le vrai client. Les repères sont
 * ceux de `ReperesEspaceCS` (les identifiants de l'iOS) ; « Enregistrer », celui des feuilles de Mes lots.
 */
@RunWith(AndroidJUnit4::class)
class BauxCSInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private var residence = ResidenceSimulee()
    private val serveur = ServeurDeTest()

    /** L'onglet ; `servie` tient ses réponses. */
    private fun ouvrir(servie: ResidenceSimulee = ResidenceSimulee(), contrat: VersionContrat = VersionContrat.PLANCHER) {
        residence = servie
        serveur.serveur.dispatcher = repartiteur(repondre = servie::repondre)
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat.toString()))
        ecran.setContent {
            ThemeCoproFirst {
                // Le cadre de l'Espace CS, réduit à ce que l'onglet emploie : l'avis et le défilement.
                val avis = remember { AvisDuGeste() }
                AvisEphemere(avis, Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        OngletBauxCS(ServiceBauxCSApi(session), avis, actualisation = 0)
                    }
                }
            }
        }
    }

    private fun ouvrirAvecBadges(): Unit = ouvrir(ResidenceSimulee(bauxDuConseil = FixturesBauxCS.BAUX))

    @After
    fun fermer() = serveur.close()

    @Test
    fun leConseilEnregistreUnArrivantSurDeuxLots() {
        ouvrir()
        // La liste du conseil montre tous les baux, dont le bail sans bailleur, et dit qu'il n'a pas de bailleur inscrit.
        ecran.attendreTexte("Camille EXEMPLE")
        ecran.attendreTexte("Sans bailleur inscrit")
        ecran.toucherTag(ReperesEspaceCS.NOUVEL_ARRIVANT)
        ecran.attendreTag(ReperesEspaceCS.ARRIVANT_LOTS)
        // Sans lot ni nom, « Enregistrer » reste éteint.
        ecran.amenerTag(ReperesMonLot.ENREGISTRER)
        ecran.onNodeWithTag(ReperesMonLot.ENREGISTRER).assertIsNotEnabled()
        // Le lot d'un bail se nomme de même dans la liste, sous la feuille : c'est la case qu'on touche.
        listOf("Bât. B / Place 5 & 6 (lot 450)", "Bât. A / Logement 21 (lot 15)").forEach {
            ecran.toucher(hasText(it) and hasAnyAncestor(hasTestTag(ReperesEspaceCS.ARRIVANT_LOTS)))
        }
        ecran.toucherTag(ReperesEspaceCS.ARRIVANT_NOM)
        ecran.onNodeWithTag(ReperesEspaceCS.ARRIVANT_NOM).performTextInput("Essai")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Locataire enregistré")
        // La liste est relue : le locataire arrive sur ses deux lots, et le bail du lot 15 qu'il remplace est terminé.
        ecran.attendreTexte("Essai")
        ecran.waitUntil(DELAI_MS) {
            residence.recues.any { it.startsWith("POST /api/bailleur/arrivants ") && it.contains("\"lot_ids\":[15,450]") }
        }
    }

    @Test
    fun leConseilCorrigePuisTermineUnBailSansBailleur() {
        ouvrir()
        ecran.attendreTexte("Camille EXEMPLE")
        ecran.toucherTag(ReperesEspaceCS.corriger(6))
        ecran.attendreTexte("Corriger le bail")
        ecran.toucherTag(ReperesEspaceCS.ARRIVANT_NOM)
        ecran.onNodeWithTag(ReperesEspaceCS.ARRIVANT_NOM).performTextInput("Bis")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Bail corrigé")
        ecran.waitUntil(DELAI_MS) { residence.recues.any { it.startsWith("PATCH /api/bailleur/arrivants/6 ") } }
        ecran.toucherTag(ReperesEspaceCS.terminer(6))
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Bail terminé")
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasTestTag(ReperesEspaceCS.terminer(6))).fetchSemanticsNodes().isEmpty() }
    }

    /** #734 : une sortie à venir se dit « enregistrée », s'annule d'un toucher, et le bail reprend. */
    @Test
    fun leConseilAnnuleUneSortieEnregistree() {
        ouvrir(ResidenceSimulee(bauxDuConseil = FixturesBauxCS.AVEC_UNE_SORTIE), VersionContrat.SORTIE_ANNULABLE)
        ecran.attendreTexte("31/03/2099 inclus")
        ecran.attendreTexte("Sortie enregistrée :")
        ecran.attendreDisparitionTag(ReperesEspaceCS.annulerSortie(7))
        ecran.toucherTag(ReperesEspaceCS.annulerSortie(6))
        ecran.attendreTexte("Sortie annulée")
        ecran.attendreDisparitionTag(ReperesEspaceCS.annulerSortie(6))
        assertEquals(1, residence.recues.count { it.startsWith("POST /api/bailleur/arrivants/6/annuler-sortie") })
    }

    /** Une installation plus ancienne ne sait pas annuler : la sortie se lit, le geste ne s'offre pas. */
    @Test
    fun uneInstallationAncienneNAnnulePasUneSortie() {
        ouvrir(ResidenceSimulee(bauxDuConseil = FixturesBauxCS.AVEC_UNE_SORTIE))
        ecran.attendreTexte("31/03/2099 inclus")
        ecran.attendreTag(ReperesEspaceCS.terminer(6))
        ecran.attendreDisparitionTag(ReperesEspaceCS.annulerSortie(6))
    }

    @Test
    fun unePersonneSurDeuxLotsSeCorrigeEnUneFois() {
        ouvrirAvecBadges()
        // Une seule carte pour ses baux : son nom ne paraît qu'une fois.
        ecran.attendreTag(ReperesEspaceCS.corriger(7))
        assertEquals(1, ecran.onAllNodes(hasText("Camille EXEMPLE")).fetchSemanticsNodes().size)
        ecran.toucherTag(ReperesEspaceCS.corriger(6))
        ecran.attendreTexte("Son nom et ses coordonnées seront corrigés aussi sur ses autres baux en cours.")
        ecran.toucherTag(ReperesEspaceCS.ARRIVANT_NOM)
        ecran.onNodeWithTag(ReperesEspaceCS.ARRIVANT_NOM).performTextInput("Bis")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Bail corrigé")
        val corriges = residence.recues.filter { it.startsWith("PATCH") }.map { it.substringAfter("arrivants/").substringBefore(' ') }
        assertEquals("l'homonyme (8) ne suit pas", listOf("6", "7"), corriges)
    }

    /** Le premier bail est corrigé, le second refusé : le refus se dit, et la liste relue montre ce qui a changé. */
    @Test
    fun uneCorrectionArreteeEnRouteRelitLaListe() {
        ouvrirAvecBadges()
        residence.correctionEnEchec = 7
        ecran.toucherTag(ReperesEspaceCS.corriger(6))
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Bail en cours de modification")
        val lectures = residence.recues.count { it.startsWith("GET /api/bailleur/baux-du-conseil") }
        // La feuille se ferme par son action d'accessibilité : elle a sa propre fenêtre, que le retour de l'activité n'atteint pas.
        ecran.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss), useUnmergedTree = true).performSemanticsAction(SemanticsActions.Dismiss)
        ecran.waitUntil(DELAI_MS) { residence.recues.count { it.startsWith("GET /api/bailleur/baux-du-conseil") } > lectures }
    }

    @Test
    fun leConseilRemetLeBadgeRecommandeDuLot() {
        ouvrirAvecBadges()
        ecran.toucherTag(ReperesMonLot.accesDuBail(6))
        // Le recommandé est coché d'avance ; la télécommande du même numéro ne l'est pas ; le perdu ne se choisit pas.
        ecran.attendreTag(ReperesMonLot.badgeDuBail("vigik.5"))
        ecran.amenerTag(ReperesMonLot.badgeDuBail("vigik.5")).assertIsOn()
        ecran.amenerTag(ReperesMonLot.badgeDuBail("telecommande.5")).assertIsOff()
        ecran.amenerTag(ReperesMonLot.badgeDuBail("vigik.8")).assert(isToggleable().not())
        ecran.toucherTag(ReperesMonLot.BAIL_HISTORIQUE)
        ecran.attendreTexte("remis au locataire par Dominique FICTIF")
        ecran.attendreTexte("rendu à la fin du bail")
        ecran.toucherTag(ReperesMonLot.BAIL_TRANSFERER)
        ecran.attendreTexte("Accès transférés au locataire")
        assertEquals(1, residence.recues.count { it.startsWith("POST /api/bailleur/arrivants/6/remettre-acces") })
    }

    @Test
    fun toutRecupererSeConfirme() {
        ouvrirAvecBadges()
        ecran.toucherTag(ReperesMonLot.accesDuBail(6))
        ecran.attendreTag(ReperesMonLot.BAIL_TOUT_RECUPERER)
        ecran.toucherTag(ReperesMonLot.BAIL_TOUT_RECUPERER)
        ecran.attendreTag(ReperesMonLot.BAIL_TOUT_RECUPERER_CONFIRMER)
        assertTrue(residence.recues.none { it.startsWith("POST") })
        ecran.toucherTag(ReperesMonLot.BAIL_TOUT_RECUPERER_CONFIRMER)
        ecran.attendreTexte("Accès récupérés")
        assertEquals(1, residence.recues.count { it.startsWith("POST /api/bailleur/arrivants/6/rendre-acces") })
    }

    /** Un badge repris ne se recoche pas sous les doigts : la feuille se ferme, et rien ne repart au locataire. */
    @Test
    fun unBadgeReprisNeRepartPas() {
        ouvrirAvecBadges()
        ecran.toucherTag(ReperesMonLot.accesDuBail(6))
        ecran.attendreTag(ReperesMonLot.badgeDuBail("telecommande.5"))
        ecran.toucherTag(ReperesMonLot.badgeDuBail("telecommande.5"))
        ecran.toucherTag(ReperesMonLot.BAIL_RECUPERER)
        ecran.attendreTexte("Accès récupérés")
        ecran.attendreDisparitionTag(ReperesMonLot.badgeDuBail("telecommande.5"))
        ecran.attendreDisparitionTag(ReperesMonLot.BAIL_TRANSFERER)
        assertTrue(residence.recues.none { it.contains("remettre-acces") })
    }

    /** La télécommande est en main du même locataire, mais au titre du bail 6 : le bail 7 n'a rien à récupérer. */
    @Test
    fun toutRecupererManqueQuandCeBailNeDetientRien() {
        ouvrirAvecBadges()
        ecran.toucherTag(ReperesMonLot.accesDuBail(7))
        ecran.attendreTag(ReperesMonLot.badgeDuBail("telecommande.5"))
        ecran.attendreTag(ReperesMonLot.BAIL_TRANSFERER)
        ecran.attendreDisparitionTag(ReperesMonLot.BAIL_TOUT_RECUPERER)
    }

    /** Le message de bienvenue : jamais au groupe d'office, et le bouton disparaît une fois publié (#670). */
    @Test
    fun leMessageDeBienvenueSePublieUneFois() {
        ouvrirAvecBadges()
        ecran.attendreTag(ReperesEspaceCS.bienvenue(6))
        // Le locataire du bail 9 a déjà le sien.
        ecran.attendreDisparitionTag(ReperesEspaceCS.bienvenue(9))
        ecran.toucherTag(ReperesEspaceCS.bienvenue(6))
        ecran.attendreTexte("Il ne se publie qu'une fois.")
        ecran.amenerTag(ReperesEspaceCS.BIENVENUE_AU_GROUPE).assertIsOff()
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Message de bienvenue publié")
        ecran.attendreTag(ReperesMonLot.accesDuBail(6))
        ecran.attendreDisparitionTag(ReperesEspaceCS.bienvenue(6))
        assertTrue(residence.recues.any { it.startsWith("POST /api/bailleur/arrivants/6/bienvenue") && it.contains("false") })
    }

    /** La diffusion éteinte : l'avis dit que rien n'est parti au groupe, malgré la case cochée. */
    @Test
    fun leGroupeEteintSeDit() {
        ouvrir(ResidenceSimulee(bauxDuConseil = FixturesBauxCS.BAUX).apply { diffusionAuGroupe = false })
        ecran.toucherTag(ReperesEspaceCS.bienvenue(6))
        ecran.toucherTag(ReperesEspaceCS.BIENVENUE_AU_GROUPE)
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("La diffusion WhatsApp est désactivée")
    }

    /** « Auto » remet les recommandés d'un geste, et le dit ; une seconde fois, il n'y a plus rien à remettre. */
    @Test
    fun autoAffecteLesBadgesRecommandes() {
        ouvrirAvecBadges()
        ecran.toucherTag(ReperesMonLot.accesAuto(6))
        ecran.attendreTexte("1 accès affecté automatiquement")
        ecran.toucherTag(ReperesMonLot.accesAuto(6))
        ecran.attendreTexte("Aucun accès à affecter automatiquement")
        assertEquals(1, residence.recues.count { it.startsWith("POST /api/bailleur/arrivants/6/remettre-acces") })
    }

    /** Un copropriétaire est inscrit : le conseil lit les badges de son lot, sans case, ni bouton, ni « Auto ». */
    @Test
    fun unCoproprietaireInscritDecideSeul() {
        ouvrirAvecBadges()
        ecran.attendreTag(ReperesMonLot.accesAuto(6))
        ecran.attendreDisparitionTag(ReperesMonLot.accesAuto(9))
        ecran.toucherTag(ReperesMonLot.accesDuBail(9))
        ecran.attendreTexte("Un copropriétaire est inscrit sur ce lot : il décide seul de ses badges.")
        ecran.attendreTag(ReperesMonLot.badgeDuBail("vigik.5"))
        ecran.amenerTag(ReperesMonLot.badgeDuBail("vigik.5")).assert(isToggleable().not())
        ecran.attendreDisparitionTag(ReperesMonLot.BAIL_TRANSFERER)
        ecran.attendreDisparitionTag(ReperesMonLot.BAIL_TOUT_RECUPERER)
    }

    /** #667 : sous son bail, un badge se remet puis se rend d'un toucher, et la liste relue le montre. */
    @Test
    fun unBadgeSeRemetPuisSeRendSousSonBail() {
        ouvrirAvecBadges()
        ecran.toucherTag(ReperesMonLot.remettreBadge(6, "vigik.5"))
        ecran.attendreTexte("A4F21C15 remis au locataire")
        ecran.attendreDisparitionTag(ReperesMonLot.remettreBadge(6, "vigik.5"))
        ecran.toucherTag(ReperesMonLot.rendreBadge(6, "vigik.5"))
        ecran.attendreTexte("A4F21C15 rendu au bailleur")
        ecran.attendreTag(ReperesMonLot.remettreBadge(6, "vigik.5"))
        val gestes = residence.recues.filter { it.startsWith("POST") }.map { it.substringBefore(" {") }
        assertEquals(listOf("POST /api/bailleur/arrivants/6/remettre-acces", "POST /api/bailleur/arrivants/6/rendre-acces"), gestes)
        // Chez un copropriétaire inscrit, le conseil lit le badge, sans geste ; le badge perdu ne part pas.
        ecran.amenerTag(ReperesMonLot.badgesDuBail(9))
        ecran.attendreDisparitionTag(ReperesMonLot.remettreBadge(9, "vigik.14"))
        ecran.attendreDisparitionTag(ReperesMonLot.remettreBadge(6, "vigik.8"))
    }

    /** « Je n'ai pas pu lire » n'est pas « aucun badge », et les baux restent. */
    @Test
    fun desBadgesIllisiblesSeDisentSousLeBail() {
        ouvrir(ResidenceSimulee(bauxDuConseil = FixturesBauxCS.BAUX).apply { badgesIllisibles = true })
        ecran.attendreTag(ReperesEspaceCS.corriger(6))
        assertEquals(4, ecran.onAllNodes(hasText("Impossible de lire les badges de ce lot.")).fetchSemanticsNodes().size)
        assertTrue(ecran.onAllNodes(hasText("Aucun Vigik ni télécommande rattaché à ce lot.")).fetchSemanticsNodes().isEmpty())
    }

    /** #667 : une entrée que personne ne connaît se dit, et une correction qui n'y touche pas ne la fabrique pas. */
    @Test
    fun uneEntreeInconnueSeDitEtNePartPas() {
        ouvrirAvecBadges()
        ecran.attendreTag(ReperesEspaceCS.corriger(8))
        ecran.onNode(hasText("non renseignée", substring = true)).assertExists()
        ecran.toucherTag(ReperesEspaceCS.corriger(8))
        ecran.attendreTag(ReperesEspaceCS.ARRIVANT_ENTREE)
        ecran.amenerTag(ReperesEspaceCS.ARRIVANT_ENTREE).assertTextEquals("non renseignée")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Bail corrigé")
        assertTrue(residence.recues.single { it.startsWith("PATCH") }.let { "date_entree" !in it })
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }

    /** #676 : le conseil lit ce qui s'est fait sur un bail de la résidence, et ce que disent les baux supprimés. */
    @Test
    fun leConseilLitLHistoriqueDUnBail() {
        val servie = ResidenceSimulee(bauxDuConseil = FixturesBauxCS.BAUX).apply { bauxSupprimes = FixturesHistorique.SUPPRIMES }
        ouvrir(servie)
        ecran.attendreTag(ReperesMonLot.historiqueDuBail(6))
        ecran.toucherTag(ReperesMonLot.historiqueDuBail(6))
        ecran.attendreTexte("Vigik A4F21C15 rendu à la fin du bail")
        assertEquals(1, residence.recues.count { it == "GET /api/bailleur/arrivants/6/historique" })
        ecran.attendreDisparitionTag(ReperesMonLot.BAUX_SUPPRIMES)
        ecran.toucherTexte("Archives (", substring = true)
        ecran.toucherTag(ReperesMonLot.BAUX_SUPPRIMES)
        ecran.attendreTexte("Place 50 (lot 490)")
    }
}
