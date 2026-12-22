// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.ActionsDeclarees
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * « Mes lots & accès » (#18) à l'écran, comme l'iOS (`AccesUITests`) : chaque onglet
 * s'ouvre, et les gestes d'accès aboutissent — contre la résidence simulée, servie en
 * HTTPS à l'app par son vrai client. Les repères sont les identifiants de l'iOS.
 */
@RunWith(AndroidJUnit4::class)
class EcranMonLotInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    // Un membre du conseil qui loue son lot : la gestion locative lui montre ses baux (#656).
    private val residence = ResidenceSimulee(moi = FixturesMonLot.moiConseilBailleur)
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(repondre = residence::repondre)
    }

    @Before
    fun ouvrir() {
        // Le contrat qui sert « Confier » (3.18.0, coprofirst#3777) : la porte fermée est jugée par les tests JVM.
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = VersionContrat.PERSONNE_EXTERIEURE.toString()))
        val barre = BarreDuHaut()
        ecran.setContent {
            ThemeCoproFirst {
                // La barre du haut de la résidence, réduite à ses actions : le « + » s'y pose.
                Column {
                    Row { ActionsDeclarees(barre) }
                    EcranMonLot(ServiceMonLotApi(session), barre, DroitsOnglet()) { ServiceCompteApi(session).moiOuRien() }
                }
            }
        }
    }

    @After
    fun fermer() = serveur.close()

    @Test
    fun lesQuatreOngletsSOuvrent() {
        ecran.attendreTexte("Caractéristiques")
        ecran.toucherTag(ReperesMonLot.lot(417))
        ecran.attendreTexte("Sous-sol A")
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.attendreTexte("A4F21C07")
        ecran.toucherTag(ReperesMonLot.onglet("telecommandes"))
        ecran.attendreTexte("TC-2048")
        // Le compte simulé loue son lot : la gestion locative lui est ouverte, à ses baux (`mes-baux`, #656).
        ecran.toucherTag(ReperesMonLot.onglet("location"))
        ecran.attendreTexte("Locataire DU LOT 15")
        ecran.toucherTexte("📁 Archives", substring = true)
        ecran.attendreTexte("Ancien locataire DU LOT 15")
    }

    @Test
    fun signalerPerduPuisDeclarer() {
        ecran.attendreTexte("Caractéristiques")
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.toucherTag(ReperesMonLot.perdu(12))
        ecran.toucherTag(ReperesMonLot.PERDU_CONFIRMER)
        ecran.attendreTexte("Signalement enregistré")
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasTestTag(ReperesMonLot.perdu(12))).fetchSemanticsNodes().isEmpty() }

        ecran.toucherTag(ReperesMonLot.GESTES)
        ecran.toucherTag(ReperesMonLot.DECLARER)
        ecran.toucherTag(ReperesMonLot.DECLARER_CODE)
        ecran.onNodeWithTag(ReperesMonLot.DECLARER_CODE).performTextInput("TC-7777")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Accès enregistré")
        ecran.toucherTag(ReperesMonLot.onglet("telecommandes"))
        ecran.attendreTexte("TC-7777") // la liste est relue
    }

    /** #324 : un code déjà enregistré : le refus du serveur se dit dans la feuille, qui reste ouverte. */
    @Test
    fun unCodeDejaEnregistreDitLeRefusDuServeur() {
        ecran.attendreTexte("Caractéristiques")
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.toucherTag(ReperesMonLot.GESTES)
        ecran.toucherTag(ReperesMonLot.DECLARER)
        ecran.toucherTag(ReperesMonLot.DECLARER_CODE)
        ecran.onNodeWithTag(ReperesMonLot.DECLARER_CODE).performTextInput("TC-2048")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("déjà enregistré sur votre compte")
        ecran.amenerTag(ReperesMonLot.ENREGISTRER)
    }

    @Test
    fun nouvelAccesNeProposeQueSesLots() {
        ecran.attendreTexte("Caractéristiques")
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.toucherTag(ReperesMonLot.GESTES)
        ecran.toucherTag(ReperesMonLot.DEMANDER)
        ecran.attendreTexte("Nouvelle demande d'accès")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Sélectionnez un lot") // un lot est exigé
        ecran.attendreTexte("Lot 450")
        ecran.toucherTexte("Lot 15")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Demande envoyée au conseil syndical")
    }

    /**
     * #632 (coprofirst#3777) : la personne extérieure qui a un badge en main se dit ; « Confier » ouvre
     * la feuille, « Enregistrer » reste éteint sans nom, une fonction proposée se reprend d'un toucher ;
     * la liste se relit. « Reprendre », confirmé, efface la fiche.
     */
    @Test
    fun confierPuisReprendreUnBadge() {
        ecran.attendreTexte("Caractéristiques")
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.attendreTexte("Lucie EXEMPLE", useUnmergedTree = true)
        ecran.toucherTag(ReperesMonLot.confier(12))
        ecran.toucherTexte("Proche")
        ecran.onNodeWithTag(ReperesMonLot.ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTag(ReperesMonLot.CONFIER_NOM)
        ecran.onNodeWithTag(ReperesMonLot.CONFIER_NOM).performTextInput("Paul ESSAI")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Badge confié")
        ecran.attendreTexte("Paul ESSAI", useUnmergedTree = true) // la liste est relue
        ecran.amenerTag(ReperesMonLot.reprendre(12))

        ecran.toucherTag(ReperesMonLot.reprendre(11))
        ecran.toucherTag(ReperesMonLot.REPRENDRE_CONFIRMER)
        ecran.attendreTexte("Badge repris")
        ecran.attendreDisparition(hasText("Lucie EXEMPLE", substring = true), useUnmergedTree = true)
    }

    /**
     * coprofirst#3849 (coprofirst#3850) : sous un badge, la date de sa dernière modification, son lot, et la
     * note du conseil pour l'occupant, nommée ; une note blanche ne se dit pas. Le compte simulé est au conseil :
     * « Chez le locataire » se dit sur le badge remis (le locataire, lui, ne le lit pas : `ServiceMonLotTest`).
     */
    @Test
    fun laNoteDuConseilLaDateEtLaRemiseSeDisent() {
        ecran.attendreTexte("Caractéristiques")
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.amenerTag(ReperesMonLot.note(11))
        ecran.attendreTag(ReperesMonLot.note(11), "Note du conseil syndical")
        ecran.attendreTag(ReperesMonLot.note(11), "Reprogrammé : il ouvre aussi le local vélos.")
        ecran.attendreTag(ReperesMonLot.modifieLe(11), "Modifié le ")
        ecran.attendreTexte("Logement 15")
        ecran.amenerTag(ReperesMonLot.chezLocataire(13))
        ecran.attendreDisparitionTag(ReperesMonLot.note(12))
        ecran.attendreDisparitionTag(ReperesMonLot.modifieLe(13))
        ecran.attendreDisparitionTag(ReperesMonLot.chezLocataire(11))
        ecran.toucherTag(ReperesMonLot.onglet("telecommandes"))
        ecran.attendreTag(ReperesMonLot.note(21), "À rapporter au gardien en fin de bail.")
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
