// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.charte.Palettes
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.onglets.toucherLOnglet
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherDescription
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.affaires.ReperesNouvelle
import fr.coprofirst.app.fonctions.affaires.nouvelleAffaire
import fr.coprofirst.app.fonctions.espacecs.FixturesMateriel
import fr.coprofirst.app.fonctions.espacecs.ReperesMateriel
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La porte d'un lien d'application (#147) : l'écran visé, posé dans la résidence ouverte ;
 * une page que le compte ne voit pas revient au fil, comme l'iOS. Le lien se rend une fois posé.
 */
@RunWith(AndroidJUnit4::class)
class LienInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()
    private var lien by mutableStateOf<Destination?>(null)
    private var suivis = 0

    private val sortie = object : GestesDeSortie {
        override fun deconnecter() = Unit
        override fun oublierTout() = Unit
    }

    private fun ouvrir(contrat: String = VERSION_CONTRAT_PLANCHER) {
        val session = serveur.session(residenceSimulee("https://residence.exemple.test", "Les Glycines", contrat = contrat))
        ecran.setContent {
            ThemeCoproFirst(Palettes.pour(null), sombre = false) {
                EcranResidence(session, sortie, serveur.apparence(), lien) {
                    lien = null
                    suivis++
                }
            }
        }
        ecran.attendreTexte(PagesParDefaut.TITRE_DU_FIL)
    }

    @After
    fun fermer() = serveur.close()

    @Test
    fun uneAffaireViseeSOuvreDansLaResidenceOuverte() {
        ouvrir()
        ecran.runOnUiThread { lien = Destination.Element("affaire", "12") }
        ecran.attendreTexte("Dossier")
        ecran.waitForIdle()
        assertNull(lien)
        assertTrue(suivis == 1)
    }

    @Test
    fun unePageQueLeCompteNeVoitPasRevientAuFil() {
        serveur.fixes["/api/auth/me"] = FixturesProfil.MOI
        ouvrir()
        ecran.runOnUiThread { lien = Destination.Page("admin") }
        ecran.waitUntil(DELAI_MS) { suivis == 1 }
        ecran.onNode(isSelectable() and hasText(PagesParDefaut.TITRE_DU_FIL)).assertIsSelected()
        // Rien ne s'est ouvert : on dit pourquoi (#816).
        ecran.attendreTexte("vous n'y avez pas accès")
    }

    /**
     * #816 : l'étiquette d'une clé, scannée app fermée, session gardée : le compte ne s'est pas encore lu quand le lien se pose.
     * Il attend les droits du conseil au lieu de revenir au fil, et la fiche s'ouvre — une seconde fois aussi, l'onglet quitté.
     */
    @Test
    fun lEtiquetteOuvreSaFicheDesQueLeCompteEstLu() {
        serveur.fixes["/api/auth/me"] = FixturesProfil.MOI
        serveur.fixes["/api/materiel"] = FixturesMateriel.OBJETS
        serveur.fixes["/api/materiel/archives"] = "[]"
        lien = LienDuSite.destination("/espace-cs/materiel#objet-4")
        ouvrir(VersionContrat.MATERIEL_ET_CLES.toString())
        ecran.attendreTag(ReperesMateriel.geste("etiquette", 4))
        ecran.toucherLOnglet("validations")
        ecran.attendreDisparitionTag(ReperesMateriel.geste("etiquette", 4))
        ecran.runOnUiThread { lien = LienDuSite.destination("/espace-cs/materiel#objet-1") }
        ecran.attendreTag(ReperesMateriel.geste("etiquette", 1))
        // La même étiquette, l'onglet resté ouvert et la carte repliée : prendre la clé, puis la rendre.
        ecran.toucherTag(ReperesMateriel.carte(1))
        ecran.attendreDisparitionTag(ReperesMateriel.geste("etiquette", 1))
        ecran.runOnUiThread { lien = LienDuSite.destination("/espace-cs/materiel#objet-1") }
        ecran.attendreTag(ReperesMateriel.geste("etiquette", 1))
        assertEquals(3, suivis)
    }

    /** #657 : la porte ouvre une page SUR un onglet ; quittée puis rouverte par le menu, elle revient au premier. */
    @Test
    fun unOngletViseSOuvrePuisSOublie() {
        serveur.fixes["/api/auth/me"] = FixturesProfil.MOI
        ouvrir()
        // L'Espace CS est au menu : les droits du conseil sont lus, et la page s'ouvre sur son premier onglet.
        ecran.ouvrirLaPageDePlus("espace-cs")
        ecran.attendreTag(ReperesOnglets.onglet("validations"))
        ecran.runOnUiThread { lien = Destination.Page("espace-cs", "baux") }
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasTestTag(ReperesOnglets.onglet("baux")) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        ecran.onNodeWithTag(ReperesOnglets.onglet("baux")).assertIsSelected()
        // Le même lien une seconde fois, après un autre onglet : il y ramène (#770).
        ecran.toucherLOnglet("validations")
        ecran.attendre(hasTestTag(ReperesOnglets.onglet("validations")) and isSelected())
        ecran.runOnUiThread { lien = Destination.Page("espace-cs", "baux") }
        ecran.attendre(hasTestTag(ReperesOnglets.onglet("baux")) and isSelected())
        ecran.runOnUiThread { lien = LienDuSite.FIL }
        ecran.attendreDisparitionTag(ReperesOnglets.onglet("baux"))
        ecran.ouvrirLaPageDePlus("espace-cs")
        ecran.attendreTag(ReperesOnglets.onglet("validations"))
        ecran.onNodeWithTag(ReperesOnglets.onglet("validations")).assertIsSelected()
    }

    /** #814 : « Ouvrir un dossier » d'un matériel ouvre la feuille UNE fois ; fermée, le retour d'une fiche ne la rouvre pas. */
    @Test
    fun leDossierPrepareNeSeRouvrePasAuRetourDUneFiche() {
        serveur.fixes["/api/tickets"] = "[]"
        ouvrir()
        ecran.runOnUiThread { lien = nouvelleAffaire("panne") }
        ecran.attendreTag(ReperesNouvelle.ENVOYER)
        ecran.toucherTexte("Annuler")
        ecran.attendreDisparitionTag(ReperesNouvelle.ENVOYER)
        ecran.runOnUiThread { lien = Destination.Element("affaire", "12") }
        ecran.attendreDisparitionTag(ReperesNouvelle.NOUVELLE)
        ecran.toucherDescription("Retour")
        ecran.attendreTag(ReperesNouvelle.NOUVELLE)
        ecran.waitForIdle()
        ecran.onNodeWithTag(ReperesNouvelle.ENVOYER).assertDoesNotExist()
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
