// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.validations.ReperesValidations
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.EcranEspaceCS
import fr.coprofirst.app.fonctions.espacecs.ReperesEspaceCS
import fr.coprofirst.app.fonctions.espacecs.ResidenceSimuleeCS
import fr.coprofirst.app.fonctions.espacecs.contexteEspaceCS
import fr.coprofirst.app.fonctions.monlot.FixturesBauxCS
import fr.coprofirst.app.fonctions.monlot.ReperesMonLot
import fr.coprofirst.app.fonctions.monlot.ResidenceSimulee
import fr.coprofirst.app.fonctions.monlot.deplier
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Le message de bienvenue au groupe (coprofirst#4342, #795), à l'écran : la case s'ouvre cochée, le conseil confirme ou la
 * décoche, et l'avis dit ce qu'il en est advenu. Sous la porte : `EspaceCSInterfaceTest` et `BauxCSInterfaceTest`.
 */
@RunWith(AndroidJUnit4::class)
class BienvenueAuGroupeInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val baux = ResidenceSimulee(bauxDuConseil = FixturesBauxCS.BAUX)
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(requete = true) { methode, chemin, corps ->
            if ("/bailleur/" in chemin || "/lots/" in chemin) baux.repondre(methode, chemin, corps) else residence.repondre(methode, chemin, corps)
        }
    }

    private fun ouvrir(groupe: String?) {
        residence.groupe = groupe
        val contrat = VersionContrat.BIENVENUE_AU_GROUPE.toString()
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat)))
        ecran.setContent { ThemeCoproFirst { EcranEspaceCS(contexte) } }
    }

    private fun approuverUnArrivant() {
        ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")
        ecran.toucherTag(ReperesValidations.NOUVEL_ARRIVANT)
        ecran.amenerTag(ReperesValidations.GROUPE).assertIsOn()
        ecran.attendreTexte("le groupe lit le nom et le bâtiment, rien d’autre")
    }

    private fun accueil() = residence.recues.single { it.startsWith("POST /api/admin/utilisateurs/501/accueil-arrivant") }

    @After
    fun fermer() = serveur.close()

    @Test
    fun leConseilConfirmeEnValidant() {
        ouvrir("programme")
        approuverUnArrivant()
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        ecran.attendreTexte("Le message de bienvenue part vers le groupe.")
        assertTrue(accueil(), "\"partager_whatsapp\":true" in accueil())
    }

    /** Décochée, elle ne part pas, et rien n'est dit du groupe. */
    @Test
    fun leConseilLaDecoche() {
        ouvrir("programme")
        approuverUnArrivant()
        ecran.toucherTag(ReperesValidations.GROUPE)
        ecran.amenerTag(ReperesValidations.GROUPE).assertIsOff()
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        ecran.attendreTexte("Actions d'accueil envoyées (bienvenue, consignes, demandes syndic/CS).")
        assertTrue(accueil(), "\"partager_whatsapp\":false" in accueil())
        assertEquals(0, ecran.onAllNodes(hasText("part vers le groupe", substring = true)).fetchSemanticsNodes().size)
    }

    /** La case ne paraît qu'avec l'accueil : un compte validé sans « Nouvel Arrivant » n'annonce personne. */
    @Test
    fun sansNouvelArrivantAucuneCase() {
        ouvrir("programme")
        ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")
        ecran.amenerTag(ReperesValidations.NOUVEL_ARRIVANT).assertIsOff()
        ecran.attendreDisparitionTag(ReperesValidations.GROUPE)
    }

    /** Baux : la même case, cochée d'avance. */
    @Test
    fun dansLesBauxElleSOuvreCochee() {
        ouvrir("programme")
        ecran.toucherTag(ReperesOnglets.onglet("baux"))
        ecran.deplier(ReperesMonLot.personneDuBail(6))
        ecran.toucherTag(ReperesEspaceCS.bienvenue(6))
        ecran.amenerTag(ReperesEspaceCS.BIENVENUE_AU_GROUPE).assertIsOn()
        ecran.attendreTexte("Décochez si la personne ne veut pas y être annoncée.")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Message de bienvenue publié")
        assertTrue(baux.recues.any { it.startsWith("POST /api/bailleur/arrivants/6/bienvenue") && "true" in it })
    }
}
