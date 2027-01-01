// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.toucherLOnglet
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.acces.Detenteur
import fr.coprofirst.app.fonctions.espacecs.acces.ReperesDuParc
import fr.coprofirst.app.fonctions.espacecs.demandes.ReperesDemandes
import fr.coprofirst.app.session.ErreurService
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** « Enregistrer un accès » et l'export du parc (#855) ; ce qui part, selon le détenteur : `SaisieAccesTest`. */
@RunWith(AndroidJUnit4::class)
class AjouterUnAccesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }

    @After
    fun fermer() = serveur.close()

    private fun ouvrir(cadre: Modifier = Modifier) {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines")), "conseil_syndical")
        ecran.setContent { ThemeCoproFirst { Box(cadre) { EcranEspaceCS(contexte) } } }
        ecran.toucherLOnglet("badges")
        ecran.amenerTag(ReperesDuParc.AJOUTER)
    }

    private fun partie(quoi: String, vararg morceaux: String) = ecran.attendreQue("$quoi est parti", contexte = { residence.recues.takeLast(5).joinToString() }) {
        residence.recues.any { recue -> morceaux.all { it in recue } }
    }

    @Test
    fun leConseilEnregistreUneTelecommandeEtLaRetrouve() {
        ouvrir()
        ecran.toucherTag(ReperesDuParc.AJOUTER)
        ecran.attendreTag(ReperesDuParc.CODE)
        ecran.toucherTag(ReperesDuParc.type("telecommande"))
        ecran.amenerTag(ReperesDuParc.CODE).performTextReplacement("TC-88")
        ecran.amenerTag(ReperesDuParc.ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTag(ReperesDuParc.LOT)
        ecran.attendreTag(ReperesDuParc.RECHERCHE)
        ecran.toucherTag(ReperesDuParc.choix(12))
        ecran.toucherTag(ReperesDuParc.ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesDuParc.CODE)
        partie("la télécommande", "POST", "/acces/admin/telecommande ", "\"code\":\"TC-88\"", "\"lot_id\":12")
        // Son porteur s'est déplié : elle est sous les yeux, sans le chercher.
        ecran.amenerTag(ReperesEspaceCS.badge("telecommande-1000")).assertIsDisplayed()
    }

    /** Un badge neuf n'entre pas au stock d'ici, et une saisie entamée ne se perd pas d'un toucher. */
    @Test
    fun unTypeChangeEstUneSaisieEntamee() {
        ouvrir()
        ecran.toucherTag(ReperesDuParc.AJOUTER)
        ecran.attendreTag(ReperesDuParc.CODE)
        ecran.amenerTag(ReperesDuParc.detenteur(Detenteur.Lot.name))
        ecran.attendreDisparitionTag(ReperesDuParc.detenteur(Detenteur.Stock.name))
        ecran.toucherTag(ReperesDuParc.type("telecommande"))
        ecran.toucherTexte("Annuler")
        ecran.toucherTag(ReperesDuParc.ABANDONNER)
        ecran.attendreDisparitionTag(ReperesDuParc.CODE)
        assertTrue(residence.recues.none { it.startsWith("POST") && "/acces/admin/" in it })
    }

    @Test
    fun lePremierAccesDUneResidenceSEnregistre() {
        residence.parc.vide = true
        ouvrir()
        ecran.attendreTexte("Aucun badge enregistré")
        ecran.toucherTag(ReperesDuParc.AJOUTER)
        ecran.attendreTag(ReperesDuParc.CODE)
    }

    /** Les actions du registre ne cachent pas le stock qu'on vient voir : la ligne touchée l'amène sous les yeux, même sur un petit téléphone. */
    @Test
    fun leStockSeMontreSousLesActions() {
        residence.stockDansLeParc = true
        ouvrir(Modifier.requiredSize(320.dp, 640.dp))
        ecran.toucherTag(ReperesDemandes.stockLigne("vigik-tous"))
        // Composée d'abord : `isDisplayed` lève sur une ligne que la liste n'a pas encore composée.
        ecran.attendreTag(ReperesEspaceCS.badgesPorteur("vigik-900"))
        ecran.attendreQue("le stock est sous les yeux") { ecran.onNodeWithTag(ReperesEspaceCS.badgesPorteur("vigik-900")).isDisplayed() }
    }

    /** Un classeur s'ouvre dans une app de l'appareil : l'essai s'arrête à ce que l'app en dit, demandé puis refusé. */
    @Test
    fun unExportEnEchecSeDit() {
        residence.parc.exportEnEchec = 503
        ouvrir()
        ecran.toucherTag(ReperesDuParc.exporter("telecommande"))
        partie("l'export", "GET", "/acces/admin/telecommande/export.xlsx")
        ecran.attendreTexte(InstrumentationRegistry.getInstrumentation().targetContext.getString(ErreurService.Inattendue.phraseRes))
        ecran.amenerTag(ReperesDuParc.exporter("telecommande")).assertIsEnabled()
    }
}
