// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.charte.Palettes
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.miseenpage.REPERE_COLONNE
import fr.coprofirst.app.commun.onglets.toucherLOnglet
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.reponses.ReperesReponses
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.affaires.ReperesAffaires
import fr.coprofirst.app.fonctions.communaute.ReperesCommunaute
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.fonctions.residence.ReperesResidence
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.audience.AppareilAudience
import fr.coprofirst.app.session.audience.ServiceAudienceApi
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #823 : un envoi part, la tablette tourne ou le pliable se referme avant la réponse. La fiche qu'une liste
 * tient, la liste d'à côté et la page du carnet changent alors de place ; elles attendent la réponse :
 * une seule requête, et son issue se lit. Taille et pli IMPOSÉS au cadre, réponses retenues par l'essai.
 */
@RunWith(AndroidJUnit4::class)
class DispositionTenueInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private val envois: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val retenue = CountDownLatch(1)

    /** Les mesures d'audience reçues, puis celles dont la réponse, retenue elle aussi, est partie. */
    private val mesures: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val portee = CoroutineScope(Dispatchers.IO)
    private lateinit var session: SessionOuverte

    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur { methode, chemin, _ ->
            if (methode != "GET" && SUIVIS.any { it in chemin }) {
                envois += "$methode $chemin"
                retenue.await(20, TimeUnit.SECONDS)
            }
            if (chemin == "/api/telemetry/collect") {
                mesures += methode
                retenue.await(20, TimeUnit.SECONDS)
                mesures += "$methode rendue"
            }
            when ("$methode $chemin") {
                "GET /api/auth/me" -> 200 to FixturesProfil.MOI
                "GET /api/flux" -> 200 to ServeurDeTest.FIL_VIDE
                "GET /api/tickets" -> 200 to "[${UneAffaireServie.AFFAIRE.replace("\"archivee\": false", "\"archivee\": false, \"peut_archiver\": true")}]"
                "GET /api/tickets/referentiels" -> 200 to UneAffaireServie.REFERENTIELS
                "PATCH /api/tickets/7" -> 409 to """{"detail": "$REFUS"}"""
                "GET /api/annonces" -> 200 to "[$ANNONCE]"
                "POST /api/annonces/21/reponses" -> 201 to REPONSE
                "GET /api/reglement/acces" -> 200 to """{"acces": true}"""
                "GET /api/reglement" -> 200 to """{"disponible": true, "texte_disponible": true, "avertissement_question": ""}"""
                "POST /api/reglement/questions" -> 201 to QUESTION
                "GET /api/notifications", "GET /api/reglement/questions" -> 200 to "[]"
                else -> 404 to """{"detail": "Not Found"}"""
            }
        }
    }

    private val sortie = object : GestesDeSortie {
        override fun deconnecter() = Unit
        override fun oublierTout() = Unit
    }
    private val metriques = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics

    private var taille by mutableStateOf(PAYSAGE)
    private var bord by mutableStateOf(Alignment.TopStart)
    private var posture by mutableStateOf(Posture())

    private fun ouvrir() {
        session = serveur.session(residenceSimulee("https://residence.exemple.test", "Les Glycines"))
        ecran.setContent {
            CompositionLocalProvider(LocalPosture provides posture) {
                ThemeCoproFirst(Palettes.pour(null), sombre = false) {
                    Box(Modifier.wrapContentSize(bord, unbounded = true).requiredSize(taille)) {
                        EcranResidence(session, sortie, serveur.apparence())
                    }
                }
            }
        }
    }

    @After
    fun fermer() {
        retenue.countDown()
        portee.cancel()
        serveur.close()
    }

    private fun unSeulEnvoi() = assertEquals(envois.toString(), 1, envois.size)

    /** La liste d'à côté : « Archiver » est refusé une fois la tablette en portrait, sa fiche ouverte ; le refus se lit. */
    @Test
    fun leGesteDUneCarteQuandLaListeDoitQuitterLEcran() {
        ouvrir()
        ecran.toucherTag(ReperesNavigation.barre("mes-demandes"))
        bord = Alignment.TopEnd
        val carte = ReperesAffaires.carte("A-0007")
        ecran.toucherTag(carte)
        ecran.attendreDisparition(hasText("Aucune sélection"))
        ecran.onNodeWithTag(carte).performTouchInput { longClick() }
        ecran.toucherTag(ReperesAffaires.archiver("A-0007"))
        ecran.attendreQue("« Archiver » est parti") { envois.size == 1 }
        taille = PORTRAIT
        ecran.waitForIdle()
        retenue.countDown()
        ecran.attendreTexte(REFUS)
        unSeulEnvoi()
        // L'issue lue, l'écran prend la forme de la fenêtre : la fiche par-dessus sa liste.
        ecran.attendre(hasContentDescription("Retour"))
        ecran.attendreDisparitionTag(carte)
    }

    /** La fiche qu'une liste tient : la réponse à une annonce, partie de la feuille, pendant que la tablette passe en paysage. */
    @Test
    fun laReponseAUneAnnonceQuandLaFeuilleDevientColonne() {
        taille = PORTRAIT
        ouvrir()
        repondreALAnnonce()
        taille = PAYSAGE
        ecran.waitForIdle()
        ecran.amenerTag(ReperesReponses.ENVOYER).assertIsNotEnabled()
        retenue.countDown()
        ecran.attendreTexte("Réponse publiée")
        unSeulEnvoi()
        ecran.attendreTag(REPERE_COLONNE)
    }

    /** Le même, dans l'autre sens : de la colonne à la feuille. */
    @Test
    fun laReponseAUneAnnonceQuandLaColonneDevientFeuille() {
        ouvrir()
        repondreALAnnonce()
        taille = PORTRAIT
        ecran.waitForIdle()
        ecran.amenerTag(ReperesReponses.ENVOYER).assertIsNotEnabled()
        retenue.countDown()
        ecran.attendreTexte("Réponse publiée")
        unSeulEnvoi()
        ecran.attendreDisparitionTag(REPERE_COLONNE)
    }

    /** Personne ne l'a lancée, rien ne s'en lit : la mesure d'audience, sans réponse, ne retient pas l'écran. */
    @Test
    fun laMesureDAudienceNeRetientRien() {
        ouvrir()
        ouvrirLAnnonce()
        ecran.attendreTag(REPERE_COLONNE)
        portee.launch { runCatching { ServiceAudienceApi { AppareilAudience.TELEPHONE }.envoyer(listOf("/communaute"), session) } }
        ecran.attendreQue("la mesure est partie") { mesures.size == 1 }
        taille = PORTRAIT
        ecran.attendreDisparitionTag(REPERE_COLONNE)
        assertEquals("sa réponse est encore retenue", listOf("POST"), mesures.toList())
    }

    private fun ouvrirLAnnonce() {
        ecran.toucherTag(ReperesNavigation.barre("communaute"))
        bord = Alignment.TopEnd
        ecran.toucherLOnglet("annonces", page = "communaute")
        ecran.toucherTag(ReperesCommunaute.annonce(21))
    }

    private fun repondreALAnnonce() {
        ouvrirLAnnonce()
        ecran.amenerTag(ReperesReponses.SAISIE).performTextInput("Je suis preneur")
        ecran.toucherTag(ReperesReponses.ENVOYER)
        ecran.attendreQue("la réponse est partie") { envois.size == 1 }
    }

    /** Le carnet : une question au règlement, posée sur la page de droite, pendant que le pliable se met à plat. */
    @Test
    fun laQuestionAuReglementQuandLeCarnetSAplatit() {
        val largeur = minOf(400f, metriques.widthPixels / metriques.density)
        val gauche = (largeur * 0.3f * metriques.density).toInt()
        taille = DpSize(largeur.dp, 700.dp)
        posture = Posture.depuis(true, listOf(Pli(vertical = true, gauche = gauche, droite = gauche + 16, aPlat = false)))
        ouvrir()
        ecran.toucherTag(ReperesNavigation.carnet("residence"))
        ecran.toucherTag("residence.sommaire.onglet.reglement")
        ecran.amenerTag(ReperesResidence.QUESTION).performTextInput("Puis-je poser un store ?")
        ecran.toucherTag(ReperesResidence.POSER)
        ecran.attendreQue("la question est partie") { envois.size == 1 }
        posture = Posture.depuis(true, emptyList())
        ecran.waitForIdle()
        ecran.amenerTag(ReperesResidence.POSER).assertIsNotEnabled()
        retenue.countDown()
        ecran.amenerTag(ReperesResidence.question(7))
        unSeulEnvoi()
        ecran.attendreDisparitionTag(ReperesNavigation.carnet("residence"))
        ecran.attendreDisparitionTag("residence.sommaire.onglet.reglement")
    }

    private companion object {
        /** Les gestes dont l'essai retient la réponse. */
        val SUIVIS = listOf("/tickets/", "/annonces/", "/reglement/")

        /** Juste au-dessus du seuil de la fenêtre large, comme `ListeEtFicheInterfaceTest`. */
        val PAYSAGE = DpSize(640.dp, 600.dp)
        val PORTRAIT = DpSize(640.dp, 1000.dp)

        const val REFUS = "Ce dossier attend encore une réponse"

        /** Une annonce, sans réponse → `[AnnonceRead]`. */
        const val ANNONCE = """{"id": 21, "titre": "Vélo d'enfant", "description": "<p>Bon état.</p>", "type_annonce": "vente", "categorie": "divers",
            "statut": "en_cours", "auteur_id": 2, "cree_le": "2026-12-20T10:00:00Z", "perimetre_libelle": ""}"""

        /** La réponse créée → `[ReponseCommunauteCreeeRead]`. */
        const val REPONSE = """{"id": 1, "contenu": "Je suis preneur", "cree_le": "2026-12-20T11:00:00Z", "auteur_nom": "Camille EXEMPLE", "cible_id": 21}"""

        /** La question posée et sa réponse → `[QuestionReglementRead]`. */
        const val QUESTION = """{"id": 7, "texte_id": 1, "question": "Puis-je poser un store ?", "reponse": "<p>Oui.</p>",
            "reponse_sans_renvois": "<p>Oui.</p>", "renvois_sans_extrait": [], "verdict": "oui", "verdict_libelle": "Oui",
            "verdict_ton": "succes", "texte_en_vigueur": true, "cree_le": "2026-12-20T08:00:00", "extraits": []}"""
    }
}
