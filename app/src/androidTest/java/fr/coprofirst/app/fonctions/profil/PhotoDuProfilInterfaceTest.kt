// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.EtatHorsLigne
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.LocalHorsLigne
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.audience.QuestionMesure
import fr.coprofirst.app.commun.pieces.PhotoFictive
import fr.coprofirst.app.commun.pieces.PhotosEnMemoire
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.session.VersionContrat
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Changer sa photo depuis le Profil (#798) : choisir, voir, envoyer ; un refus, un arrêt, une image illisible. */
@RunWith(AndroidJUnit4::class)
class PhotoDuProfilInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext
    private val serveur = ServeurDeTest()

    /** Ce que rend le sélecteur du système, et ce qu'on lui a demandé. */
    private var choisie: Uri? = null
    private val demandes = mutableListOf<Any?>()
    private var sansSelecteur = false

    /** L'adresse de la photo du compte, au serveur. */
    @Volatile
    private var servie: String? = ANCIENNE

    /** La réponse de l'envoi ; elle peut garder la photo AVANT de répondre. */
    @Volatile
    private var envoi: () -> MockResponse = ::garder
    @Volatile
    private var retrait: () -> MockResponse = { reponseJson(204, "") }
    private val recues = CopyOnWriteArrayList<String>()

    private fun garder(): MockResponse {
        servie = NOUVELLE
        return reponseJson(200, """{"url": "$NOUVELLE"}""")
    }

    @Before
    fun poserLeServeur() {
        PhotosEnMemoire.vider()
        val ancienne = PhotoFictive.ecrire(contexte, "ancienne.jpg", 200, 200, Color.RED).readBytes()
        serveur.serveur.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val chemin = request.url.encodedPath
                recues += request.method + " " + chemin
                return when {
                    chemin == ANCIENNE -> MockResponse.Builder().code(200).body(Buffer().write(ancienne)).build()
                    chemin == "/api/uploads/avatar" -> if (request.method == "DELETE") retrait() else envoi()
                    chemin == "/api/auth/me" -> reponseJson(200, moi())
                    else -> reponseJson(404)
                }
            }
        }
    }

    @After
    fun fermer() = serveur.close()

    private fun moi() = servie?.let { FixturesProfil.MOI.replace("\"id\": 7,", "\"id\": 7, \"photo_url\": \"$it\",") } ?: FixturesProfil.MOI

    private val selecteur = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                demandes += contract
                if (sansSelecteur) throw ActivityNotFoundException()
                dispatchResult(requestCode, choisie)
            }
        }
    }

    private fun ouvrir(consultation: Instant? = null, contrat: String = VersionContrat.RETRAIT_DE_PHOTO.toString()) {
        val session = serveur.session(residenceSimulee(contrat = contrat))
        val sortie = object : GestesDeSortie {
            override fun deconnecter() = Unit
            override fun oublierTout() = Unit
        }
        val question = QuestionMesure(null, reposee = false, plusTard = {}) { }
        val apparence = serveur.apparence()
        ecran.setContent {
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides selecteur,
                LocalHorsLigne provides EtatHorsLigne(consultation, enLigne = consultation == null),
            ) {
                ThemeCoproFirst {
                    EcranProfil(ServiceProfilApi(session), session.installation, sortie, apparence, question = question, session = session)
                }
            }
        }
        ecran.amenerTag(ReperesProfil.PHOTO)
        if (servie != null) laPhotoDevient(Color.RED)
    }

    private fun choisir(nom: String = "neuve.jpg", couleur: Int = Color.BLUE) {
        choisie = PhotoFictive.adresse(PhotoFictive.ecrire(contexte, nom, 900, 900, couleur))
    }

    private fun centre(repere: String): Int = ecran.onNodeWithTag(repere).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2].toArgb() }

    private fun proche(attendue: Int, lue: Int) =
        listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).all { abs(it(attendue) - it(lue)) < 40 }

    private fun laPhotoDevient(couleur: Int, repere: String = ReperesProfil.PHOTO) =
        ecran.attendreQue("la photo attendue dans $repere", contexte = { recues.toString() }) { proche(couleur, centre(repere)) }

    private fun retirees() = recues.count { it == "DELETE /api/uploads/avatar" }

    private fun envoyees() = recues.count { it == "POST /api/uploads/avatar" }

    private fun avis() = ecran.onAllNodes(hasText(AVIS)).fetchSemanticsNodes().size

    @Test
    fun laPhotoChoisieSeVoitPuisRemplaceLAncienne() {
        ouvrir()
        choisir()
        ecran.toucherTag(ReperesProfil.PHOTO)
        laPhotoDevient(Color.BLUE, ReperesProfil.PHOTO_APERCU)
        assertTrue("le sélecteur du système", demandes.single() is ActivityResultContracts.PickVisualMedia)
        ecran.onNodeWithText("Toute personne qui a un compte dans la résidence peut voir cette photo.").assertExists()
        assertEquals("rien ne part avant « Enregistrer »", 0, envoyees())
        ecran.toucherTag(ReperesProfil.PHOTO_ENREGISTRER)
        ecran.attendreTexte(AVIS)
        ecran.attendreDisparitionTag(ReperesProfil.PHOTO_APERCU)
        laPhotoDevient(Color.BLUE)
        assertEquals("la nouvelle photo ne se relit pas du réseau", 0, recues.count { NOUVELLE in it })
    }

    @Test
    fun sansPhotoLeBoutonProposeDEnAjouterUne() {
        servie = null
        ouvrir()
        ecran.onNodeWithText("Ajouter une photo").assertExists()
        choisir()
        ecran.toucherTag(ReperesProfil.PHOTO_CHANGER)
        ecran.attendreTag(ReperesProfil.PHOTO_APERCU)
        ecran.toucherTag(ReperesProfil.PHOTO_ENREGISTRER)
        ecran.attendreTexte("Changer la photo")
        laPhotoDevient(Color.BLUE)
    }

    @Test
    fun fermerLeSelecteurNeChangeRien() {
        ouvrir()
        ecran.toucherTag(ReperesProfil.PHOTO_CHANGER)
        ecran.waitForIdle()
        assertEquals(1, demandes.size)
        assertEquals(0, ecran.onAllNodesWithTag(ReperesProfil.PHOTO_APERCU).fetchSemanticsNodes().size)
        assertEquals(0, envoyees())
    }

    @Test
    fun unAppareilSansSelecteurLeDit() {
        sansSelecteur = true
        ouvrir()
        ecran.toucherTag(ReperesProfil.PHOTO_CHANGER)
        ecran.attendreTexte("Aucune app de cet appareil ne permet de choisir une photo.")
    }

    /** Le refus se lit dans la feuille, la photo choisie reste, l'ancienne aussi ; « Réessayer » renvoie. */
    @Test
    fun unRefusSeDitSurPlaceEtSeReessaie() {
        envoi = { reponseJson(400, """{"detail": "Le fichier est trop lourd"}""") }
        ouvrir()
        choisir()
        ecran.toucherTag(ReperesProfil.PHOTO_CHANGER)
        laPhotoDevient(Color.BLUE, ReperesProfil.PHOTO_APERCU)
        ecran.toucherTag(ReperesProfil.PHOTO_ENREGISTRER)
        ecran.attendreTexte("Le fichier est trop lourd")
        assertTrue("l'aperçu reste", proche(Color.BLUE, centre(ReperesProfil.PHOTO_APERCU)))
        assertEquals(0, avis())
        envoi = ::garder
        ecran.toucherTexte("Réessayer")
        ecran.attendreTexte(AVIS)
        assertEquals(2, envoyees())
        laPhotoDevient(Color.BLUE)
    }

    @Test
    fun sansReseauLEchecSeDitEtLaPhotoChoisieReste() {
        envoi = { MockResponse.Builder().onResponseStart(mockwebserver3.SocketEffect.ShutdownConnection).build() }
        ouvrir()
        choisir()
        ecran.toucherTag(ReperesProfil.PHOTO_CHANGER)
        laPhotoDevient(Color.BLUE, ReperesProfil.PHOTO_APERCU)
        ecran.toucherTag(ReperesProfil.PHOTO_ENREGISTRER)
        ecran.attendreTexte("Réessayer")
        assertTrue(proche(Color.BLUE, centre(ReperesProfil.PHOTO_APERCU)))
        ecran.toucherTexte("Annuler")
        ecran.attendreDisparitionTag(ReperesProfil.PHOTO_APERCU)
        laPhotoDevient(Color.RED)
    }

    /** « Annuler » pendant l'envoi : la feuille se ferme aussitôt, l'ancienne photo reste, et rien ne se dit. */
    @Test
    fun annulerPendantLEnvoiGardeLAncienne() {
        envoi = { reponseJson(200).newBuilder().headersDelay(20, TimeUnit.SECONDS).build() }
        ouvrir()
        annulerPendantLEnvoi()
        ecran.attendreQue("le compte relu") { recues.count { it == "GET /api/auth/me" } == 2 }
        ecran.waitForIdle()
        laPhotoDevient(Color.RED)
        assertEquals(0, avis())
        assertEquals(1, envoyees())
    }

    /** Trop tard : le serveur l'avait gardée avant l'arrêt. L'écran montre et dit ce qui est vrai. */
    @Test
    fun annulerTropTardDitQueLaPhotoAChange() {
        envoi = { garder().newBuilder().headersDelay(20, TimeUnit.SECONDS).build() }
        ouvrir()
        annulerPendantLEnvoi()
        ecran.attendreTexte(AVIS)
        ecran.attendreQue("la nouvelle photo demandée") { recues.any { NOUVELLE in it } }
    }

    private fun annulerPendantLEnvoi() {
        choisir()
        ecran.toucherTag(ReperesProfil.PHOTO_CHANGER)
        laPhotoDevient(Color.BLUE, ReperesProfil.PHOTO_APERCU)
        ecran.toucherTag(ReperesProfil.PHOTO_ENREGISTRER)
        ecran.attendreTexte("Envoi…")
        ecran.attendreQue("l'envoi reçu") { envoyees() == 1 }
        ecran.onNodeWithTag(ReperesProfil.PHOTO_AUTRE).assertIsNotEnabled()
        ecran.toucherTexte("Annuler")
        ecran.attendreDisparitionTag(ReperesProfil.PHOTO_APERCU)
    }

    /** Une image illisible se dit, ne s'envoie pas, et une autre se choisit de là. */
    @Test
    fun uneImageIllisibleSeDitEtSeRemplace() {
        ouvrir()
        choisie = Uri.fromFile(File(contexte.cacheDir, "fausse.jpg").apply { writeText("pas une image") })
        ecran.toucherTag(ReperesProfil.PHOTO_CHANGER)
        ecran.attendreTexte("Impossible de lire l'image.")
        ecran.onNodeWithTag(ReperesProfil.PHOTO_ENREGISTRER).assertIsNotEnabled()
        choisir()
        ecran.toucherTag(ReperesProfil.PHOTO_AUTRE)
        laPhotoDevient(Color.BLUE, ReperesProfil.PHOTO_APERCU)
        ecran.onNodeWithTag(ReperesProfil.PHOTO_ENREGISTRER).assertIsEnabled()
        assertEquals(0, ecran.onAllNodes(hasText("Impossible de lire l'image.")).fetchSemanticsNodes().size)
    }

    /** Retirer : sans confirmation ; les initiales reviennent, « Changer » redevient « Ajouter », et le geste s'en va. */
    @Test
    fun laPhotoSeRetireSansConfirmation() {
        ouvrir()
        ecran.toucherTag(ReperesProfil.PHOTO_RETIRER)
        ecran.attendreTexte("Photo de profil retirée")
        ecran.attendreDisparitionTag(ReperesProfil.PHOTO_RETIRER)
        ecran.onNodeWithText("Ajouter une photo").assertExists()
        assertFalse("la photo a quitté l'écran", proche(Color.RED, centre(ReperesProfil.PHOTO)))
        assertEquals(1, retirees())
    }

    /** Pendant le retrait, aucun autre geste sur la photo ; un échec la laisse, le dit, et le geste se refait. */
    @Test
    fun unRetraitRefuseLaisseLaPhotoEtSeRefait() {
        val reponse = CountDownLatch(1)
        retrait = {
            reponse.await(20, TimeUnit.SECONDS)
            reponseJson(400, """{"detail": "Le retrait n'est pas possible"}""")
        }
        ouvrir()
        ecran.toucherTag(ReperesProfil.PHOTO_RETIRER)
        ecran.attendreQue("le retrait parti") { retirees() == 1 }
        listOf(ReperesProfil.PHOTO_RETIRER, ReperesProfil.PHOTO_CHANGER).forEach { ecran.onNodeWithTag(it).assertIsNotEnabled() }
        reponse.countDown()
        ecran.attendreTexte("Le retrait n'est pas possible")
        assertTrue("la photo reste", proche(Color.RED, centre(ReperesProfil.PHOTO)))
        retrait = { reponseJson(204, "") }
        ecran.toucherTag(ReperesProfil.PHOTO_RETIRER)
        ecran.attendreDisparitionTag(ReperesProfil.PHOTO_RETIRER)
        assertEquals(2, retirees())
    }

    /** Rien à retirer sans photo ; et une installation d'avant ne sait pas la retirer. */
    @Test
    fun sansPhotoRienARetirer() {
        servie = null
        ouvrir()
        ecran.onNodeWithTag(ReperesProfil.PHOTO_CHANGER).assertExists()
        ecran.onNodeWithTag(ReperesProfil.PHOTO_RETIRER).assertDoesNotExist()
    }

    @Test
    fun uneInstallationDAvantNeProposePasLeRetrait() {
        ouvrir(contrat = "4.44.0")
        ecran.onNodeWithText("Changer la photo").assertExists()
        ecran.onNodeWithTag(ReperesProfil.PHOTO_RETIRER).assertDoesNotExist()
    }

    /** Deux gestes voisins, l'un sous l'autre : chacun sa cible, sans se recouvrir. */
    @Test
    fun changerEtRetirerGardentChacunLeurCible() {
        ouvrir()
        ecran.amenerTag(ReperesProfil.PHOTO_RETIRER)
        val (changer, retirer) = listOf(ReperesProfil.PHOTO_CHANGER, ReperesProfil.PHOTO_RETIRER).map { ecran.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        listOf(changer, retirer).forEach { assertTrue("$it", it.bottom - it.top >= 48.dp) }
        assertTrue("$changer puis $retirer", retirer.top >= changer.bottom)
        assertEquals(changer.left, retirer.left)
    }

    /** En consultation hors ligne, les gestes gardent leur place, éteints. */
    @Test
    fun horsLigneLaPhotoNeSeChangePas() {
        ouvrir(consultation = Instant.now())
        ecran.onNodeWithTag(ReperesProfil.PHOTO_CHANGER).assertIsNotEnabled()
        ecran.onNodeWithTag(ReperesProfil.PHOTO_RETIRER).assertIsNotEnabled()
        ecran.onNodeWithTag(ReperesProfil.PHOTO).assertHasNoClickAction()
    }

    private companion object {
        const val ANCIENNE = "/uploads/avatars/ancienne.jpg"
        const val NOUVELLE = "/uploads/avatars/nouvelle.jpg"
        const val AVIS = "Photo de profil mise à jour"
    }
}
