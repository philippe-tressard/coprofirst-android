// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.amener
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
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * « Gestion locative » du bailleur (#667) : sous son bail en cours, les badges du lot, qu'il remet à son locataire et reprend
 * (#681), puis ce qui s'est fait sur chaque bail, et la même carte pour le locataire, qui n'a aucun geste (#676). Contre la résidence simulée, par le vrai client.
 */
@RunWith(AndroidJUnit4::class)
class OngletLocationInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimulee(moi = FixturesMonLot.moiBailleur)
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(repondre = residence::repondre) }

    private fun ouvrir(contrat: VersionContrat) {
        val session = serveur.session(residenceSimulee("https://residence.test", contrat = contrat.toString()))
        ecran.setContent {
            ThemeCoproFirst {
                // Le cadre de l'écran (`EcranMonLot`), réduit à ce que l'onglet emploie : l'avis, le défilement, la colonne.
                val avis = remember { AvisDuGeste() }
                AvisEphemere(avis, Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Chargement(
                            charger = { DonneesMonLot.lire(ServiceMonLotApi(session), DroitsOnglet()) { ServiceCompteApi(session).moiOuRien() } },
                            squelette = {},
                        ) { donnees, recharger ->
                            val service = ServiceMonLotApi(session)
                            // `Chargement` superpose ses éléments : sans colonne, un toucher tomberait sur le dernier.
                            Column {
                                if (donnees.droits.locataire) OngletLots(donnees, service.historiqueDuLocataire) else OngletLocation(donnees, service, avis, recharger)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun gestes() = residence.recues.filter { it.startsWith("POST") }.map { it.substringBefore(" {") }

    @After
    fun fermer() = serveur.close()

    /** #681 : un badge se remet puis se rend d'un toucher, par les routes du BAILLEUR, et la liste relue le montre. */
    @Test
    fun leBailleurRemetPuisReprendUnBadge() {
        ouvrir(VersionContrat.BADGES_SOUS_BAIL)
        ecran.attendreTag(ReperesMonLot.badgesDuBail(3))
        // Le Vigik perdu, chez le locataire : il se lit d'un bloc, il revient, mais ne se remet pas.
        ecran.amener(hasTestTag(ReperesMonLot.badgesDuBail(3)) and hasAnyDescendant(hasText("9B0E33D1") and hasText("Chez locataire")))
        ecran.attendreTag(ReperesMonLot.rendreBadge(3, "vigik.13"))
        ecran.attendreDisparitionTag(ReperesMonLot.remettreBadge(3, "vigik.13"))
        ecran.toucherTag(ReperesMonLot.remettreBadge(3, "vigik.12"))
        ecran.attendreTexte("A4F21C08 remis au locataire")
        ecran.attendreDisparitionTag(ReperesMonLot.remettreBadge(3, "vigik.12"))
        ecran.toucherTag(ReperesMonLot.rendreBadge(3, "vigik.12"))
        ecran.attendreTexte("A4F21C08 rendu au bailleur")
        ecran.attendreTag(ReperesMonLot.remettreBadge(3, "vigik.12"))
        assertEquals(listOf("POST /api/bailleur/baux/3/transferer-acces", "POST /api/bailleur/baux/3/recuperer-acces"), gestes())
        // Un bail terminé n'a plus de badge à montrer, ni de geste.
        ecran.toucherTexte("Archives (1)", substring = true)
        ecran.attendreDisparitionTag(ReperesMonLot.badgesDuBail(3))
        ecran.attendreDisparitionTag(ReperesMonLot.badgesDuBail(2))
        ecran.attendreDisparitionTag(ReperesMonLot.accesDuBail(2))
    }

    /** « Accès » : les badges de tous ses lots, à filtrer par lot source ; les recommandés sont cochés d'avance. */
    @Test
    fun leBailleurChoisitParmiSesLots() {
        ouvrir(VersionContrat.BADGES_SOUS_BAIL)
        ecran.toucherTag(ReperesMonLot.accesDuBail(3))
        ecran.attendreTag(ReperesMonLot.badgeDuBail("vigik.12"))
        ecran.amenerTag(ReperesMonLot.badgeDuBail("vigik.12")).assertIsOn()
        ecran.toucherTag(ReperesMonLot.lotSource(450))
        ecran.attendreDisparitionTag(ReperesMonLot.badgeDuBail("vigik.12"))
        ecran.amenerTag(ReperesMonLot.badgeDuBail("telecommande.21")).assertIsOff()
        ecran.toucherTag(ReperesMonLot.badgeDuBail("telecommande.21"))
        // Le filtre cache, il ne décoche pas : les deux recommandés partent avec elle.
        ecran.attendreTexte("Transférer (3)")
        ecran.toucherTag(ReperesMonLot.BAIL_TRANSFERER)
        ecran.attendreTexte("Accès transférés au locataire")
        ecran.attendreTag(ReperesMonLot.rendreBadge(3, "telecommande.21"))
        assertTrue(residence.recues.any { it.startsWith("POST /api/bailleur/baux/3/transferer-acces") && it.contains("\"vigik_ids\":[11,12],\"tc_ids\":[21]") })
    }

    /** Un refus du serveur se dit tel quel, et le badge reste où il est ; « Auto » passe par la même porte. */
    @Test
    fun leRefusDuServeurSAfficheTelQuel() {
        residence.refusAuBailleur = "Ce bail est terminé : ses badges ne se remettent plus."
        ouvrir(VersionContrat.BADGES_SOUS_BAIL)
        ecran.toucherTag(ReperesMonLot.remettreBadge(3, "vigik.12"))
        ecran.attendreTexte("Ce bail est terminé : ses badges ne se remettent plus.")
        ecran.attendreTag(ReperesMonLot.remettreBadge(3, "vigik.12"))
        residence.refusAuBailleur = null
        ecran.toucherTag(ReperesMonLot.accesAuto(3))
        ecran.attendreTexte("2 accès affectés automatiquement")
        ecran.attendreTag(ReperesMonLot.rendreBadge(3, "vigik.12"))
    }

    /** « Tout récupérer » de la vue par locataire marche comme avant, et Gestion locative ne montre plus le badge chez le locataire. */
    @Test
    fun toutRecupererSeVoitEnGestionLocative() {
        val session = serveur.session(residenceSimulee("https://residence.test", contrat = VersionContrat.BADGES_SOUS_BAIL.toString()))
        ecran.setContent {
            ThemeCoproFirst {
                EcranMonLot(ServiceMonLotApi(session), session, BarreDuHaut(), DroitsOnglet(), { false }) { ServiceCompteApi(session).moiOuRien() }
            }
        }
        ecran.toucherTag(ReperesMonLot.onglet("location"))
        ecran.attendreTag(ReperesMonLot.rendreBadge(3, "vigik.13"))
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.toucherTexte("Tout récupérer", substring = true)
        ecran.toucher(hasText("Tout récupérer", substring = true) and hasClickAction() and hasAnyAncestor(isDialog()))
        ecran.attendreTexte("Accès récupérés")
        assertEquals(listOf("POST /api/bailleur/baux/3/recuperer-acces"), gestes())
        ecran.toucherTag(ReperesMonLot.onglet("location"))
        ecran.attendreTag(ReperesMonLot.badgesDuBail(3))
        ecran.attendreDisparitionTag(ReperesMonLot.rendreBadge(3, "vigik.13"))
    }

    /** Une installation plus ancienne ne sert pas la route : elle n'est pas appelée, et rien ne se dit illisible. */
    @Test
    fun uneInstallationPlusAncienneGardeSesBaux() {
        ouvrir(VersionContrat.BIENVENUE)
        ecran.attendreTag(ReperesMonLot.SOUS_ONGLET_LOCATION)
        ecran.attendreDisparitionTag(ReperesMonLot.badgesDuBail(3))
        assertTrue(residence.recues.none { it.contains("acces-des-baux") })
        ecran.attendreDisparitionTag(ReperesMonLot.historiqueDuBail(3))
    }

    /** #676 : l'historique se lit à CHAQUE dépliage, dit son échec, et dit qu'il est vide ; sans bail supprimé, rien ne s'affiche. */
    @Test
    fun leBailleurLitCeQuiSEstFaitSurSonBail() {
        ouvrir(VersionContrat.HISTORIQUE_DU_BAIL)
        ecran.attendreTag(ReperesMonLot.historiqueDuBail(3))
        assertTrue("replié, il ne se demande pas", residence.recues.none { it.contains("/historique") })
        ecran.toucherTag(ReperesMonLot.historiqueDuBail(3))
        ecran.attendreTexte("31/12/2026")
        ecran.attendreTexte("par Dominique FICTIF")
        ecran.toucherTag(ReperesMonLot.historiqueDuBail(3))
        residence.gestesDuBail = null
        ecran.toucherTag(ReperesMonLot.historiqueDuBail(3))
        ecran.attendreTexte("Réessayer")
        residence.gestesDuBail = "[]"
        ecran.toucherTexte("Réessayer")
        ecran.attendreTexte("Aucun geste enregistré.")
        ecran.toucherTexte("Archives (1)", substring = true)
        ecran.attendreTag(ReperesMonLot.historiqueDuBail(2))
        ecran.attendreDisparitionTag(ReperesMonLot.BAUX_SUPPRIMES)
    }

    /** Le locataire : une carte par propriétaire, sans geste, puis ses archives et les baux que le conseil a supprimés. */
    @Test
    fun leLocataireLitSesBauxParProprietaire() {
        residence.moi = FixturesMonLot.moiLocataire
        residence.bauxSupprimes = FixturesHistorique.SUPPRIMES
        ouvrir(VersionContrat.HISTORIQUE_DU_BAIL)
        ecran.attendreTexte("Lots loués (3)")
        ecran.onAllNodesWithText("Sacha EXEMPLE").assertCountEquals(1)
        ecran.amener(hasTestTag(ReperesMonLot.badgesDuBail(3)) and hasAnyDescendant(hasText("9B0E33D1") and hasText("Chez locataire")))
        ecran.amener(hasTestTag(ReperesMonLot.badgesDuBail(5)) and hasAnyDescendant(hasText("ne vous a été confié", substring = true)))
        ecran.attendreDisparitionTag(ReperesMonLot.rendreBadge(3, "vigik.13"))
        ecran.attendreDisparitionTag(ReperesMonLot.accesDuBail(3))
        ecran.amener(hasText("Propriétaire sans compte"))
        ecran.toucherTag(ReperesMonLot.historiqueDuBail(6))
        ecran.attendreTexte("Vigik A4F21C15 rendu à la fin du bail")
        ecran.attendreDisparitionTag(ReperesMonLot.historiqueDuBail(2))
        ecran.toucherTag(ReperesMonLot.ARCHIVES_DU_LOCATAIRE)
        ecran.attendreTag(ReperesMonLot.historiqueDuBail(2))
        ecran.toucherTag(ReperesMonLot.BAUX_SUPPRIMES)
        ecran.attendreTexte("Place 50 (lot 490)")
        assertTrue("il lit, il n'écrit pas", residence.recues.all { it.startsWith("GET") })
    }

    /** Ses baux illisibles : l'écran le dit, sans prétendre qu'il n'en a pas. */
    @Test
    fun desBauxIllisiblesSeDisent() {
        residence.moi = FixturesMonLot.moiLocataire
        residence.locations = null
        ouvrir(VersionContrat.HISTORIQUE_DU_BAIL)
        ecran.attendreTexte("Impossible de charger votre bail")
        ecran.onAllNodesWithText("Aucun bail actif").assertCountEquals(0)
    }
}
