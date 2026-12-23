// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.monlot.ReperesMonLot
import fr.coprofirst.app.fonctions.monlot.ResidenceSimulee
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Espace CS › Baux (coprofirst#3918, #656) à l'écran, né des arrivants de #636 (coprofirst#3778, contrat
 * 3.19.0) : le conseil d'une installation qui sert les arrivants enregistre le locataire qui emménage, puis
 * corrige ou termine un bail sans bailleur — contre la résidence simulée, par le vrai client. Les repères sont
 * ceux de `ReperesEspaceCS` (les identifiants de l'iOS) ; « Enregistrer », celui des feuilles de Mes lots.
 */
@RunWith(AndroidJUnit4::class)
class BauxCSInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimulee()
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(repondre = residence::repondre)
    }

    @Before
    fun ouvrir() {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = VersionContrat.ARRIVANTS.toString()))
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

    @After
    fun fermer() = serveur.close()

    @Test
    fun leConseilEnregistreUnArrivantSurDeuxLots() {
        // La liste du conseil montre tous les baux, dont le bail sans bailleur, et dit qu'il n'a pas de bailleur inscrit.
        ecran.attendreTexte("Camille EXEMPLE")
        ecran.attendreTexte("Sans bailleur inscrit")
        ecran.toucherTag(ReperesEspaceCS.NOUVEL_ARRIVANT)
        ecran.attendreTag(ReperesEspaceCS.ARRIVANT_LOTS)
        // Sans lot ni nom, « Enregistrer » reste éteint.
        ecran.amenerTag(ReperesMonLot.ENREGISTRER)
        ecran.onNodeWithTag(ReperesMonLot.ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTexte("Bât. B / Parking - 450")
        ecran.toucherTexte("Bât. A / Appartement - 15")
        ecran.toucherTag(ReperesEspaceCS.ARRIVANT_NOM)
        ecran.onNodeWithTag(ReperesEspaceCS.ARRIVANT_NOM).performTextInput("Essai")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Arrivant enregistré")
        // La liste est relue : le locataire arrive sur ses deux lots, et le bail du lot 15 qu'il remplace est terminé.
        ecran.attendreTexte("Essai")
        ecran.waitUntil(DELAI_MS) {
            residence.recues.any { it.startsWith("POST /api/bailleur/arrivants ") && it.contains("\"lot_ids\":[15,450]") }
        }
    }

    @Test
    fun leConseilCorrigePuisTermineUnBailSansBailleur() {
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

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
