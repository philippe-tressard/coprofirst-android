// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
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
 * reprend pour lui, ces gestes se font sur le site. Contre la résidence simulée, par le vrai client.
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
                    ) { donnees, _ -> OngletLocation(donnees) }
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
    }
}
