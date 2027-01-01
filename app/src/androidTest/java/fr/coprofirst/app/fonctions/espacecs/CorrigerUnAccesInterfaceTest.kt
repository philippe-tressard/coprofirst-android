// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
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
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Le crayon du conseil et la corbeille de l'administrateur sur un accès du parc (#821) ; ce qui part : `SaisieAccesTest`. */
@RunWith(AndroidJUnit4::class)
class CorrigerUnAccesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }

    @After
    fun fermer() = serveur.close()

    private fun ouvrir(vararg roles: String = arrayOf("conseil_syndical")) {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines")), *roles)
        ecran.setContent { ThemeCoproFirst { EcranEspaceCS(contexte) } }
        ecran.toucherLOnglet("badges")
        // Les demandes et le stock la précèdent : sur un petit écran, elle ne se compose qu'une fois amenée.
        ecran.amenerTag(ReperesEspaceCS.BADGES_RECHERCHE)
    }

    private fun corriger(acces: String) {
        ecran.toucherTag(ReperesEspaceCS.badgesPorteur(acces))
        ecran.amenerTag(ReperesEspaceCS.badge(acces))
        ecran.toucherTag(ReperesDuParc.corriger(acces))
        ecran.attendreTag(ReperesDuParc.CODE)
    }

    private fun partie(quoi: String, vararg morceaux: String) = ecran.attendreQue("$quoi est parti", contexte = { residence.recues.takeLast(5).joinToString() }) {
        residence.recues.any { recue -> morceaux.all { it in recue } }
    }

    @Test
    fun leConseilCorrigeUnBadgeEtLeRetrouve() {
        ouvrir()
        corriger(ALIX)
        ecran.amenerTag(ReperesDuParc.CODE).performTextReplacement("4522")
        ecran.toucherTag(ReperesDuParc.etat("suspendu"))
        ecran.toucherTag(ReperesDuParc.ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesDuParc.CODE)
        partie("la correction", "PATCH", "/acces/admin/vigik/1", "\"code\":\"4522\"", "\"statut\":\"suspendu\"", "\"lot_id\":12", "\"porteur_id\":21")
        // Sous les yeux, chez son porteur, sans le rouvrir.
        ecran.amenerTag(ReperesEspaceCS.badge(ALIX)).assertIsDisplayed()
        ecran.attendre(hasTestTag(ReperesEspaceCS.badge(ALIX)) and hasAnyDescendant(hasText("4522", substring = true)))
    }

    /** Un badge rendu : remis en stock, il quitte le locataire, et se retrouve parmi ceux qui attendent. */
    @Test
    fun leBadgeRenduRepartEnStock() {
        ouvrir()
        corriger(BASILE)
        ecran.toucherTag(ReperesDuParc.detenteur(Detenteur.Stock.name))
        ecran.attendreDisparitionTag(ReperesDuParc.LOT)
        ecran.toucherTag(ReperesDuParc.etat("actif"))
        ecran.toucherTag(ReperesDuParc.ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesDuParc.CODE)
        partie("la remise en stock", "PATCH", "/acces/admin/vigik/2", "\"bail_id\":0", "\"porteur_id\":0", "\"lot_id\":0")
        ecran.attendreTag(ReperesEspaceCS.badgesPorteur(BASILE), "En stock")
    }

    /** Un badge qui attend en stock se corrige comme un autre : le remettre à un lot l'en sort. */
    @Test
    fun unBadgeEnStockSeDonneAUnLot() {
        residence.stockDansLeParc = true
        ouvrir()
        corriger(EN_STOCK)
        ecran.toucherTag(ReperesDuParc.detenteur(Detenteur.Lot.name))
        ecran.amenerTag(ReperesDuParc.ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTag(ReperesDuParc.LOT)
        ecran.attendreTag(ReperesDuParc.RECHERCHE)
        ecran.toucherTag(ReperesDuParc.choix(12))
        ecran.toucherTag(ReperesDuParc.ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesDuParc.CODE)
        partie("le badge du stock", "PATCH", "/acces/admin/vigik/900", "\"lot_id\":12", "\"prestataire_id\":0")
    }

    @Test
    fun unAutreLePorteEtSesPortesSeReprennent() {
        ouvrir()
        corriger(ALIX)
        ecran.toucherTag(ReperesDuParc.porte("bat_a"))
        ecran.toucherTag(ReperesDuParc.REPRENDRE)
        ecran.attendreTexte("Proposition reprise")
        // Un seul locataire au lot : il est proposé devant les comptes.
        ecran.toucherTag(ReperesDuParc.EN_MAIN)
        ecran.attendreTag(ReperesDuParc.RECHERCHE)
        ecran.toucherTag(ReperesDuParc.choix(0))
        ecran.toucherTag(ReperesDuParc.ENREGISTRER)
        partie("le nouveau porteur", "PATCH", "/acces/admin/vigik/1", "\"bail_id\":32", "\"bat_a\"", "\"jardin\"")
    }

    @Test
    fun unRefusLaisseLaSaisieEtSeDit() {
        ouvrir()
        residence.parc.refus = "Ce code est déjà celui d'un autre badge."
        corriger(ALIX)
        ecran.amenerTag(ReperesDuParc.CODE).performTextReplacement("417D5927")
        ecran.toucherTag(ReperesDuParc.ENREGISTRER)
        ecran.attendreTexte("Ce code est déjà celui d'un autre badge.")
        ecran.amenerTag(ReperesDuParc.CODE).assertTextContains("417D5927")
    }

    /** Sans les baux, le badge du locataire se lirait « personne de connu » : rien ne se corrige avant de les avoir lus. */
    @Test
    fun sansLesBauxRienNeSeCorrige() {
        residence.parc.bauxEnEchec = 503
        ouvrir()
        ecran.toucherTag(ReperesEspaceCS.badgesPorteur(BASILE))
        ecran.amenerTag(ReperesEspaceCS.badge(BASILE))
        ecran.toucherTag(ReperesDuParc.corriger(BASILE))
        ecran.attendreTexte("Réessayer")
        ecran.attendreDisparitionTag(ReperesDuParc.CODE)
        residence.parc.bauxEnEchec = null
        ecran.toucherTexte("Réessayer")
        ecran.attendreTag(ReperesDuParc.CODE)
    }

    @Test
    fun sansCodeNiPorteurRienNePart() {
        ouvrir()
        corriger(ALIX)
        ecran.amenerTag(ReperesDuParc.CODE).performTextReplacement(" ")
        ecran.amenerTag(ReperesDuParc.ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTexte("Annuler")
        // Une saisie entamée ne se perd pas d'un toucher.
        ecran.toucherTag(ReperesDuParc.ABANDONNER)
        ecran.attendreDisparitionTag(ReperesDuParc.CODE)
        assertTrue(residence.recues.none { it.startsWith("PATCH") })
    }

    @Test
    fun leConseilNeSupprimePas() {
        ouvrir()
        ecran.toucherTag(ReperesEspaceCS.badgesPorteur(ALIX))
        ecran.amenerTag(ReperesDuParc.corriger(ALIX))
        ecran.attendreDisparitionTag(ReperesDuParc.supprimer(ALIX))
    }

    @Test
    fun lAdministrateurSupprimeApresConfirmation() {
        ouvrir("conseil_syndical", "admin")
        ecran.toucherTag(ReperesEspaceCS.badgesPorteur(BASILE))
        ecran.amenerTag(ReperesEspaceCS.badge(BASILE))
        ecran.toucherTag(ReperesDuParc.supprimer(BASILE))
        ecran.attendreTexte("417D5927")
        assertTrue("rien avant la confirmation", residence.recues.none { it.startsWith("DELETE") })
        // Refusée, le badge reste, et la raison se dit.
        residence.parc.refus = "Ce badge a servi cette semaine."
        ecran.toucherTag(ReperesDuParc.SUPPRIMER_CONFIRMER)
        ecran.attendreTexte("Ce badge a servi cette semaine.")
        ecran.amenerTag(ReperesEspaceCS.badge(BASILE)).assertIsDisplayed()
        ecran.toucherTag(ReperesDuParc.supprimer(BASILE))
        ecran.toucherTag(ReperesDuParc.SUPPRIMER_CONFIRMER)
        ecran.attendreDisparitionTag(ReperesEspaceCS.badgesPorteur(BASILE))
        ecran.attendreTexte("Accès supprimé")
    }

    private companion object {
        const val ALIX = "vigik-1"
        const val BASILE = "vigik-2"
        const val EN_STOCK = "vigik-900"
    }
}
