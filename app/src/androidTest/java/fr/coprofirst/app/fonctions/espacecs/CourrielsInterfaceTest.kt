// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** La recherche et le filtre des Courriels dossiers, que le SERVEUR sert (coprofirst#4428, #833). */
@RunWith(AndroidJUnit4::class)
class CourrielsInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }

    @After
    fun fermer() = serveur.close()

    private fun ouvrir(contrat: VersionContrat) {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat.toString())))
            .copy(ongletVise = OngletVise("courriels"))
        ecran.setContent { ThemeCoproFirst { EcranEspaceCS(contexte) } }
        ecran.amenerTag(ReperesEspaceCS.courriel(41))
    }

    private fun chercher(mots: String) = ecran.amenerTag(ReperesEspaceCS.COURRIELS_RECHERCHE).performTextReplacement(mots)

    @Test
    fun laRechercheEtLeVerdictSeCombinent() {
        ouvrir(VersionContrat.RECHERCHE_DES_COURRIELS)
        ecran.amenerTag(ReperesEspaceCS.COURRIELS_RECHERCHE).performTextInput("syndic")
        ecran.attendreTexte("Seuls les 2 plus récents s’affichent")
        ecran.attendreDisparitionTag(ReperesEspaceCS.courriel(40))
        ecran.toucherTag(ReperesEspaceCS.courrielsVerdict("relance"))
        ecran.amenerTag(ReperesEspaceCS.courrielsVerdict("relance")).assertIsSelected()
        ecran.attendreDisparitionTag(ReperesEspaceCS.courriel(41))
        ecran.amenerTag(ReperesEspaceCS.courriel(39))
        chercher("girafe")
        ecran.attendreTexte("Aucun message ne correspond.")
        chercher("")
        ecran.toucherTag(ReperesEspaceCS.courrielsVerdict("relance"))
        ecran.amenerTag(ReperesEspaceCS.courriel(37))
        ecran.attendreTexte("Rattaché")
    }

    /** Un refus se dit à la place de la liste, et se réessaie sur la même demande. */
    @Test
    fun unRefusSeDitEtSeReessaie() {
        ouvrir(VersionContrat.RECHERCHE_DES_COURRIELS)
        residence.courrielsEnEchec = 500
        ecran.toucherTag(ReperesEspaceCS.courrielsVerdict("refuse"))
        ecran.attendreDisparitionTag(ReperesEspaceCS.courriel(41))
        residence.courrielsEnEchec = null
        ecran.toucherTexte("Réessayer")
        ecran.amenerTag(ReperesEspaceCS.courriel(40))
        ecran.attendreQue("la même demande repart") { residence.recues.last { "courriels-affaires" in it }.endsWith("?verdict=refuse") }
    }

    /** Une installation plus ancienne ignorerait la recherche : ni champ ni filtre, et la phrase d'avant. */
    @Test
    fun uneInstallationPlusAncienneNeCherchePas() {
        ouvrir(VersionContrat.CONSOMMABLES)
        ecran.attendreTexte("Les 50 derniers messages")
        ecran.attendreDisparitionTag(ReperesEspaceCS.COURRIELS_RECHERCHE)
        ecran.attendreDisparitionTag(ReperesEspaceCS.courrielsVerdict("refuse"))
        ecran.attendreTag(ReperesEspaceCS.courriel(38))
    }
}
