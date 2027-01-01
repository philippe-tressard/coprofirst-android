// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Reconstruction
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Les consommables de « Matériel & clés » (coprofirst#4415, #831) — un stock dont on prend et qu'on remplit — et la liste pliée par type. */
@RunWith(AndroidJUnit4::class)
class StockInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val reconstruction = Reconstruction(ecran)
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }

    @After
    fun fermer() = serveur.close()

    private fun ouvrir(reste: Int = 2, contrat: VersionContrat = VersionContrat.CONSOMMABLES, sous: String? = null) {
        residence.materiel.poser(FixturesMateriel.avecUnStock(reste))
        ouvrirTelQuel(contrat, sous)
    }

    private fun ouvrirTelQuel(contrat: VersionContrat, sous: String? = null) {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat.toString())))
            .copy(ongletVise = OngletVise("materiel", sous))
        ecran.setContent { ThemeCoproFirst { reconstruction.Contenu { EcranEspaceCS(contexte) } } }
    }

    private fun geste(nom: String) = ReperesMateriel.geste(nom, STOCK)

    private fun sans(vararg reperes: String) = reperes.forEach { ecran.attendreDisparitionTag(it) }

    private fun deplier(type: String) = ecran.toucherTag(ReperesMateriel.bandeau(type)).let { }

    /** Depuis la carte repliée, d'un appui, jusqu'au dernier ; épuisé, il n'y a plus qu'à en remettre. */
    @Test
    fun onEnPrendJusquAuDernierPuisOnEnRemet() {
        ouvrir(reste = 2)
        deplier("consommable")
        ecran.attendreTexte("2 en stock")
        ecran.toucherTag(geste("consommer"))
        ecran.attendreTexte("S-01 : il en reste 1")
        ecran.toucherTag(geste("consommer"))
        ecran.attendreTexte("S-01 : le stock est épuisé")
        ecran.attendreTexte("Épuisé")
        ecran.attendreDisparitionTag(geste("consommer"))

        ecran.toucherTag(ReperesMateriel.carte(STOCK))
        ecran.toucherTag(geste("reapprovisionner"))
        ecran.amenerTag(ReperesMateriel.STOCK_AJOUTER).assertIsNotEnabled()
        ecran.amenerTag(ReperesMateriel.STOCK_NOMBRE).performTextReplacement("0")
        ecran.amenerTag(ReperesMateriel.STOCK_AJOUTER).assertIsNotEnabled()
        ecran.amenerTag(ReperesMateriel.STOCK_NOMBRE).performTextReplacement("12")
        ecran.toucherTag(ReperesMateriel.STOCK_AJOUTER)
        ecran.attendreTexte("S-01 : 12 en stock")
        ecran.attendreDisparitionTag(ReperesMateriel.STOCK_AJOUTER)
        assertEquals("ce qu'on ajoute, pas le total", "{\"nombre\":12}", residence.materiel.dernierCorps)
    }

    /** Le bouton gris s'explique : combien on peut encore ajouter (#846) ; un champ vide et un « 0 » ne disent rien. */
    @Test
    fun uneSaisieTropGrandeDitCombienOnPeutEncoreAjouter() {
        ouvrir(reste = 990)
        deplier("consommable")
        ecran.toucherTag(ReperesMateriel.carte(STOCK))
        ecran.toucherTag(geste("reapprovisionner"))
        ecran.amenerTag(ReperesMateriel.STOCK_NOMBRE).performTextReplacement("0")
        ecran.amenerTag(ReperesMateriel.STOCK_AJOUTER).assertIsNotEnabled()
        ecran.onNodeWithText(LIMITE).assertDoesNotExist()
        ecran.amenerTag(ReperesMateriel.STOCK_NOMBRE).performTextReplacement("20")
        ecran.attendreTexte(LIMITE)
        ecran.amenerTag(ReperesMateriel.STOCK_AJOUTER).assertIsNotEnabled()
        ecran.amenerTag(ReperesMateriel.STOCK_NOMBRE).performTextReplacement("9")
        ecran.amenerTag(ReperesMateriel.STOCK_AJOUTER).assertIsEnabled()
        ecran.onNodeWithText(LIMITE).assertDoesNotExist()
    }

    /** Un stock ne se prête, ne se perd ni ne tombe en panne, et n'a pas d'historique de prêts. */
    @Test
    fun unStockNOffreAucunGesteDuPret() {
        ouvrir()
        deplier("consommable")
        ecran.toucherTag(ReperesMateriel.carte(STOCK))
        ecran.amenerTag(geste("etiquette"))
        sans(geste("prendre"), geste("confier"), geste("perdre"), geste("historique"), geste("panne"))
        ecran.toucherTag(geste("vu"))
        ecran.attendreTexte("S-01 : vu aujourd’hui")
    }

    /** Corriger un stock, c'est le recompter : le total saisi remplace ce qu'il en reste. */
    @Test
    fun corrigerUnStockDitQueLeTotalLeRemplace() {
        ouvrir()
        deplier("consommable")
        ecran.toucherTag(ReperesMateriel.carte(STOCK))
        ecran.toucherTag(geste("corriger"))
        ecran.amenerTag(ReperesMateriel.FICHE_QUANTITE)
        ecran.attendreTexte("Recomptez d’abord : ce total remplace le stock.")
    }

    /** Le bandeau ouvert et la carte qu'on lisait se retrouvent : la liste pliée ne les cache pas au retour. */
    @Test
    fun leBandeauEtLaFicheOuvertsSurviventALaReconstruction() {
        ouvrir()
        deplier("consommable")
        ecran.toucherTag(ReperesMateriel.carte(STOCK))
        ecran.amenerTag(geste("reapprovisionner"))
        reconstruction.reconstruire()
        ecran.amenerTag(geste("reapprovisionner")).assertIsDisplayed()
    }

    @Test
    fun leSuiviIsoleCeQuiManque() {
        ouvrir(reste = 0)
        ecran.toucherTag(ReperesMateriel.suivi("Epuise"))
        ecran.amenerTag(ReperesMateriel.carte(STOCK))
        sans(ReperesMateriel.bandeau("cle"), ReperesMateriel.bandeau("materiel"))
    }

    /** Un autre a pris le dernier : la phrase du serveur se dit, et la liste relue montre le stock vide. */
    @Test
    fun unStockVideAilleursSeDitEtSeRelit() {
        ouvrir()
        deplier("consommable")
        ecran.amenerTag(geste("consommer"))
        residence.materiel.epuiseAilleurs(STOCK)
        ecran.toucherTag(geste("consommer"))
        ecran.attendreTexte("Le stock est épuisé : rafraîchissez la page.")
        ecran.attendreTexte("Épuisé")
        ecran.attendreDisparitionTag(geste("consommer"))
    }

    @Test
    fun unConsommableSAjouteAvecSonStock() {
        ouvrirTelQuel(VersionContrat.CONSOMMABLES)
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        ecran.toucherTag(ReperesMateriel.ficheNature("consommable"))
        ecran.amenerTag(ReperesMateriel.FICHE_NOM).performTextReplacement("Pile AA")
        ecran.amenerTag(ReperesMateriel.FICHE_LIEU).performTextReplacement("Loge")
        ecran.amenerTag(ReperesMateriel.FICHE_QUANTITE).performTextReplacement("200")
        ecran.amenerTag(ReperesMateriel.FICHE_ENREGISTRER).assertIsEnabled()
        // Deux cents ne se disent que d'un stock : redevenue une clé, la fiche en compte une.
        ecran.toucherTag(ReperesMateriel.ficheNature("cle"))
        ecran.amenerTag(ReperesMateriel.FICHE_QUANTITE).assertTextContains("1")
        ecran.toucherTag(ReperesMateriel.ficheNature("consommable"))
        ecran.amenerTag(ReperesMateriel.FICHE_QUANTITE).performTextReplacement("200")
        ecran.toucherTag(ReperesMateriel.FICHE_ENREGISTRER)
        ecran.attendreTexte("Fiche ajoutée")
        // Son bandeau s'ouvre avec elle.
        ecran.attendreTexte("S-09${Separateur.tiret}Pile AA")
        ecran.attendreTexte("200 en stock")
        assertTrue(residence.materiel.dernierCorps, "\"nature\":\"consommable\"" in residence.materiel.dernierCorps)
    }

    /** Une installation d'avant le contrat 4.54.0 refuserait le type : ni l'ajout ni le filtre ne le proposent. */
    @Test
    fun uneInstallationPlusAncienneNeProposePasLeType() {
        ouvrirTelQuel(VersionContrat.MATERIEL_ET_CLES)
        ecran.attendreTag(ReperesMateriel.nature("materiel"))
        sans(ReperesMateriel.nature("consommable"))
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        ecran.amenerTag(ReperesMateriel.ficheNature("materiel"))
        sans(ReperesMateriel.ficheNature("consommable"))
    }

    /** Tous pliés à l'arrivée ; en ouvrir un replie l'autre, les Archives comprises. */
    @Test
    fun unSeulBandeauOuvertALaFois() {
        ouvrir()
        ecran.amenerTag(ReperesMateriel.bandeau("consommable")).assert(isHeading())
        sans(ReperesMateriel.carte(1), ReperesMateriel.carte(3), ReperesMateriel.carte(STOCK))
        deplier("cle")
        ecran.amenerTag(ReperesMateriel.carte(1))
        deplier("materiel")
        ecran.attendreDisparitionTag(ReperesMateriel.carte(1))
        ecran.onNodeWithTag(ReperesMateriel.bandeau("materiel")).assertIsDisplayed()
        ecran.amenerTag(ReperesMateriel.carte(3))
        ecran.toucherTag(ReperesMateriel.ARCHIVES)
        ecran.amenerTag(ReperesMateriel.carte(5))
        ecran.attendreDisparitionTag(ReperesMateriel.carte(3))
        ecran.toucherTag(ReperesMateriel.ARCHIVES)
        ecran.attendreDisparitionTag(ReperesMateriel.carte(5))
    }

    /** Un seul type répond au filtre : il s'ouvre sans geste, même après qu'on a replié. */
    @Test
    fun unTypeSeulSOuvreSansGeste() {
        ouvrir()
        deplier("cle")
        deplier("cle")
        ecran.attendreDisparitionTag(ReperesMateriel.carte(1))
        ecran.toucherTag(ReperesMateriel.nature("consommable"))
        ecran.attendreTexte("Étiquettes des consommables (PDF)")
        ecran.amenerTag(ReperesMateriel.carte(STOCK))
    }

    /** L'étiquette d'un stock, ou son lien : son bandeau et sa carte s'ouvrent, la carte à l'écran. */
    @Test
    fun leLienDUneFicheOuvreSonBandeau() {
        ouvrir(sous = "objet-$STOCK")
        ecran.attendreTag(geste("reapprovisionner"))
        ecran.onNodeWithTag(ReperesMateriel.carte(STOCK)).assertIsDisplayed()
        sans(ReperesMateriel.carte(1), ReperesMateriel.carte(3))
    }

    private companion object {
        const val STOCK = 6
        const val LIMITE = "9 au plus : un stock ne dépasse pas 999 pièces."
    }
}
