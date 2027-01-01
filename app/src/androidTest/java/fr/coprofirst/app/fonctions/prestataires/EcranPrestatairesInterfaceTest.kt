// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.prestataires

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.R
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.ChaineGardee
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.attendreDescription
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.attendreTexteOuDescription
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.profil.AccesSimules
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.PagesParDefaut
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * « Prestataires » (#19) à l'écran, comme l'iOS (`PrestatairesUITests`) : les trois onglets
 * s'ouvrent, la recherche filtre, une fiche et un contrat se déplient — contre les réponses
 * simulées, servies en HTTPS à l'app par son vrai client. Repères : ceux de l'iOS.
 */
@RunWith(AndroidJUnit4::class)
class EcranPrestatairesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val simules = PrestatairesSimules()

    /** Posée, elle retient chaque requête de la méthode [methodeRetenue] jusqu'à ce qu'on la libère (#488). */
    @Volatile
    private var retenue: CountDownLatch? = null

    @Volatile
    private var methodeRetenue = "GET"

    /** Des réponses qui remplacent celles du simulateur (« GET /api/chemin » → code et corps), #488. */
    private val remplacees = ConcurrentHashMap<String, Pair<Int, String>>()
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.method == methodeRetenue) retenue?.await(DELAI_MS, TimeUnit.MILLISECONDS)
                val chemin = request.url.encodedPath + (request.url.encodedQuery?.let { "?$it" } ?: "")
                val reponse = simules.repondre(request.method, chemin, request.body?.utf8().orEmpty())
                val (code, corps) = remplacees["${request.method} $chemin"] ?: reponse
                return reponseJson(code, corps)
            }
        }
    }
    private val conseil = DroitsOnglet.depuis(listOf("conseil_syndical"), null, "copropriétaire_résident", estModerateur = true, accesMenu = AccesSimules.CONSEIL)

    @Before
    fun ouvrir() {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines"))
        val contexte = ContexteDeMenu(
            page = PagesParDefaut.toutes.first { it.id == "prestataires" },
            session = session,
            droits = conseil,
            sortie = object : GestesDeSortie {
                override fun deconnecter() = Unit
                override fun oublierTout() = Unit
            },
            apparence = Apparence(object : ChaineGardee {
                override fun lire(): String? = null
                override fun ecrire(valeur: String) = Unit
            }),
            barre = BarreDuHaut(),
        )
        this.contexte = contexte
        this.session = session
    }

    private lateinit var contexte: ContexteDeMenu
    private lateinit var session: SessionOuverte

    /** L'écran, en clair ou en sombre, au texte normal ou très grand (`echelle`). */
    private fun afficher(sombre: Boolean = false, echelle: Float = 1f) {
        ecran.setContent {
            val densite = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(densite.density, fontScale = echelle)) {
                ThemeCoproFirst(sombre = sombre) { EcranPrestataires(contexte, ServicePrestatairesApi(session)) }
            }
        }
    }

    @After
    fun fermer() = serveur.close()

    @Test
    fun lesTroisOngletsSOuvrent() {
        afficher()
        ecran.attendreTag(ReperesPrestataires.prestataire(1))
        ecran.toucherTag(ReperesPrestataires.prestataire(1))
        ecran.attendreTexteOuDescription("📮 12 rue de l'Exemple")

        ecran.onNodeWithTag(ReperesPrestataires.RECHERCHE).performTextInput("incendie controles")
        ecran.attendreTag(ReperesPrestataires.prestataire(2))
        ecran.attendreDisparitionTag(ReperesPrestataires.prestataire(1))

        ecran.toucherTag("onglet.contrats")
        ecran.toucherTag(ReperesPrestataires.contrat(1))
        ecran.attendreTexteOuDescription("Le contrat".uppercase())
        ecran.attendreTexteOuDescription("↺ Mensuel")
        ecran.attendreTexteOuDescription("contrat-ascenseurs")
        // 🔁 Le remplacement servi, sur les deux cartes.
        ecran.attendreTag(ReperesPrestataires.remplacement(2, 0))
        ecran.attendreTexteOuDescription("🔁 Remplacé par Protection Incendie Exemple")
        ecran.attendreTexteOuDescription("🔁 Remplace Contrôles Sécurité Exemple (résilié au 30/11/2026)")

        ecran.toucherTag("onglet.consommations")
        // « 47 047 » : l'espace insécable de `FormatsDuSite.nombre`.
        ecran.attendreTexteOuDescription("Index 47")
        ecran.attendreTexteOuDescription("🔧 Eaux de la Ville")
    }

    /**
     * #577 : la capsule « 📄 N » dit `nb_documents` servi (au plancher depuis v3.153.2, #471), et les
     * documents d'un contrat ne se lisent qu'à son dépliage — plus une requête par carte à l'ouverture.
     */
    @Test
    fun lesDocumentsDUnContratSeLisentAuDepliage() {
        afficher()
        ecran.toucherTag("onglet.contrats")
        ecran.attendreTexteOuDescription("📄 1")
        val lectures = { synchronized(simules) { simules.recues.filter { it.startsWith("GET /api/documents?") } } }
        assertFalse("aucune lecture par contrat à l'ouverture : ${lectures()}", lectures().isNotEmpty())
        ecran.toucherTag(ReperesPrestataires.contrat(1))
        ecran.attendreTexteOuDescription("contrat-ascenseurs")
        assertEquals(listOf("GET /api/documents?contrat_id=1"), lectures())
    }

    /** #828 : le document d'un contrat en tête d'une longue liste ne vient pas : on le lit là où l'on est, pas sous la dernière carte. */
    @Test
    fun unDocumentDeContratEnEchecSeLitSurPlace() {
        remplacees["GET /api/prestataires/contrats"] = 200 to allongee(FixturesPrestataires.CONTRATS)
        remplacees["GET /api/documents/41/t%C3%A9l%C3%A9charger"] = 503 to "{}"
        afficher()
        ecran.toucherTag("onglet.contrats")
        ecran.toucherTag(ReperesPrestataires.contrat(1))
        echecLuSurPlace(hasContentDescription("contrat-ascenseurs", substring = true))
    }

    /** #828, la photo d'un relevé : de même. */
    @Test
    fun unePhotoDeReleveEnEchecSeLitSurPlace() {
        val photo = "/uploads/releves/exemple.jpg"
        remplacees["GET /api/prestataires/releves?type_compteur=eau_froide"] =
            200 to allongee(FixturesPrestataires.RELEVES_EAU_FROIDE, "photo_url" to JsonPrimitive(photo))
        remplacees["GET $photo"] = 503 to "{}"
        afficher()
        ecran.toucherTag("onglet.consommations")
        val action = texte(R.string.prestataires_photo_releve)
        echecLuSurPlace(SemanticsMatcher("ouvre « $action »") { it.config.getOrNull(SemanticsActions.OnClick)?.label == action })
    }

    private fun texte(cle: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(cle)

    /** La liste servie, plus trente copies de sa dernière ligne ; [enTete] s'ajoute à la première. */
    private fun allongee(servie: String, vararg enTete: Pair<String, JsonElement>): String {
        val lignes = Json.parseToJsonElement(servie).jsonArray.map { it.jsonObject }
        val copies = (100..130).map { JsonObject(lignes.last() + ("id" to JsonPrimitive(it))) }
        return JsonArray(listOf(JsonObject(lignes.first() + enTete)) + lignes.drop(1) + copies).toString()
    }

    /** Touche [piece], qui ne vient pas : la phrase se lit à l'écran, la pièce toujours sous les yeux ; et le même échec se redit. */
    private fun echecLuSurPlace(piece: SemanticsMatcher) {
        // Le corps du refus d'un fichier ne se lit pas (`FichierProtege`) : la phrase est celle du statut.
        val phrase = texte(ErreurService.Inattendue.phraseRes)
        ecran.toucher(piece)
        ecran.attendreTexte(phrase)
        ecran.onNodeWithText(phrase).assertIsDisplayed()
        ecran.onNode(piece).assertIsDisplayed()
        ecran.attendreDisparition(hasText(phrase))
        ecran.toucher(piece)
        ecran.attendreTexte(phrase)
    }

    /** Le récapitulatif servi : l'exercice le plus récent ouvert, un badge qui déplie l'avis. */
    /** #229 : la moyenne SERVIE, dite par l'état du site — « Excellent · 4,33/5 », lue en clair. */
    @Test
    fun laMoyenneDesAvisSeDitParLEtatDuSite() {
        afficher()
        ecran.attendreTag(ReperesPrestataires.moyenne(1))
        ecran.onNodeWithTag(ReperesPrestataires.moyenne(1)).assertContentDescriptionEquals("Excellent, 4,33 sur 5, 3 avis")
    }

    @Test
    fun lesAvisDUnPrestataireSeDeplient() {
        afficher()
        ecran.toucherTag(ReperesPrestataires.prestataire(1))
        ecran.attendreTag(ReperesAvis.exercice(2026))
        ecran.attendreTexteOuDescription("Avis du conseil syndical (3)".uppercase())
        ecran.attendreTexteOuDescription("non notée")
        ecran.toucherTag(ReperesAvis.avis(11))
        ecran.attendreTag(ReperesAvis.detail(11))
        // En français, le commentaire tel qu'enregistré (#483 : seul l'anglais le réécrit).
        ecran.attendreTexteOuDescription("Points forts : délai respecté, travail soigné. Points faibles : retard.\nDeux relances")
        // L'exercice 2025 est replié : son avis ne se voit pas.
        ecran.attendreDisparitionTag(ReperesAvis.avis(9))
        ecran.toucherTag(ReperesAvis.exercice(2025))
        ecran.attendreTag(ReperesAvis.avis(9))
    }

    /**
     * #483 : en anglais, la phrase générée se lit traduite (`commentaireLu` du site), le texte
     * libre tel qu'écrit ; un sosie au motif inconnu reste tel qu'écrit. Seule la langue de
     * l'interface (`LangueDeLInterface`) change : les ressources restent celles de l'exécuteur.
     */
    @Test
    fun lesAvisSeLisentDansLaLangueDuLecteur() {
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        try {
            afficher()
            ecran.toucherTag(ReperesPrestataires.prestataire(1))
            ecran.toucherTag(ReperesAvis.avis(11))
            ecran.attendreTexteOuDescription("Strengths: on time, high-quality workmanship. Weaknesses: late.\nDeux relances avant le passage.")
            ecran.toucherTag(ReperesAvis.exercice(2025))
            ecran.toucherTag(ReperesAvis.avis(9))
            ecran.attendreTexteOuDescription("Points faibles : retard, bruit.\nÀ revoir.")
        } finally {
            LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        }
    }

    @Test
    fun lesArchivesSeDeplient() {
        afficher()
        ecran.attendreTag(ReperesPrestataires.ARCHIVES)
        ecran.toucherTag(ReperesPrestataires.ARCHIVES)
        ecran.attendreTag(ReperesPrestataires.prestataire(9))
    }

    /**
     * ⭐ Noter, en sombre (#209) : l'affaire trouvée par la recherche détaillée, où le
     * prestataire n'intervient pas encore — sa confirmation, puis les refus du site un à un.
     */
    @Test
    fun noterUneAffaireOuIlNIntervientPas() {
        afficher(sombre = true)
        ecran.toucherTag(ReperesPrestataires.prestataire(1))
        ecran.toucherTag(ReperesSaisieAvis.noter(1))
        ecran.attendreTexte("Sans dossier, l’avis porte sur le prestataire en général.")
        ecran.onNodeWithTag(ReperesSaisieAvis.RECHERCHE).performTextInput("toiture")
        ecran.toucherTag(ReperesSaisieAvis.affaire(52))
        ecran.attendreTag(ReperesSaisieAvis.RETENUE)
        ecran.attendreTexte("Choisissez l'état : Mauvais, Neutre ou Excellent")
        ecran.toucherTag(ReperesSaisieAvis.etat("mauvais"))
        ecran.attendreTexte("Un avis « Mauvais » doit être justifié par un commentaire")
        ecran.onNodeWithTag(ReperesSaisieAvis.LIBRE).performTextInput("Fuite non réparée")
        ecran.attendreTexte("Confirmez l'ajout de Ascenseurs du Parc (fictif) au dossier choisi")
        ecran.toucherTag(ReperesSaisieAvis.CONFIRMER_AJOUT)
        ecran.attendreDisparitionTag(ReperesSaisieAvis.REFUS)
        ecran.toucherTag(ReperesSaisieAvis.ENREGISTRER)
        ecran.attendreTexte("Notation enregistrée")
        val envoye = simules.corps.getValue("POST /prestataires/notations")
        assertTrue(envoye, envoye.contains("\"ticket_id\":52") && envoye.contains("\"confirmer_ajout\":true"))
        // Un avis d'un autre membre : le conseil peut le retirer, pas le corriger (droit servi).
        ecran.toucherTag(ReperesAvis.avis(11))
        ecran.attendreTag(ReperesSaisieAvis.retirer(11))
        ecran.attendreDisparitionTag(ReperesSaisieAvis.modifier(11))
    }

    /**
     * #229 : les motifs cochés composent la phrase du site, montrée avant l'envoi — et une case
     * suffit à justifier « Mauvais ». Ce qui part est la phrase, telle que le site l'écrit.
     */
    @Test
    fun lesMotifsCochesComposentLeCommentaire() {
        afficher()
        ecran.toucherTag(ReperesPrestataires.prestataire(1))
        ecran.toucherTag(ReperesSaisieAvis.noter(1))
        ecran.attendreTexte("Rien de coché pour l’instant.")
        ecran.toucherTag(ReperesSaisieAvis.etat("mauvais"))
        ecran.attendreTexte("Un avis « Mauvais » doit être justifié par un commentaire")
        ecran.toucherTag(ReperesSaisieAvis.faible(0))
        ecran.attendreTexte("Points faibles : retard.")
        ecran.attendreDisparitionTag(ReperesSaisieAvis.REFUS)
        ecran.toucherTag(ReperesSaisieAvis.ENREGISTRER)
        ecran.attendreTexte("Notation enregistrée")
        val envoye = simules.corps.getValue("POST /prestataires/notations")
        assertTrue(envoye, envoye.contains("\"commentaire\":\"Points faibles : retard.\""))
    }

    /**
     * #521 (coprofirst#3334, point 3) : en anglais, l'aperçu de la phrase se lit traduit, comme la
     * relecture de l'historique ; ce qui part reste la phrase française. Seule la langue de
     * l'interface change : les ressources restent celles de l'exécuteur.
     */
    @Test
    fun enAnglaisLApercuSeLitTraduitEtLEnvoiResteFrancais() {
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        try {
            afficher()
            ecran.toucherTag(ReperesPrestataires.prestataire(1))
            ecran.toucherTag(ReperesSaisieAvis.noter(1))
            ecran.toucherTag(ReperesSaisieAvis.etat("mauvais"))
            ecran.toucherTag(ReperesSaisieAvis.faible(0))
            ecran.attendreTexte("Weaknesses: late.")
            ecran.toucherTag(ReperesSaisieAvis.ENREGISTRER)
            ecran.attendreTexte("Notation enregistrée")   // les ressources de l'exécuteur, en français
            val envoye = simules.corps.getValue("POST /prestataires/notations")
            assertTrue(envoye, envoye.contains("\"commentaire\":\"Points faibles : retard.\""))
        } finally {
            LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        }
    }

    /** Corriger puis retirer son avis, en très grand texte : seul ce qui change part. */
    @Test
    fun corrigerPuisRetirerSonAvis() {
        afficher(echelle = 2f)
        ecran.toucherTag(ReperesPrestataires.prestataire(1))
        ecran.toucherTag(ReperesAvis.avis(12))
        ecran.toucherTag(ReperesSaisieAvis.modifier(12))
        ecran.toucherTag(ReperesSaisieAvis.etat("neutre"))
        ecran.toucherTag(ReperesSaisieAvis.ENREGISTRER)
        ecran.attendreTexte("Avis modifié")
        assertEquals("""{"etat":"neutre","confirmer_ajout":false}""", simules.corps.getValue("PATCH /prestataires/notations/12"))

        ecran.toucherTag(ReperesSaisieAvis.retirer(12))
        ecran.attendreTexte("La suppression est définitive")
        ecran.toucherTag(ReperesSaisieAvis.CONFIRMER_RETRAIT)
        ecran.attendreTexte("Avis retiré.")
        assertTrue(simules.recues.contains("DELETE /api/prestataires/notations/12"))
    }

    /**
     * #488, l'ordre que la CI lente rend possible, forcé : les relectures qui suivent la correction
     * (le récapitulatif, la liste) reviennent APRÈS l'ouverture de la confirmation du retrait — et
     * changent l'écran (un avis de plus au compteur), qu'on attend : elles sont appliquées, pas
     * seulement servies. La confirmation doit rester, et le retrait partir.
     */
    @Test
    fun laConfirmationDuRetraitSurvitAuxRelectures() {
        afficher(echelle = 2f)
        ecran.toucherTag(ReperesPrestataires.prestataire(1))
        ecran.toucherTag(ReperesAvis.avis(12))
        ecran.toucherTag(ReperesSaisieAvis.modifier(12))
        ecran.toucherTag(ReperesSaisieAvis.etat("neutre"))
        val verrou = CountDownLatch(1).also { retenue = it }
        try {
            ecran.toucherTag(ReperesSaisieAvis.ENREGISTRER)
            ecran.attendreTexte("Avis modifié")
            ecran.toucherTag(ReperesSaisieAvis.retirer(12))
            ecran.attendreTexte("La suppression est définitive")
            val relue = FixturesPrestataires.PRESTATAIRES.replace("\"nb_notations\": 3", "\"nb_notations\": 4")
            check(relue != FixturesPrestataires.PRESTATAIRES) { "la fixture ne porte plus « nb_notations »: 3 »" }
            remplacees["GET /api/prestataires"] = 200 to relue
        } finally {
            retenue = null
            verrou.countDown()
        }
        ecran.attendreDescription("4 avis")
        ecran.attendreTexte("La suppression est définitive")
        ecran.toucherTag(ReperesSaisieAvis.CONFIRMER_RETRAIT)
        ecran.attendreTexte("Avis retiré.")
        assertTrue(simules.recues.contains("DELETE /api/prestataires/notations/12"))
    }

    /**
     * #488, la cause lue dans l'arbre du rouge de la CI (PR #502) : la confirmation fermée, le retrait
     * ne se disait pas et l'avis restait ouvert. Le retrait partait dans le scope du DIALOGUE, annulé
     * quand il quitte l'écran : un serveur plus lent qu'une image (la CI) et le retrait était perdu
     * en silence. Forcé ici : la réponse du retrait revient APRÈS la fermeture de la confirmation.
     */
    @Test
    fun leRetraitAboutitApresLaFermetureDeLaConfirmation() {
        afficher()
        ecran.toucherTag(ReperesPrestataires.prestataire(1))
        ecran.toucherTag(ReperesAvis.avis(12))
        ecran.toucherTag(ReperesSaisieAvis.retirer(12))
        ecran.attendreTexte("La suppression est définitive")
        methodeRetenue = "DELETE"
        val verrou = CountDownLatch(1).also { retenue = it }
        try {
            ecran.toucherTag(ReperesSaisieAvis.CONFIRMER_RETRAIT)
            ecran.attendreDisparitionTag(ReperesSaisieAvis.CONFIRMER_RETRAIT)
        } finally {
            retenue = null
            verrou.countDown()
        }
        ecran.attendreTexte("Avis retiré.")
        assertTrue(simules.recues.contains("DELETE /api/prestataires/notations/12"))
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
