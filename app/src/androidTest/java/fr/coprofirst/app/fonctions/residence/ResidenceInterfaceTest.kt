// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.residence

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.annuaire.ReperesContact
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.miseenpage.EnFenetreLarge
import fr.coprofirst.app.commun.miseenpage.LocalPageDuCarnet
import fr.coprofirst.app.commun.miseenpage.TailleDeLEcran
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.fonctions.annuaire.AnnuaireSimule
import fr.coprofirst.app.fonctions.annuaire.EcranAnnuaire
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.navigation.fermerLaFiche
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Ma résidence et l'Annuaire à l'écran, comme l'iOS (`ResidenceUITests`), sur la résidence
 * simulée : les trois onglets, le syndic de la Fiche qui ouvre l'annuaire, l'avis d'une
 * question et ses fondements, une question posée. Les repères sont ceux de l'iOS.
 */
@RunWith(AndroidJUnit4::class)
class ResidenceInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimulee()

    private fun ouvrir(droits: DroitsOnglet = DroitsOnglet(proprioOuCS = true, cs = true), vise: OngletVise? = null) = ecran.setContent {
        ThemeCoproFirst { EcranMaResidence(residence, AnnuaireSimule(), droits, null, ongletVise = vise) }
    }

    private fun bandeau(rubrique: RubriqueFiche) = ReperesResidence.rubrique(rubrique)

    @Test
    fun lesTroisOngletsDeLaResidence() {
        ouvrir()
        ecran.attendreTexte("AA0-000-000") // la Fiche s'ouvre d'abord

        ecran.toucherTag("onglet.carnet")
        ecran.attendreTexte("1 visite attendue dont l'échéance est dépassée :")
        ecran.toucherTag(ReperesResidence.equipement("chaufferie"))
        ecran.attendreTexte("Révision annuelle de la chaudière")
        // Un contrat qui n'a pas commencé : « À venir » sous « Contrat », lu avec sa date (#220).
        ecran.attendre(hasContentDescription("À venir", substring = true))

        ecran.toucherTag("onglet.reglement")
        ecran.attendreTexte("Puis-je installer une climatisation sur mon balcon ?")
        ecran.amenerTag(ReperesResidence.POSER).assertIsNotEnabled() // question vide : rien à poser
    }

    /** #840 : la Fiche arrive pliée sous l'identité, chaque bandeau dit son compte, et n'en ouvrir un second replie le premier. */
    @Test
    fun laFicheSePlieEtNOuvreQuUneRubrique() {
        residence.enEchec = setOf(RubriqueFiche.Regles)
        ouvrir()
        ecran.attendreTexte("AA0-000-000")
        ecran.amenerTag(bandeau(RubriqueFiche.Plans)).assertTextContains("2")
        ecran.onNodeWithText(PLAN).assertDoesNotExist()
        // Une lecture ratée se lit sur le bandeau, jamais « 0 » ; déplié, il dit la raison.
        ecran.amenerTag(bandeau(RubriqueFiche.Regles)).assertTextContains("Chargement impossible").assert(!hasText("0"))
        ecran.toucherTag(bandeau(RubriqueFiche.Regles))
        ecran.attendreTexte("Le serveur ne répond pas.")

        ecran.toucherTag(bandeau(RubriqueFiche.Plans))
        ecran.attendreTexte(PLAN)
        ecran.attendreDisparition(hasText("Le serveur ne répond pas."))
        ecran.toucherTag(bandeau(RubriqueFiche.Diagnostics))
        ecran.attendreTexte("DTG — rapport final")
        ecran.attendreDisparition(hasText(PLAN))
        ecran.toucherTag(bandeau(RubriqueFiche.Diagnostics))
        ecran.attendreDisparition(hasText("DTG — rapport final"))
    }

    /** #840 : un lien vers un document déplie la rubrique qui le porte et l'amène à l'écran ; on peut ensuite la replier. */
    @Test
    fun unLienVersUnRapportOuvreSaRubrique() {
        ouvrir(vise = OngletVise("fiche", "diag-5"))
        ecran.attendreTexte("DTG — rapport final")
        ecran.onNodeWithText("DTG — rapport final").assertIsDisplayed()
        ecran.toucherTag(bandeau(RubriqueFiche.Diagnostics))
        ecran.attendreDisparition(hasText("DTG — rapport final"))
        ecran.toucherTag("onglet.carnet")
        ecran.toucherTag("onglet.fiche")
        ecran.attendreTexte("AA0-000-000")
        ecran.onNodeWithText("DTG — rapport final").assertDoesNotExist()
    }

    /** #840 : « Voir le règlement dans la Fiche » n'arrive pas sur des bandeaux pliés. */
    @Test
    fun leRenvoiAuReglementOuvreSaRubrique() {
        ouvrir()
        ecran.toucherTag("onglet.reglement")
        ecran.toucherTexte("Voir le règlement dans la Fiche")
        ecran.attendreTexte("Version consolidée.")
        ecran.onNodeWithTag(bandeau(RubriqueFiche.Reglement)).assertIsDisplayed()
    }

    /** #840 : plié, un équipement dit son dernier fait PASSÉ et ses visites attendues ; filtré, le seul affiché s'ouvre sans geste. */
    @Test
    fun leCarnetSePlieParEquipement() {
        ouvrir()
        ecran.toucherTag("onglet.carnet")
        ecran.amenerTag(ReperesResidence.equipement("chaufferie")).assertTextContains("Le plus récent : 28 oct. 2026").assertTextContains("3")
        ecran.amenerTag(ReperesResidence.equipement("ascenseur")).assertTextContains("⚠️ 1 visite attendue")
        ecran.onNodeWithText(REVISION).assertDoesNotExist()
        ecran.toucherTag(ReperesResidence.equipement("chaufferie"))
        ecran.attendreTexte(REVISION)
        ecran.toucherTag(ReperesResidence.equipement(""))
        ecran.attendreTexte("Remplacement d'un luminaire du hall")
        ecran.attendreDisparition(hasText(REVISION))

        ecran.toucherTag(ReperesResidence.PERIMETRE)
        ecran.toucherTexte("Bâtiment A")
        ecran.attendreDisparitionTag(ReperesResidence.equipement("chaufferie"))
        ecran.attendreTexte("Contrat d'entretien de l'ascenseur")
    }

    /**
     * #69, comme `ListeEtFicheUITests` de l'iOS (coprofirst-ios#279) : en fenêtre large, le syndic
     * et l'avis d'une question s'ouvrent À CÔTÉ de la page, à plat (sans « OK »), et la rangée qui
     * les ouvre se souligne ; l'un remplace l'autre ; le geste « retour » referme la fiche.
     */
    @Test
    fun enFenetreLargeLeSyndicEtLAvisSOuvrentACoteDeLaPage() {
        ecran.setContent { ThemeCoproFirst { EnFenetreLarge { EcranMaResidence(residence, AnnuaireSimule(), DroitsOnglet(proprioOuCS = true, cs = true), null) } } }
        ecran.attendreTexte("Aucune sélection")
        ecran.toucherTag(ReperesResidence.SYNDIC)
        ecran.attendreTexte("Gestionnaire de copropriété")
        ecran.onNodeWithTag(ReperesResidence.SYNDIC).assertIsSelected()
        ecran.attendreTexte("AA0-000-000") // la page reste, à gauche
        ecran.onAllNodes(hasTestTag(ReperesResidence.FERMER)).fetchSemanticsNodes().let { assertEquals("ni « OK » ni voile", 0, it.size) }

        ecran.toucherTag("onglet.reglement")
        ecran.attendreTag(ReperesResidence.question(ResidenceSimulee.QUESTION.id))
        ecran.toucherTag(ReperesResidence.question(ResidenceSimulee.QUESTION.id))
        ecran.attendreDisparition(hasText("Gestionnaire de copropriété"))
        ecran.onNodeWithTag(ReperesResidence.question(ResidenceSimulee.QUESTION.id)).assertIsSelected()

        ecran.fermerLaFiche()
        ecran.attendreTexte("Aucune sélection")
    }

    /**
     * #287, comme `CarnetUITests.testLesDocumentsDeLaResidenceEnDoublePage` de l'iOS : dans le carnet
     * du pliable, le sommaire à gauche, la page choisie en face — la première d'office, jamais
     * « Aucune sélection » ; pas d'onglets ; ce que la page ouvre s'empile au-dessus d'elle, et la
     * page revient quand on le referme ; « Voir le règlement dans la Fiche » ouvre sa rubrique.
     */
    @Test
    fun dansLeCarnetLeSommaireEtSaPageEnDoublePage() {
        val page = mutableStateOf<String?>(null)
        ecran.setContent {
            ThemeCoproFirst {
                // Le cadre tient dans l'écran : la page de droite se TOUCHE (320 dp de large en CI).
                EnFenetreLarge(TailleDeLEcran.ecran()) {
                    CompositionLocalProvider(LocalPageDuCarnet provides page) {
                        EcranMaResidence(residence, AnnuaireSimule(), DroitsOnglet(proprioOuCS = true, cs = true), null)
                    }
                }
            }
        }
        ecran.attendreTag("residence.sommaire.rubrique.identite")
        ecran.attendreTexte("AA0-000-000") // la Fiche, en face
        ecran.onNodeWithTag("residence.sommaire.rubrique.identite").assertIsSelected()
        ecran.attendreDisparition(hasText("Aucune sélection"))
        ecran.attendreDisparition(hasTestTag("onglet.carnet"))

        ecran.toucherTag(ReperesResidence.SYNDIC)
        ecran.attendreTexte("Gestionnaire de copropriété") // au-dessus de la page
        ecran.fermerLaFiche()
        ecran.attendreTexte("AA0-000-000")

        // En face du sommaire, une rubrique ne se plie pas : il en montre déjà une à la fois (#840).
        ecran.toucherTag("residence.sommaire.rubrique.plans")
        ecran.attendreTexte(PLAN)
        ecran.onNodeWithTag(bandeau(RubriqueFiche.Plans)).assertDoesNotExist()

        ecran.toucherTag("residence.sommaire.onglet.carnet")
        ecran.toucherTag(ReperesResidence.equipement("chaufferie"))
        ecran.attendreTexte(REVISION)
        ecran.onNodeWithTag("residence.sommaire.onglet.carnet").assertIsSelected()
        assertEquals("onglet.carnet", page.value)

        ecran.toucherTag("residence.sommaire.onglet.reglement")
        ecran.attendreTexte("Puis-je installer une climatisation sur mon balcon ?")
        ecran.attendreTag("residence.sommaire.rubrique.plans") // le sommaire reste
    }

    @Test
    fun leSyndicDeLaFicheOuvreLAnnuaire() {
        ouvrir()
        ecran.toucherTag(ReperesResidence.SYNDIC)
        ecran.attendreTexte("Gestionnaire de copropriété")
        assertTrue(
            "le numéro du gestionnaire s'appelle d'un toucher",
            ecran.onAllNodes(hasTestTag(ReperesContact.APPELER).and(hasText("01 99 00 00 61"))).fetchSemanticsNodes().isNotEmpty(),
        )
        ecran.toucherTag(ReperesResidence.FERMER)
        ecran.attendreTexte("AA0-000-000")
    }

    @Test
    fun unFondementOuvreSaSectionEtMontreLExtrait() {
        ouvrir()
        ecran.toucherTag("onglet.reglement")
        ecran.toucherTag(ReperesResidence.question(1))
        ecran.attendreTag(ReperesResidence.FONDEMENTS)
        ecran.attendreTexte("Renvoi sans extrait")
        assertTrue("sections pliées", ecran.onAllNodes(hasTestTag(ReperesResidence.extrait("AG1"))).fetchSemanticsNodes().isEmpty())
        ecran.toucherTag(ReperesResidence.fondement("AG1"))
        ecran.attendreTag(ReperesResidence.extrait("AG1"))
        ecran.attendreTexte("Résolution 12")
    }

    /** #732 : la phrase servie se lit sous le champ, telle quelle ; vide, rien ne s'affiche. */
    @Test
    fun laPhraseServieSeLitSousLeChampDeLaQuestion() {
        val phrase = "Phrase du serveur, dans la langue du compte."
        val servie = mutableStateOf<String?>(phrase)
        ecran.setContent {
            ThemeCoproFirst {
                key(servie.value) {
                    EcranMaResidence(ResidenceSimulee(avertissement = servie.value), AnnuaireSimule(), DroitsOnglet(proprioOuCS = true, cs = false), null)
                }
            }
        }
        ecran.toucherTag("onglet.reglement")
        ecran.attendreTexte(phrase)
        // Les positions, pas les cadres : un cadre se rogne au bord de l'écran.
        val champ = ecran.amenerTag(ReperesResidence.QUESTION).fetchSemanticsNode()
        val dite = ecran.onNodeWithText(phrase).fetchSemanticsNode()
        assertTrue("sous le champ", dite.positionInRoot.y >= champ.positionInRoot.y + champ.size.height)

        ecran.runOnIdle { servie.value = null }
        ecran.toucherTag("onglet.reglement")
        ecran.amenerTag(ReperesResidence.QUESTION)
        ecran.onNodeWithText(phrase).assertDoesNotExist()
    }

    @Test
    fun uneQuestionPoseePasseEnTete() {
        ouvrir()
        ecran.toucherTag("onglet.reglement")
        ecran.amenerTag(ReperesResidence.QUESTION).performTextInput("Puis-je fermer mon balcon ?")
        ecran.amenerTag(ReperesResidence.POSER).assertIsEnabled().toucher()
        ecran.attendreTag(ReperesResidence.question(99))
        assertEquals(listOf("Puis-je fermer mon balcon ?"), residence.posees)
    }

    /** #324 : une question que l'assistant refuse : la phrase du serveur se dit, la question reste à reposer. */
    @Test
    fun uneQuestionRefuseeDitLaPhraseDuServeur() {
        ouvrir()
        ecran.toucherTag("onglet.reglement")
        ecran.amenerTag(ReperesResidence.QUESTION).performTextInput("Une question de refus ?")
        ecran.amenerTag(ReperesResidence.POSER).assertIsEnabled().toucher()
        ecran.attendreTexte("L'assistant est momentanément indisponible.")
        ecran.amenerTag(ReperesResidence.POSER).assertIsEnabled()
        assertTrue("aucune question ajoutée", ecran.onAllNodes(hasTestTag(ReperesResidence.question(99))).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun leLocataireNeVoitQueLaFiche() {
        ouvrir(DroitsOnglet(locataire = true))
        ecran.attendreTexte("AA0-000-000")
        assertTrue("une seule page : pas de barre", ecran.onAllNodes(hasTestTag("onglet.fiche")).fetchSemanticsNodes().isEmpty())
        assertTrue("ni les comptes-rendus d'AG", ecran.onAllNodes(hasText("Comptes-rendus", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun lAnnuaireGroupeLeConseilParBatiment() {
        ecran.setContent { ThemeCoproFirst { EcranAnnuaire(AnnuaireSimule(), null) } }
        ecran.attendreTexte("Voté en AG 2026 - 12 juin 2026")
        ecran.attendreTexte("BÂTIMENT A")
        ecran.attendreTexte("SANS BÂTIMENT")
        ecran.attendreTexte("Président du Conseil Syndical")
    }

    private companion object {
        const val PLAN = "Plan de masse de la résidence"
        const val REVISION = "Révision annuelle de la chaudière"
    }
}
