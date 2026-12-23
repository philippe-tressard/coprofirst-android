// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.retourDuSysteme
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Espace CS › Fiches (coprofirst#3780, #661) à l'écran : la recherche et ses filtres, la fiche d'une personne, celle
 * d'un lot, et le retour — contre la résidence simulée, par le vrai client.
 */
@RunWith(AndroidJUnit4::class)
class FichesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre)
    }

    private fun ouvrir(contrat: String = VersionContrat.FICHES.toString()) {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat)))
        ecran.setContent { ThemeCoproFirst { EcranEspaceCS(contexte) } }
        ecran.toucherTag(ReperesOnglets.onglet("fiches"))
    }

    @After
    fun fermer() = serveur.close()

    @Test
    fun chercherParTexteEtParFiltre() {
        ouvrir()
        ecran.amenerTag(ReperesFiches.trouvee(0))
        ecran.toucherTag(ReperesFiches.RECHERCHE)
        ecran.onNodeWithTag(ReperesFiches.RECHERCHE).performTextInput("celeste")
        ecran.attendreDisparitionTag(ReperesFiches.trouvee(0))
        ecran.amener(hasTestTag(ReperesFiches.trouvee(2)) and hasText("Sans compte")).assertIsDisplayed()

        ecran.toucherTag(ReperesFiches.BATIMENT)
        ecran.toucherTexte("Bâtiment B")
        ecran.attendreQue("la recherche porte le bâtiment") { residence.recues.any { it.contains("recherche") && it.contains("batiment=2") } }
        ecran.toucherTag(ReperesFiches.A_VERIFIER)
        ecran.attendreTexte("Aucune personne")
        ecran.toucherTag(ReperesFiches.EFFACER)
        ecran.amenerTag(ReperesFiches.trouvee(2))
        ecran.attendreDisparitionTag(ReperesFiches.EFFACER)
    }

    /** De la personne à son lot, puis en arrière : la recherche se retrouve telle qu'on l'a quittée, filtre compris. */
    @Test
    fun dUneFicheALAutreEtRetour() {
        ouvrir()
        ecran.toucherTag(ReperesFiches.LIEN)
        // Un choix du menu qu'aucune ligne trouvée ne dit : le texte n'en désigne qu'un.
        ecran.toucherTexte("Mandataire (gestion)")
        ecran.attendreQue("la recherche porte le lien") { residence.recues.any { it.contains("lien=mandataire") } }
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.attendreTag(ReperesFiches.RETOUR)
        // Tous les occupants du lot : celui qui a un compte mène à sa fiche, l'autre se dit « Sans compte ».
        ecran.amenerTag(ReperesFiches.vers(FicheVisee(TypeFiche.Personne, 32)))
        ecran.amener(hasText("Occupant") and hasText("Céleste MODÈLE")).assertIsDisplayed()
        ecran.amenerTag(ReperesFiches.dossier(12))
        ecran.amener(hasText("Le sens des votes n’est jamais consulté.")).assertIsDisplayed()
        ecran.amener(hasText("Le logement habité ne correspond à aucun lot.")).assertIsDisplayed()
        ecran.amenerTag(ReperesFiches.SITE)

        val carteDuLot = hasTestTag(ReperesFiches.carte("lots", 0))
        ecran.toucher(hasTestTag(ReperesFiches.vers(FicheVisee(TypeFiche.Lot, 12))) and hasAnyAncestor(carteDuLot))
        ecran.amenerTag(ReperesFiches.section("personnes"))
        ecran.amener(hasText("Dominique FICTIF")).assertIsDisplayed()
        ecran.amener(hasText("Rien à vérifier.")).assertIsDisplayed()
        // Le retour du système remonte à la personne, puis « Retour à la recherche » y va droit.
        ecran.retourDuSysteme()
        ecran.amener(carteDuLot).assertIsDisplayed()
        ecran.toucherTag(ReperesFiches.RETOUR)
        ecran.attendre(hasTestTag(ReperesFiches.LIEN) and isSelected())
        ecran.amenerTag(ReperesFiches.trouvee(0))
    }

    /** Chaque personne nommée mène à sa fiche — copropriétaire, porteur, auteur —, sauf celle dont on lit la fiche (#666). */
    @Test
    fun chaquePersonneNommeeMeneASaFiche() {
        ouvrir()
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.attendreTag(ReperesFiches.RETOUR)
        // Son propre nom se fond dans la ligne, sans geste ; celui d'un autre, cliquable, est un nœud à lui seul.
        ecran.amener(hasText("Copropriétaire") and hasText("Sacha EXEMPLE")).assertIsDisplayed()
        val claude = hasTestTag(ReperesFiches.vers(FicheVisee(TypeFiche.Personne, 33)))
        ecran.amener(claude and hasAnyAncestor(hasTestTag(ReperesFiches.carte("lots", 0)))).assertIsDisplayed()
        ecran.amener(hasText("Claude FICTIF") and hasClickAction() and hasAnyAncestor(hasTestTag(ReperesFiches.carte("acces", 0)))).assertIsDisplayed()
        ecran.amener(claude and hasAnyAncestor(hasTestTag(ReperesFiches.carte("dossiers", 0)))).assertIsDisplayed()
    }

    /** Une installation au contrat 3.35 ne nomme pas tous les occupants : l'onglet renvoie au site et ne lit rien. */
    @Test
    fun uneInstallationPlusAncienneRenvoieAuSite() {
        ouvrir(contrat = "3.35.0")
        ecran.attendreTexte("Bientôt")
        ecran.attendreTag(ReperesFiches.SITE)
        assertTrue(residence.recues.none { it.contains("/admin/fiches/") })
    }
}
