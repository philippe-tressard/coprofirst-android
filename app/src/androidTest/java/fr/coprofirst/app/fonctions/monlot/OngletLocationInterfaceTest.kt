// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * « Gestion locative » du bailleur (#667) : sous son bail en cours, les badges du lot, en LECTURE — l'app ne remet ni ne
 * reprend pour lui, ces gestes se font sur le site —, puis ce qui s'est fait sur chaque bail, et la même carte pour le
 * locataire (#676). Contre la résidence simulée, par le vrai client.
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
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Chargement(
                        charger = { DonneesMonLot.lire(ServiceMonLotApi(session), DroitsOnglet()) { ServiceCompteApi(session).moiOuRien() } },
                        squelette = {},
                    ) { donnees, _ ->
                        val service = ServiceMonLotApi(session)
                        // La colonne de l'écran (`EcranMonLot`) : `Chargement` superpose ses éléments, un toucher tomberait sur le dernier.
                        Column {
                            if (donnees.droits.locataire) OngletLots(donnees, service.historiqueDuLocataire) else OngletLocation(donnees, service.historiqueDuBailleur)
                        }
                    }
                }
            }
        }
    }

    @After
    fun fermer() = serveur.close()

    @Test
    fun leBailleurLitLesBadgesDeSonBail() {
        ouvrir(VersionContrat.BADGES_SOUS_BAIL)
        ecran.attendreTag(ReperesMonLot.badgesDuBail(3))
        // Le Vigik perdu, chez le locataire : tout se lit d'un bloc, et rien ne s'offre.
        ecran.amener(hasTestTag(ReperesMonLot.badgesDuBail(3)) and hasAnyDescendant(hasText("9B0E33D1") and hasText("Chez locataire")))
        ecran.attendreDisparitionTag(ReperesMonLot.rendreBadge(3, "vigik.13"))
        ecran.attendreDisparitionTag(ReperesMonLot.remettreBadge(3, "vigik.12"))
        // Un bail terminé n'a plus de badge à montrer.
        ecran.attendreDisparitionTag(ReperesMonLot.badgesDuBail(2))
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
