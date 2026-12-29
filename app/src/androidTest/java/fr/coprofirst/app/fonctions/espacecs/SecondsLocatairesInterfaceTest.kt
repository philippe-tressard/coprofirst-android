// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.commun.validations.ReperesValidations
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.monlot.FixturesBauxCS
import fr.coprofirst.app.fonctions.monlot.FixturesHistorique
import fr.coprofirst.app.fonctions.monlot.ReperesMonLot
import fr.coprofirst.app.fonctions.monlot.ResidenceSimulee
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Deux locataires sur un même lot, et les locataires successifs aux Archives (coprofirst#4323, #788), à l'écran, par le vrai client. */
@RunWith(AndroidJUnit4::class)
class SecondsLocatairesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }
    private val servis = VersionContrat.LOCATAIRES_DU_LOT.toString()

    @After
    fun fermer() {
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        serveur.close()
    }

    private fun session(contrat: String) = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat))

    private fun espaceCS(cas: String, contrat: String = servis, langue: String = LangueDeLInterface.FRANCAIS) {
        residence.locataires.poser(cas)
        val contexte = contexteEspaceCS(session(contrat))
        val android = LangueAppliquee.envelopper(InstrumentationRegistry.getInstrumentation().targetContext, langue)
        ecran.setContent { CompositionLocalProvider(LocalContext provides android) { ThemeCoproFirst { EcranEspaceCS(contexte) } } }
        ecran.attendreTag(ReperesValidations.compte(501)) // la file est lue : ce qui manque manque vraiment
    }

    private fun gestes() = residence.recues.filter { it.startsWith("POST") }

    @Test
    fun leConseilConfirmeUnMemeFoyer() {
        espaceCS(LocatairesSimules.REMPLACEMENT)
        ecran.attendreTexte("Logement 32 (lot 13) ·\u00A0Propriétaire : Claude ESSAI")
        ecran.attendreTexte("Remplacement probable")
        ecran.attendreTexte("sans compte")
        ecran.toucherTag("$CAS.meme-foyer")
        ecran.attendreTexte("Même foyer enregistré")
        ecran.attendreTexte("Rien à confirmer.")
        assertEquals(listOf("POST /api/admin/seconds-locataires/meme-foyer {\"ancien\":\"bail:41\",\"nouveau\":\"compte:62\"}"), gestes())
        // Rangé sous « Mêmes foyers », où seul le départ reste.
        ecran.attendreDisparitionTag(CAS)
        ecran.toucherTag(ReperesLocataires.FOYERS)
        ecran.attendreTag("$CAS.depart")
        ecran.attendreDisparitionTag("$CAS.meme-foyer")
        ecran.attendreTexte("par Conseil syndical")
    }

    /** L'ancien est retenu d'abord ; les lots nommés sont ceux de qui part, avant de confirmer. */
    @Test
    fun leDepartNommeLesLotsRendus() {
        espaceCS(LocatairesSimules.REMPLACEMENT)
        ecran.toucherTag("$CAS.depart")
        ecran.attendreTexte("Lots rendus : Logement 32 (lot 13), Cave (lot 46). ")
        ecran.amener(hasText("Dominique FICTIF") and isSelectable()).assertIsSelected()
        ecran.toucher(hasText("Alix EXEMPLE") and isSelectable())
        ecran.attendreTexte("Lots rendus : Logement 32 (lot 13). ")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Départ enregistré")
        ecran.attendreDisparitionTag(CAS)
        ecran.attendreDisparition(hasText("Deux locataires sur un même lot"))
        assertEquals(
            listOf("POST /api/admin/seconds-locataires/depart {\"ancien\":\"bail:41\",\"nouveau\":\"compte:62\",\"parti\":\"compte:62\",\"date_sortie\":\"${aujourdhui()}\"}"),
            gestes(),
        )
    }

    /** Un compte à valider : aucun geste ; validé dans la file au-dessus, la carte se relit et les ouvre. */
    @Test
    fun aucunGesteAvantDAvoirValideLeCompte() {
        espaceCS(LocatairesSimules.A_VALIDER)
        ecran.attendreTexte("Validez d’abord son compte, plus haut.")
        ecran.attendreTexte("compte à valider")
        ecran.attendreDisparitionTag("$EN_ATTENTE.meme-foyer")
        ecran.attendreDisparitionTag("$EN_ATTENTE.depart")
        ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        ecran.attendreTag("$EN_ATTENTE.meme-foyer")
        // Celui qui ne quitterait aucun lot n'est pas proposé.
        ecran.toucherTag("$EN_ATTENTE.depart")
        ecran.amener(hasText("Dominique FICTIF") and isSelectable()).assertIsSelected()
        ecran.attendreDisparition(hasText("Camille EXEMPLE") and isSelectable())
    }

    /** La situation a changé, et ce cas n'y est plus : la feuille se ferme, la phrase du serveur se dit, la liste est la nouvelle. */
    @Test
    fun unCasDisparuNeSeConfirmePas() {
        espaceCS(LocatairesSimules.REMPLACEMENT)
        residence.locataires.remplacante = LocatairesSimules.FOYER
        ecran.toucherTag("$CAS.depart")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte(LocatairesSimules.REFUS)
        ecran.attendreDisparitionTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreDisparitionTag(CAS)
        ecran.attendreTag(ReperesLocataires.FOYERS)
    }

    /** Le geste d'une carte : la relecture vide la liste, et le refus se dit quand même. */
    @Test
    fun unRefusQuiVideLaListeSeDit() {
        espaceCS(LocatairesSimules.REMPLACEMENT)
        residence.locataires.remplacante = "[]"
        ecran.toucherTag("$CAS.meme-foyer")
        ecran.attendreTexte(LocatairesSimules.REFUS)
        ecran.attendreDisparition(hasText("Deux locataires sur un même lot"))
    }

    /** Il y est encore, mais l'ancien ne rend plus rien : le refus se dit dans la feuille, et le conseil choisit à nouveau. */
    @Test
    fun unCasReluSeChoisitANouveau() {
        espaceCS(LocatairesSimules.REMPLACEMENT)
        residence.locataires.remplacante = LocatairesSimules.REMPLACEMENT.replace("[\"Logement 32 (lot 13)\", \"Cave (lot 46)\"]", "[]")
        ecran.toucherTag("$CAS.depart")
        ecran.amenerTag(ReperesMonLot.ENREGISTRER).assertIsEnabled()
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte(LocatairesSimules.REFUS)
        ecran.attendreDisparition(hasText("Dominique FICTIF") and isSelectable())
        ecran.amenerTag(ReperesMonLot.ENREGISTRER).assertIsNotEnabled()
        ecran.toucher(hasText("Alix EXEMPLE") and isSelectable())
        ecran.amenerTag(ReperesMonLot.ENREGISTRER).assertIsEnabled()
    }

    @Test
    fun uneInstallationPlusAncienneNEnDitRien() {
        espaceCS(LocatairesSimules.REMPLACEMENT, contrat = VERSION_CONTRAT_PLANCHER)
        ecran.amenerTag(ReperesEspaceCS.DEPARTS_SITE)
        ecran.attendreDisparition(hasText("Deux locataires sur un même lot"))
        assertEquals(emptyList<String>(), residence.recues.filter { "locataires" in it })
    }

    @Test
    fun enAnglais() {
        espaceCS(LocatairesSimules.REMPLACEMENT, langue = LangueDeLInterface.ANGLAIS)
        ecran.attendreTexte("Two tenants in the same unit")
        ecran.attendreTexte("Likely replacement")
        ecran.attendreTexte("moved in on 1 Mar 2022 ·\u00A0no account")
        ecran.attendreTexte("Same household")
    }

    private fun baux(contrat: String): ResidenceSimulee {
        val servie = ResidenceSimulee(bauxDuConseil = FixturesBauxCS.BAUX).apply {
            bauxSupprimes = FixturesHistorique.SUPPRIMES
            locataires.successifs = LocatairesSimules.SUCCESSIFS
        }
        serveur.serveur.dispatcher = repartiteur(repondre = servie::repondre)
        val service = ServiceBauxCSApi(session(contrat))
        ecran.setContent {
            ThemeCoproFirst {
                val avis = remember { AvisDuGeste() }
                AvisEphemere(avis, Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { OngletBauxCS(service, avis, actualisation = 0) }
                }
            }
        }
        ecran.toucherTexte("Archives (", substring = true)
        ecran.attendreTag(ReperesMonLot.BAUX_SUPPRIMES)
        return servie
    }

    @Test
    fun lesArchivesRangentLesLocatairesSuccessifs() {
        baux(servis)
        ecran.attendreTexte("👥 Locataires successifs, par lot (2)")
        ecran.toucherTag(ReperesLocataires.SUCCESSIFS)
        listOf(
            "Alix EXEMPLE ·\u00A0depuis le 01/12/2026", "Dominique FICTIF ·\u00A0du 01/03/2022 au 30/11/2026", "Sacha FICTIF ·\u00A0jusqu’au 15/02/2022",
            "Morgan FICTIF ·\u00A0parti, date inconnue", "Lucie ESSAI ·\u00A0en place",
        ).forEach(ecran::attendreTexte)
    }

    @Test
    fun lesArchivesSeTaisentSurUneInstallationPlusAncienne() {
        val servie = baux(VERSION_CONTRAT_PLANCHER)
        ecran.attendreDisparitionTag(ReperesLocataires.SUCCESSIFS)
        ecran.attendreQue("aucune lecture des locataires successifs", contexte = { servie.recues.joinToString("\n") }) {
            servie.recues.none { "locataires-successifs" in it }
        }
    }

    private companion object {
        val CAS = ReperesLocataires.cas("bail:41", "compte:62")
        val EN_ATTENTE = ReperesLocataires.cas("bail:41", "compte:501")
    }
}
