// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.modeles.StatutUtilisateur
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.validations.ReperesValidations
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.EcranEspaceCS
import fr.coprofirst.app.fonctions.espacecs.ReperesEspaceCS
import fr.coprofirst.app.fonctions.espacecs.ReperesFiches
import fr.coprofirst.app.fonctions.espacecs.ResidenceSimuleeCS
import fr.coprofirst.app.fonctions.espacecs.contexteEspaceCS
import fr.coprofirst.app.fonctions.monlot.ReperesMonLot
import fr.coprofirst.app.fonctions.monlot.ResidenceSimulee
import fr.coprofirst.app.fonctions.profil.ReperesProfil
import fr.coprofirst.app.fonctions.profil.SectionArrivee
import fr.coprofirst.app.navigation.retourDuSysteme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L'arrivée ou l'achat déclaré (coprofirst#4130, #737) à l'écran, par le vrai client : la personne répond au Profil, corrige
 * et efface ; le conseil la lit en validant le compte, puis sur la fiche, d'où il prépare le bail ou la vente.
 */
@RunWith(AndroidJUnit4::class)
class ArriveeInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val baux = ResidenceSimulee()
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(requete = true) { methode, chemin, corps ->
            if ("/bailleur/" in chemin || "/lots/" in chemin) baux.repondre(methode, chemin, corps) else residence.repondre(methode, chemin, corps)
        }
    }
    private val ouvertes = mutableListOf<String>()
    private val navigateur = object : UriHandler {
        override fun openUri(uri: String) {
            ouvertes += uri
        }
    }

    private fun session() = serveur.session(residenceSimulee("https://residence.test", "Les Glycines"))

    private fun espaceCS() {
        val contexte = contexteEspaceCS(session())
        ecran.setContent { CompositionLocalProvider(LocalUriHandler provides navigateur) { ThemeCoproFirst { EcranEspaceCS(contexte) } } }
    }

    private fun recue(debut: String, contient: String = "") = ecran.attendreQue("« $debut… $contient » reçu", contexte = { residence.recues.joinToString("\n") }) {
        (residence.recues + baux.recues).any { it.startsWith(debut) && contient in it }
    }

    private fun presents(repere: String) = ecran.onAllNodes(hasTestTag(repere)).fetchSemanticsNodes().size

    @After
    fun fermer() = serveur.close()

    /** Aucune question n'est obligatoire : celles qu'une réponse rend utiles paraissent, et ce qui est laissé vide ne bloque rien. */
    @Test
    fun laPersonneRepondCorrigePuisEfface() {
        val service = ServiceMonArriveeApi(session())
        val dites = mutableListOf<Int>()
        ecran.setContent {
            ThemeCoproFirst { Column(Modifier.verticalScroll(rememberScrollState())) { SectionArrivee(service, StatutUtilisateur.COPROPRIÉTAIRE_RÉSIDENT) { dites += it } } }
        }
        ecran.attendreTexte("Tout est facultatif.")
        ecran.toucherTag(ReperesProfil.ARRIVEE_REPONDRE)
        ecran.attendreTag(ReperesArrivee.reponse(ReperesArrivee.ACHAT, true))
        // La question dit la différence avec « créer son compte » (coprofirst#4342, #795).
        ecran.attendreTexte("Emménagez-vous dans la résidence ?")
        ecran.attendreTexte("« Non » si vous y habitez déjà et créez seulement votre compte.")
        assertEquals("rien sur les biens avant « oui »", 0, presents(ReperesArrivee.bien("cave")))
        ecran.toucherTag(ReperesArrivee.reponse(ReperesArrivee.ACHAT, true))
        ecran.toucherTag(ReperesArrivee.bien("cave"))
        ecran.toucherTag(ReperesArrivee.numero("cave"))
        ecran.onNodeWithTag(ReperesArrivee.numero("cave")).performTextInput("12, 13")
        ecran.toucherTag(ReperesArrivee.ENREGISTRER)
        recue("PUT /api/auth/mon-arrivee", "\"biens\":[{\"nature\":\"cave\",\"numero\":\"12\"},{\"nature\":\"cave\",\"numero\":\"13\"}]")
        ecran.attendreTexte("Cave 12, Cave 13")
        ecran.toucherTag(ReperesProfil.ARRIVEE_EFFACER)
        ecran.toucherTag(ReperesProfil.ARRIVEE_EFFACER_CONFIRMER)
        ecran.attendreDisparitionTag(ReperesProfil.ARRIVEE_EFFACER)
        ecran.attendreTexte("Tout est facultatif.")
        assertEquals(2, dites.size)
    }

    /** « J'emménage » coche « Nouvel arrivant » ; le conseil complète, et choisit les lots de la société — aucun d'avance. */
    @Test
    fun leConseilLitLesReponsesEnValidantLeCompte() {
        residence.arrivees.poser(501, ArriveesSimulees.ACHAT)
        espaceCS()
        ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")
        ecran.attendreTexte("Claude FICTIF")
        ecran.amener(hasTestTag(ReperesValidations.NOUVEL_ARRIVANT)).assertIsOn()
        ecran.toucherTag(ReperesArrivee.COMPLETER)
        ecran.toucherTag(ReperesArrivee.reponse(ReperesArrivee.EMMENAGE, false))
        ecran.toucherTag(ReperesArrivee.ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesArrivee.ENREGISTRER)
        recue("PUT /api/admin/utilisateurs/501/arrivee", "\"version\":\"v1\"")
        ecran.amener(hasTestTag(ReperesValidations.NOUVEL_ARRIVANT)).assertIsOff()
        ecran.amener(hasTestTag(ReperesArrivee.ligne(81))).assertIsOff()
        ecran.toucherTag(ReperesArrivee.ligne(81))
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        ecran.attendreTexte("Lots de la société rattachés à ce compte.")
        recue("POST /api/admin/utilisateurs/501/societe/confirmer", "[81]")
        assertTrue(residence.recues.none { "accueil-arrivant" in it })
    }

    /** Des réponses illisibles se disent, et le compte se valide quand même. */
    @Test
    fun desReponsesIllisiblesNEmpechentPasDeValider() {
        residence.arrivees.lectureEnEchec = 500
        espaceCS()
        ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")
        ecran.attendreTag(ReperesArrivee.ILLISIBLE)
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesValidations.compte(501))
    }

    private fun fiche() {
        espaceCS()
        ecran.toucherTag(ReperesOnglets.onglet("fiches"))
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.attendreTag(ReperesFiches.RETOUR)
    }

    /** Les lots de la société ont changé entre-temps : la phrase du serveur, la nouvelle liste, la case gardée ; le nouvel essai passe. */
    @Test
    fun desLotsDeSocietePerimesSeRelisentSurLaFiche() {
        residence.arrivees.poser(31, ArriveesSimulees.ACHAT)
        fiche()
        ecran.toucherTag(ReperesArrivee.ligne(81))
        residence.arrivees.lotsRemplacants = """[{"import_id": 81, "nom_du_fichier": "SCI EXEMPLE", "nom_du_lot": "Logement 31 (lot 12)"},
            {"import_id": 82, "nom_du_fichier": "SCI EXEMPLE", "nom_du_lot": "Cave (lot 47)"}]"""
        ecran.toucherTag(ReperesArrivee.RATTACHER)
        ecran.attendreTexte(ArriveesSimulees.REFUS_SOCIETE)
        ecran.amener(hasTestTag(ReperesArrivee.ligne(82))).assertIsOff()
        ecran.amener(hasTestTag(ReperesArrivee.ligne(81))).assertIsOn()
        ecran.toucherTag(ReperesArrivee.RATTACHER)
        ecran.attendreDisparitionTag(ReperesArrivee.ligne(81))
    }

    /** Un acheteur : la vente s'ouvre sur le site, lot et acheteur repris ; un bien sans lot le dit ; « Traité » règle le reste. */
    @Test
    fun laFicheMeneALaVenteEtNoteCeQuiEstTraite() {
        residence.arrivees.poser(31, ArriveesSimulees.ACHAT)
        fiche()
        ecran.toucherTag(ReperesFiches.vente(45))
        ecran.waitForIdle()
        assertEquals(listOf("https://residence.test/espace-cs/fiches?lot=45&acheteur=31"), ouvertes)
        ecran.amener(hasText("Lot à retrouver : la vente s’enregistre sur sa fiche."))
        ecran.toucherTag(ReperesFiches.traite(1))
        ecran.attendreDisparitionTag(ReperesFiches.vente(45))
        ecran.toucherTag(ReperesFiches.traite(2))
        ecran.attendreDisparitionTag(ReperesFiches.traite(2))
        ecran.toucherTag(ReperesArrivee.ligne(81))
        ecran.toucherTag(ReperesArrivee.RATTACHER)
        ecran.attendreDisparitionTag(ReperesArrivee.RATTACHER)
    }

    /** Un locataire : son bail s'ouvre sur l'onglet « Baux », compte, entrée et lot repris ; la feuille refermée, il se rouvre. Enregistré, il règle son bien. */
    @Test
    fun laFicheDUnLocatairePrepareSonBail() {
        residence.statutDeLaPersonne = "locataire"
        residence.arrivees.poser(31, ArriveesSimulees.BAIL)
        fiche()
        ecran.toucherTag(ReperesFiches.preparerLeBail(15))
        ecran.attendreTag(ReperesEspaceCS.ARRIVANT_LOTS)
        ecran.attendreTexte("15/12/2026")
        assertEquals("un compte ne se ressaisit pas", 0, presents(ReperesEspaceCS.ARRIVANT_NOM))
        ecran.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss), useUnmergedTree = true).performSemanticsAction(SemanticsActions.Dismiss)
        ecran.attendreDisparitionTag(ReperesEspaceCS.ARRIVANT_LOTS)
        ecran.retourDuSysteme()
        ecran.toucherTag(ReperesFiches.preparerLeBail(15))
        ecran.attendreTexte("15/12/2026")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        recue("POST /api/bailleur/arrivants", "{\"lot_ids\":[15],\"locataire_id\":31,\"date_entree\":\"2026-12-15\"}")
        ecran.attendreDisparitionTag(ReperesEspaceCS.ARRIVANT_LOTS)
        ecran.amenerTag(ReperesEspaceCS.NOUVEL_ARRIVANT)
        // Le serveur a réglé le bien avec le bail : de retour, la fiche relue ne le propose plus.
        residence.arrivees.poser(31, """{"renseignee": true, "traitee": true, "emmenage": true, "biens": []}""")
        ecran.retourDuSysteme()
        ecran.amener(hasText("Emménagement récent"))
        ecran.attendreDisparitionTag(ReperesFiches.preparerLeBail(15))
    }
}
