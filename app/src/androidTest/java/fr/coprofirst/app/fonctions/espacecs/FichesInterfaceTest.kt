// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparition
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

    /** Le nom d'une personne sans compte, qui mène à sa fiche. */
    private val sansCompte = hasTestTag(ReperesFiches.vers(FicheVisee(TypeFiche.SansCompte, "bail-5")))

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
        // Tous les occupants du lot : chacun mène à sa fiche, qu'il ait un compte ou non (#674).
        ecran.amenerTag(ReperesFiches.vers(FicheVisee(TypeFiche.Personne, 32)))
        ecran.amener(sansCompte and hasAnyAncestor(hasTestTag(ReperesFiches.carte("lots", 0)))).assertIsDisplayed()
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

    /**
     * #674 (coprofirst#3972) : la ligne « Sans compte » ouvre SA fiche — toutes ses coordonnées, d'où on la connaît, le compte au
     * même nom, l'avertissement du serveur —, et son propre nom n'y mène nulle part.
     */
    @Test
    fun unePersonneSansCompteASaFiche() {
        ouvrir()
        ecran.toucherTag(ReperesFiches.trouvee(2))
        ecran.attendreTag(ReperesFiches.RETOUR)
        ecran.attendreQue("la fiche se lit à sa référence") { residence.recues.any { it.endsWith("/admin/fiches/sans-compte/bail-5") } }
        listOf("celeste@exemple.test", "c.modele@exemple.test", "01 99 00 00 35").forEach { ecran.amener(hasText(it)).assertIsDisplayed() }
        ecran.amener(hasText("Connu par") and hasText("Un bail en cours", substring = true)).assertIsDisplayed()
        ecran.amenerTag(ReperesFiches.vers(FicheVisee(TypeFiche.Personne, 36)))
        ecran.amener(hasText("À savoir") and hasText("deux homonymes", substring = true)).assertIsDisplayed()
        ecran.amener(hasText("Occupant") and hasText("Céleste MODÈLE")).assertIsDisplayed()
        ecran.amener(hasText("Aucun badge ni télécommande.")).assertIsDisplayed()
        ecran.amener(hasText("Son bail n'a pas de date de sortie.")).assertIsDisplayed()
        ecran.attendreDisparition(sansCompte)
    }

    /** Une installation d'avant le contrat 4.2.0 ne sert pas cette fiche : la ligne « Sans compte » mène au lot, comme avant. */
    @Test
    fun sansLaFicheSansCompteLaLigneMeneAuLot() {
        residence.fichesAnciennes = true
        ouvrir()
        ecran.toucherTag(ReperesFiches.trouvee(2))
        ecran.amenerTag(ReperesFiches.section("personnes"))
        assertTrue(residence.recues.none { it.contains("sans-compte") })
    }

    /**
     * #692 : avant le contrat 4.4.0, le nom servi d'un lot porte le numéro de l'acte (« Logement 12 » pour la porte 31). Chaque
     * endroit qui le montre dit ce qu'est ce numéro : la recherche, la fiche du lot, celle de la personne et ses badges.
     */
    @Test
    fun leNumeroDeLActeSeDitDansLesFiches() {
        residence.fichesAnciennes = true
        ouvrir(contrat = "4.3.0")
        val nomme = hasText("Logement 12 (numéro de lot)")
        ecran.toucherTag(ReperesFiches.LOTS)
        ecran.amener(hasTestTag(ReperesFiches.trouvee(0)) and nomme).assertIsDisplayed()
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.attendreTag(ReperesFiches.RETOUR)
        ecran.amener(nomme and isHeading()).assertIsDisplayed()
        ecran.amener(hasText("Cave 45 (numéro de lot)") and hasAnyAncestor(hasTestTag(ReperesFiches.carte("personnes", 0)))).assertIsDisplayed()
        ecran.toucherTag(ReperesFiches.RETOUR)
        ecran.toucherTag(ReperesFiches.PERSONNES)
        ecran.amener(hasTestTag(ReperesFiches.trouvee(1)) and nomme).assertIsDisplayed()
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.attendreTag(ReperesFiches.RETOUR)
        listOf("lots", "baux", "acces").forEach {
            ecran.amener(nomme and hasAnyAncestor(hasTestTag(ReperesFiches.carte(it, 0)))).assertIsDisplayed()
        }
        ecran.amener(hasText("Logement 12 (numéro de lot)", substring = true) and hasText("2 × Badge Vigik", substring = true)).assertIsDisplayed()
    }

    /** À partir du contrat 4.4.0, le nom dit la porte : il se lit tel quel (#692). */
    @Test
    fun leNomParLaPorteSeLitTelQuel() {
        ouvrir(contrat = VersionContrat.NOM_DU_LOT.toString())
        ecran.toucherTag(ReperesFiches.LOTS)
        ecran.toucher(hasTestTag(ReperesFiches.trouvee(0)) and hasText("Logement 31 (lot 12)"))
        ecran.amener(hasText("Logement 31 (lot 12)") and isHeading()).assertIsDisplayed()
        ecran.attendreDisparition(hasText("numéro de lot", substring = true))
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
