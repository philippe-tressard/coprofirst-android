// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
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
import fr.coprofirst.app.fonctions.espacecs.ReperesFiches
import fr.coprofirst.app.fonctions.espacecs.ResidenceSimuleeCS
import fr.coprofirst.app.fonctions.espacecs.contexteEspaceCS
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Les lots que le nom ne suffit pas à attribuer (#771), à l'écran, par le vrai client : à la validation d'un compte, puis sur la fiche. */
@RunWith(AndroidJUnit4::class)
class LotsDuNomInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }

    @After
    fun fermer() = serveur.close()

    private fun espaceCS(contrat: String = VersionContrat.LOTS_DU_NOM.toString(), langue: String = LangueDeLInterface.FRANCAIS) {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat)))
        val android = LangueAppliquee.envelopper(InstrumentationRegistry.getInstrumentation().targetContext, langue)
        ecran.setContent { CompositionLocalProvider(LocalContext provides android) { ThemeCoproFirst { EcranEspaceCS(contexte) } } }
    }

    private fun approuver() = ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")

    private fun recue(requete: String) = ecran.attendreQue("« $requete » reçu", contexte = { residence.recues.joinToString("\n") }) { requete in residence.recues }

    private fun jamaisLus() = assertTrue(residence.recues.toString(), residence.recues.none { "lots-du-nom" in it })

    @Test
    fun leConseilCocheLesLotsEnValidantLeCompte() {
        residence.lotsDuNom.poser(501, LotsDuNomSimules.FAMILLE)
        espaceCS()
        approuver()
        ecran.attendreTexte("sans nommer cette personne en entier")
        ecran.attendreTexte("Dominique FICTIF —\u00A0Logement 11 (lot 3), Cave (lot 40)")
        ecran.attendreTexte("Alix FICTIF —\u00A0Aucun lot")
        ecran.amenerTag(ReperesArrivee.lotDuNom(71)).assertIsOff()
        ecran.amenerTag(ReperesArrivee.lotDuNom(72)).assertIsOff()
        ecran.toucherTag(ReperesArrivee.lotDuNom(72))
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        recue("POST /api/admin/comptes/501/traiter {\"action\":\"valider\",\"import_ids\":[72]}")
        ecran.attendreDisparitionTag(ReperesValidations.compte(501))
    }

    /** Un homonyme : une autre question ; aucun coché, le conseil a dit qu'aucun n'est à elle. */
    @Test
    fun unHomonymeSeDitEtAucunLotNePartSansCase() {
        residence.lotsDuNom.poser(501, LotsDuNomSimules.HOMONYME)
        espaceCS()
        approuver()
        ecran.attendreTexte("Une autre personne porte le même nom et le même prénom.")
        ecran.attendreTexte("Portent aussi ce nom :")
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        recue("POST /api/admin/comptes/501/traiter {\"action\":\"valider\",\"import_ids\":[]}")
    }

    /** Illisibles, ils se disent ; le compte se valide, sans prétendre que le conseil les a vus. */
    @Test
    fun desLotsIllisiblesNEmpechentPasDeValider() {
        residence.lotsDuNom.lectureEnEchec = 500
        espaceCS()
        approuver()
        ecran.attendreTag(ReperesArrivee.NOM_ILLISIBLE)
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        recue("POST /api/admin/comptes/501/traiter {\"action\":\"valider\"}")
    }

    /** Une installation plus ancienne : aucun appel de plus, la même validation. */
    @Test
    fun uneInstallationPlusAncienneGardeSonEcran() {
        residence.lotsDuNom.poser(501, LotsDuNomSimules.FAMILLE)
        espaceCS(VERSION_CONTRAT_PLANCHER)
        approuver()
        ecran.attendreTag(ReperesArrivee.COMPLETER)
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        recue("POST /api/admin/comptes/501/traiter {\"action\":\"valider\"}")
        jamaisLus()
    }

    private fun fiche() {
        ecran.toucherTag(ReperesOnglets.onglet("fiches"))
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.attendreTag(ReperesFiches.RETOUR)
    }

    private fun lecturesDeLaFiche() = residence.recues.count { it.startsWith("GET") && "/fiches/personnes/31" in it }

    @Test
    fun laFicheRattacheLesLotsPuisSeRelit() {
        residence.lotsDuNom.poser(31, LotsDuNomSimules.FAMILLE)
        espaceCS()
        fiche()
        ecran.amenerTag(ReperesArrivee.NOM_RATTACHER).assertIsNotEnabled()
        ecran.toucherTag(ReperesArrivee.lotDuNom(71))
        ecran.toucherTag(ReperesArrivee.lotDuNom(72))
        ecran.amenerTag(ReperesArrivee.NOM_RATTACHER).assertIsEnabled()
        val avant = lecturesDeLaFiche()
        assertTrue(residence.recues.toString(), avant > 0)
        ecran.toucherTag(ReperesArrivee.NOM_RATTACHER)
        ecran.attendreTexte("Lots rattachés à ce compte.")
        recue("POST /api/admin/utilisateurs/31/lots-du-nom/confirmer {\"import_ids\":[71,72]}")
        ecran.attendreDisparitionTag(ReperesArrivee.NOM_RATTACHER)
        ecran.attendreQue("la fiche relue") { lecturesDeLaFiche() > avant }
    }

    /** La liste a changé entre-temps : la phrase du serveur, puis la nouvelle liste. */
    @Test
    fun uneListePerimeeSeRelit() {
        residence.lotsDuNom.poser(31, LotsDuNomSimules.HOMONYME)
        espaceCS()
        fiche()
        ecran.toucherTag(ReperesArrivee.lotDuNom(73))
        residence.lotsDuNom.remplacante = LotsDuNomSimules.FAMILLE
        ecran.toucherTag(ReperesArrivee.NOM_RATTACHER)
        ecran.attendreTexte(LotsDuNomSimules.REFUS)
        ecran.attendreDisparitionTag(ReperesArrivee.lotDuNom(73))
        ecran.amenerTag(ReperesArrivee.lotDuNom(72)).assertIsOff()
    }

    /** En anglais, sur la fiche : une fenêtre, elle, suit la langue de l'activité, que l'essai ne pose pas. */
    @Test
    fun laFicheLeDitEnAnglais() {
        residence.lotsDuNom.poser(31, LotsDuNomSimules.HOMONYME)
        espaceCS(langue = LangueDeLInterface.ANGLAIS)
        fiche()
        ecran.amenerTag(ReperesArrivee.lotDuNom(73))
        ecran.attendreTexte("Another person has the same surname and first name.")
        ecran.attendreTexte("Also have this surname:")
    }

    @Test
    fun laFicheDUneInstallationPlusAncienneNeChangePas() {
        residence.lotsDuNom.poser(31, LotsDuNomSimules.FAMILLE)
        espaceCS(VERSION_CONTRAT_PLANCHER)
        fiche()
        ecran.amenerTag(ReperesFiches.section("arrivee"))
        jamaisLus()
    }
}
