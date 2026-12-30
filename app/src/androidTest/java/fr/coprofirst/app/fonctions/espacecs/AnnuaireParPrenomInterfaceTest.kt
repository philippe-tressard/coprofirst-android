// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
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

    /** Une résidence d'avant la porte : le prénom ne part pas, et l'écran n'en dit rien. */
    @Test
    fun avantLaPorteLePrenomNePartPas() {
        ouvrir(VERSION_CONTRAT_PLANCHER)
        ecran.toucherTag(ReperesEspaceCS.ANNUAIRE_SYNDIC_AJOUTER)
        saisir(ReperesEspaceCS.FEUILLE_PRENOM, "Sacha")
        saisir(ReperesEspaceCS.FEUILLE_NOM, "Inventé")
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_NOM_AFFICHE)
        ecran.attendreQue("la question du nom part") { residence.recues.any { it.startsWith("GET /api/admin/annuaire/rapprochement?") } }
        assertTrue(residence.recues.none { it.contains("/rapprochement?") && it.contains("prenom=") })
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_AUCUN_INSCRIT)
    }
}
