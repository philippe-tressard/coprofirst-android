// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.fil

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDescription
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.detail.sondage.ReperesSondage
import fr.coprofirst.app.commun.fil.TextesFil
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherDescription
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.NavigationEntree
import fr.coprofirst.app.entree.entrerDansLaResidence
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.fermerLaFiche
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Le fil à l'écran, contre un serveur local : la connexion, puis la première page de la
 * résidence — ses cartes, comme les tests d'interface de l'iOS (`FilUITests` : repères
 * `fil.<type>:<id>`, `resume`). Tout est inventé : aucune personne.
 */
@RunWith(AndroidJUnit4::class)
class FilInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()

    /** Le fil lu à midi à Paris (#461) : ses cartes, d'une minute plus tôt, sont d'aujourd'hui à toute heure. */
    @Before
    fun ouvrir() = ecran.ouvrirLeFil(serveur, aParis(LocalDate.now(FormatsDuSite.PARIS), LocalTime.NOON))

    @After
    fun fermer() = serveur.close()

    /** Les cartes du jour, sous leur en-tête ; l'affaire s'ouvre par la porte (sa fiche, #16), le résumé aussi. */
    @Test
    fun leFilMontreSesCartes() {
        ecran.attendreTag("fil.ticket_ouvert:41")
        ecran.onNodeWithTag("fil.ticket_ouvert:41").assertIsDisplayed().assertHasClickAction()
        ecran.attendreTexte("AUJOURD'HUI")
        ecran.attendreDescription("Urgent, Fuite d'eau au plafond du parking")
        ecran.attendreDescription("Lieu : Parking")
        ecran.attendreDescription("Niveau -1, place 12.")
        ecran.amenerTag("fil.point_conseil:2").assertIsDisplayed().assertHasClickAction()
    }

    /** #647 : une affaire de catégorie Bug s'efface — classée « Bug » (la rubrique d'origine reste au lecteur d'écran). */
    @Test
    fun unBugS_EfaceAuFil() {
        ecran.attendreTag("fil.ticket_mis_a_jour:44")
        ecran.onNodeWithTag("fil.ticket_mis_a_jour:44").assertIsDisplayed().assertHasClickAction()
        ecran.attendreDescription("Bug, Porte du hall qui grince, Dossier mis à jour")
    }

    /** Un élément sans écran natif s'ouvre sur son résumé, avec « Voir sur le site ». */
    @Test
    fun leResumeSOuvreDUnToucher() {
        ecran.amenerTag("fil.point_conseil:2")
        ecran.toucherTag("fil.point_conseil:2")
        ecran.attendreTag(REPERE_RESUME)
        ecran.attendreTexte("Ordre du jour : ascenseur, ravalement.")
        ecran.attendreTexte("Voir sur le site")
    }

    /**
     * Une carte sondage ouvre la fiche du sondage, comme l'iOS (`SondageView`) — poussée au téléphone,
     * dans sa colonne sur la tablette (#69) ; le retour la ferme.
     */
    @Test
    fun leSondageSOuvreSurSaFiche() {
        ecran.amenerTag("fil.sondage_ouvert:3")
        serveur.fixes["/api/sondages/3"] = SONDAGE
        serveur.repondre(404) // GET /auth/me, lu avec la fiche : sans compte, « Signaler » partout
        ecran.onNodeWithTag("fil.sondage_ouvert:3").assertHasClickAction().toucher()
        ecran.attendreTag(ReperesSondage.QUESTION)
        ecran.attendreTexte("Samedi 6 juin")
        ecran.attendreTexte("Sondage") // le titre de la barre du haut
        ecran.fermerLaFiche()
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasTestTag(ReperesSondage.QUESTION)).fetchSemanticsNodes().isEmpty() }
    }

    /** #835 : un dossier par ce que le serveur en dit, une autre carte par ce qu'elle montre ; rien trouvé se dit, la croix rend le fil. */
    @Test
    fun laRechercheDuFilDitOuLeMotEstTrouve() {
        serveur.fixes["/api/tickets/recherche"] = TROUVES
        ecran.amenerTag(REPERE_RECHERCHE_DU_FIL).performTextInput("ascenseur")
        ecran.attendreTexte("2 éléments trouvés")
        ecran.attendreDisparitionTag("fil.ticket_ouvert:41")
        ecran.amenerTag("fil.ticket_mis_a_jour:44")
        ecran.attendreDescription("Trouvé dans une suite, Suite du 12 nov. 2026${Separateur.point}Conseil syndical, L'ascenseur frotte aussi")
        ecran.amenerTag("fil.point_conseil:2")
        serveur.fixes["/api/tickets/recherche"] = "[]"
        ecran.amenerTag(REPERE_RECHERCHE_DU_FIL).performTextReplacement("girafe")
        ecran.attendreTexte("Rien pour « girafe »")
        ecran.toucherDescription("Effacer la recherche")
        ecran.amenerTag("fil.ticket_ouvert:41")
    }

    /** #850 : sans date, l'endroit et l'auteur, jamais « Suite du — ». */
    @Test
    fun uneCorrespondanceSansDateNeDitPasDeDate() {
        serveur.fixes["/api/tickets/recherche"] = TROUVES.replace("\"2026-11-12T09:00:00Z\"", "null")
        ecran.amenerTag(REPERE_RECHERCHE_DU_FIL).performTextInput("ascenseur")
        ecran.attendreTexte("2 éléments trouvés")
        ecran.amenerTag("fil.ticket_mis_a_jour:44")
        ecran.attendreDescription("Trouvé dans une suite, Conseil syndical, L'ascenseur frotte aussi")
    }

    /** Un refus du serveur laisse le fil entier et le dit : jamais « rien trouvé ». */
    @Test
    fun uneRechercheRefuseeLaisseLeFilEntier() {
        ecran.amenerTag(REPERE_RECHERCHE_DU_FIL).performTextInput("ascenseur")
        serveur.repondre(503)
        ecran.attendreTexte("La recherche n'a pas abouti")
        ecran.amenerTag("fil.ticket_ouvert:41")
        serveur.fixes["/api/tickets/recherche"] = TROUVES
        ecran.amenerTag(REPERE_RECHERCHE_DU_FIL)
        ecran.toucherTexte("Réessayer")
        ecran.attendreTexte("2 éléments trouvés")
    }

    internal companion object {
        /** GET /tickets/recherche?q=ascenseur : une suite du dossier 44, que sa carte ne montre pas. */
        const val TROUVES = """[{"ticket_id": 44, "ou": "suite", "date": "2026-11-12T09:00:00Z", "auteur": "Conseil syndical",
            "extrait": [{"texte": "L'", "surligne": false}, {"texte": "ascenseur", "surligne": true}, {"texte": " frotte aussi", "surligne": false}]}]"""
        const val DELAI_MS = 10_000L

        /** GET /sondages/3 à la forme du schéma (`SondageDetail`). */
        const val SONDAGE = """{"id": 3, "question": "Quel jour pour la fête des voisins ?", "cloture": false,
            "cree_le": "2026-11-08T09:00:00", "resultats_publics": true, "resultats_visibles": true,
            "options": [{"id": 1, "libelle": "Samedi 6 juin", "ordre": 0, "nb_votes": 14, "part": 100}], "commentaires": []}"""

        /** L'instant de ce `jour` à cette `heure`, à Paris. */
        fun aParis(jour: LocalDate, heure: LocalTime): Instant = jour.atTime(heure).atZone(FormatsDuSite.PARIS).toInstant()

        /** GET /flux à la forme du schéma (`FluxResponse`), ses cartes une et deux minutes avant `maintenant`. */
        fun fil(maintenant: Instant): String {
            val tot = maintenant.minusSeconds(60)
            val plusTot = maintenant.minusSeconds(120)
            return """{"delai_recent_jours": 7, "items": [
                {"type": "ticket_ouvert", "id": "41", "date": "$tot", "titre": "Fuite d'eau au plafond du parking",
                 "detail": "<p>Niveau -1, place 12.</p>", "badges": ["urgent"], "registre": "urgent", "lien": "/tickets/41",
                 "meta": {"ticket_id": 41, "affaire": {"natures": ["activite"], "perimetre_libelle": "Parking"}}},
                {"type": "ticket_mis_a_jour", "id": "44", "date": "$tot", "titre": "Porte du hall qui grince", "lien": "/tickets/44",
                 "meta": {"ticket_id": 44, "affaire": {"natures": ["activite"], "discret": true}}},
                {"type": "point_conseil", "id": "2", "date": "$plusTot", "titre": "Point avec le syndic",
                 "detail": "<p>Ordre du jour : ascenseur, ravalement.</p>", "lien": "/points-conseil", "meta": {}},
                {"type": "sondage_ouvert", "id": "3", "date": "$plusTot", "titre": "Quel jour pour la fête des voisins ?",
                 "lien": "/sondages/3", "meta": {"sondage_id": 3}}
            ]}"""
        }
    }
}

/**
 * La résidence ouverte sur son fil, l'horloge du fil figée à `maintenant` (#461) — le fil simulé
 * daté d'elle : « Aujourd'hui » ne dépend plus de l'heure de l'émulateur.
 */
internal fun ComposeContentTestRule.ouvrirLeFil(serveur: ServeurDeTest, maintenant: Instant) {
    serveur.flux = FilInterfaceTest.fil(maintenant)
    setContent {
        CompositionLocalProvider(LocalHorlogeDuFil provides { maintenant }) { NavigationEntree(serveur.apparence(), serveur.parcours()) }
    }
    serveur.residence("Les Glycines")
    entrerDansLaResidence("residence.example.com", "Les Glycines") {
        serveur.repondre(200) // POST /auth/login
        serveur.repondre(404) // GET /auth/me, lu à la connexion (#391)
        serveur.repondre(404) // GET /auth/me relu par la résidence : sans profil, la barre reste celle de tous
    }
}
