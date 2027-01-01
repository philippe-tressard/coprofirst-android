// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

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
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Espace CS › Annuaire : une fiche se relie à la frappe au seul inscrit de ce prénom et de ce nom (#811, coprofirst#4368). */
@RunWith(AndroidJUnit4::class)
class AnnuaireParPrenomInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }

    @After
    fun fermer() = serveur.close()

    private fun ouvrir(contrat: String = VersionContrat.INSCRIT_PAR_PRENOM.toString()) {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat))
        ecran.setContent { ThemeCoproFirst { EcranEspaceCS(contexteEspaceCS(session).copy(ongletVise = OngletVise("annuaire"))) } }
        ecran.attendreTag(ReperesEspaceCS.annuaireConseil(0))
    }

    private fun saisir(repere: String, texte: String) = ecran.amenerTag(repere).performTextReplacement(texte)

    /** « Fait quand » : le lien s'affiche avant l'enregistrement ; un autre prénom du même nom n'en affiche aucun. */
    @Test
    fun lePrenomPuisLeNomRelientAvantLEnregistrement() {
        ouvrir()
        ecran.toucherTag(ReperesEspaceCS.ANNUAIRE_CONSEIL_AJOUTER)
        saisir(ReperesEspaceCS.FEUILLE_PRENOM, "Alix")
        saisir(ReperesEspaceCS.FEUILLE_NOM, "Inventé")
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_INSCRIT_LIE)
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_LOGEMENT)

        saisir(ReperesEspaceCS.FEUILLE_PRENOM, "Sacha")
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_AUCUN_INSCRIT)
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_INSCRIT_LIE)
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_LOGEMENT)

        saisir(ReperesEspaceCS.FEUILLE_PRENOM, "Alix")
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_INSCRIT_LIE)
        ecran.amenerTag(repereEnregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)).toucher()
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        assertTrue(residence.recues.any { it.startsWith("PUT /api/admin/annuaire/cs") && it.contains("\"user_id\":31") })
    }

    /** Un lien enregistré survit à une correction du nom ; « Délier » l'ôte. */
    @Test
    fun leLienEnregistreResteJusquADelier() {
        ouvrir()
        ecran.toucherTag("${ReperesEspaceCS.annuaireConseil(0)}.gestes")
        ecran.toucherTag("${ReperesEspaceCS.annuaireConseil(0)}.modifier")
        saisir(ReperesEspaceCS.FEUILLE_NOM, "Exempl")
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_INSCRIT_LIE)
        ecran.toucherTag(ReperesEspaceCS.FEUILLE_DELIER)
        ecran.attendreTexte("Aucun inscrit lié : il en faut un seul à ce prénom et ce NOM")
        ecran.amenerTag(repereEnregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)).toucher()
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        assertTrue(residence.recues.last { it.startsWith("PUT /api/admin/annuaire/cs") }.let { !it.contains("\"user_id\":21") })
    }

    private fun corriger(carte: String) {
        ecran.toucherTag("$carte.gestes")
        ecran.toucherTag("$carte.modifier")
    }

    private fun enregistrer(feuille: String) = ecran.toucherTag(repereEnregistrer(feuille))
    private fun envois(cote: String) = residence.recues.filter { it.startsWith("PUT /api/admin/annuaire/$cote") }

    /** « Fait quand » : la fiche dit à qui elle est liée ; renommée, le conseil confirme ou revient ; « Délier » tient (coprofirst#4386, #825). */
    @Test
    fun uneFicheRenommeeSeConfirmeOuSeDelie() {
        ouvrir(VersionContrat.LIEN_RETIRE.toString())
        corriger(ReperesEspaceCS.annuaireConseil(0))
        ecran.attendreTexte("Inscrit lié : Camille EXEMPLE")
        saisir(ReperesEspaceCS.FEUILLE_PRENOM, "Alix")
        saisir(ReperesEspaceCS.FEUILLE_NOM, "Inventé")
        enregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        ecran.attendreTexte("Alix INVENTÉ : cette fiche reste liée à un autre inscrit, Camille EXEMPLE.")
        ecran.toucherTexte("Revenir à la fiche")
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_GARDER_LIEN)
        assertTrue("rien n'est parti", envois("cs").isEmpty())

        ecran.toucherTag(ReperesEspaceCS.FEUILLE_DELIER)
        ecran.attendre(hasTestTag(ReperesEspaceCS.FEUILLE_AUCUN_INSCRIT) and hasAnyDescendant(hasText("Aucun inscrit lié")))
        enregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        assertTrue(envois("cs").single().let { "\"lien_retire\":true" in it && "\"user_id\":21" !in it })
        corriger(ReperesEspaceCS.annuaireConseil(0))
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_AUCUN_INSCRIT)
    }

    /** « Garder le lien » enregistre, et ne se redemande pas à l'ouverture suivante. */
    @Test
    fun garderLeLienEnregistre() {
        ouvrir(VersionContrat.LIEN_RETIRE.toString())
        corriger(ReperesEspaceCS.annuaireConseil(0))
        saisir(ReperesEspaceCS.FEUILLE_PRENOM, "Alix")
        saisir(ReperesEspaceCS.FEUILLE_NOM, "Inventé")
        enregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        ecran.toucherTag(ReperesEspaceCS.FEUILLE_GARDER_LIEN)
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        corriger(ReperesEspaceCS.annuaireConseil(0))
        ecran.attendreTexte("Inscrit lié : Camille EXEMPLE")
        enregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        assertEquals(2, envois("cs").size)
    }

    /** L'aide n'a pas répondu : l'enregistrement révèle l'écart, et y revenir dit que la fiche est enregistrée. */
    @Test
    fun unEcartReveleParLEnregistrementLeDit() {
        residence.annuaire.aideEnPanne = true
        ouvrir(VersionContrat.LIEN_RETIRE.toString())
        corriger(ReperesEspaceCS.annuaireConseil(0))
        saisir(ReperesEspaceCS.FEUILLE_PRENOM, "Alix")
        saisir(ReperesEspaceCS.FEUILLE_NOM, "Inventé")
        enregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_GARDER_LIEN)
        ecran.toucherTexte("Revenir à la fiche")
        ecran.amenerTag(ReperesEspaceCS.FEUILLE_RESTE_LIEE)
        ecran.attendreTexte("La fiche est enregistrée, et reste liée à Camille EXEMPLE.")
        ecran.toucherTag(ReperesEspaceCS.FEUILLE_DELIER)
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_RESTE_LIEE)
        enregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        assertTrue(envois("cs").last().contains("\"lien_retire\":true"))
    }

    /** Un ordre refusé se dit, avec le motif du serveur ; un refus d'une fiche s'affiche tel quel. */
    @Test
    fun unRefusSeDitAvecSonMotif() {
        ouvrir(VersionContrat.LIEN_RETIRE.toString())
        residence.annuaire.refus = "Annuaire verrouillé."
        ecran.toucherTag("${ReperesEspaceCS.annuaireSyndic(1)}.gestes")
        ecran.toucherTag("${ReperesEspaceCS.annuaireSyndic(1)}.monter")
        ecran.attendreTexte("Le nouvel ordre n’est pas enregistré. Annuaire verrouillé.")
        ecran.amenerTag(ReperesEspaceCS.annuaireSyndic(0))
        residence.annuaire.refus = "Le compte lié à la fiche « Camille EXEMPLE » n'est pas ouvert. Déliez-la, puis enregistrez."
        corriger(ReperesEspaceCS.annuaireConseil(0))
        enregistrer(ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL)
        ecran.attendreTexte("Déliez-la, puis enregistrez.")
        ecran.amenerTag(ReperesEspaceCS.FEUILLE_DELIER)
    }

    /** Au contrat 4.47.0, une v4.79.0 ignorerait le prénom et relierait par le nom seul : il ne part pas, et l'écran n'en dit rien. */
    @Test
    fun avantLaPorteLePrenomNePartPas() {
        ouvrir("4.47.0")
        ecran.toucherTag(ReperesEspaceCS.ANNUAIRE_SYNDIC_AJOUTER)
        saisir(ReperesEspaceCS.FEUILLE_PRENOM, "Sacha")
        saisir(ReperesEspaceCS.FEUILLE_NOM, "Inventé")
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_NOM_AFFICHE)
        ecran.attendreQue("la question du nom part") { residence.recues.any { it.startsWith("GET /api/admin/annuaire/rapprochement?") } }
        assertTrue(residence.recues.none { it.contains("/rapprochement?") && it.contains("prenom=") })
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_AUCUN_INSCRIT)
    }
}
