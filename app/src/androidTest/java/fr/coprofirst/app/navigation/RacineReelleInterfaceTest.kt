// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.ActiviteAccueil
import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.ReglageDeLAppareil
import fr.coprofirst.app.commun.ReglagesPreferences
import fr.coprofirst.app.commun.TablesCommunes
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.chaine
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.entree.entrerDansLaResidence
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.fonctions.profil.ReperesLangue
import fr.coprofirst.app.fonctions.profil.ReperesProfil
import fr.coprofirst.app.fonctions.residence.ReperesResidence
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #823 : un envoi attend sa réponse, et ce que SEULE la racine de l'app décide change — la langue, le thème choisi au Profil et
 * les icônes du système, le pli. Une seule requête, et son issue se lit.
 */
@RunWith(AndroidJUnit4::class)
class RacineReelleInterfaceTest {
    @get:Rule
    val ecran = createEmptyComposeRule()
    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext
    private val theme = ReglagesPreferences(contexte, "appareil").chaine(TablesCommunes.CLE_THEME)

    /** Les gestes dont l'essai retient la réponse. */
    private val envois: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val retenue = CountDownLatch(1)

    /** La langue du compte, au serveur ; les lectures du compte qui l'ont suivie. */
    @Volatile
    private var langue: String? = null

    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur { methode, chemin, corps ->
            if (methode != "GET" && SUIVIS.any { it in chemin }) {
                envois += "$methode $chemin"
                retenue.await(30, TimeUnit.SECONDS)
            }
            when ("$methode $chemin") {
                "GET /api/config" -> 200 to """{"site_nom": "Les Glycines", "version_contrat": "$VERSION_CONTRAT_PLANCHER"}"""
                "POST /api/auth/login" -> 200 to "{}"
                "GET /api/auth/me" -> 200 to moi()
                "PATCH /api/auth/me" -> {
                    if ("\"en\"" in corps) langue = "en"
                    200 to moi()
                }
                "DELETE /api/uploads/avatar" -> 204 to ""
                "GET /api/flux" -> 200 to ServeurDeTest.FIL_VIDE
                "GET /api/reglement/acces" -> 200 to """{"acces": true}"""
                "GET /api/reglement" -> 200 to """{"disponible": true, "texte_disponible": true, "avertissement_question": ""}"""
                "POST /api/reglement/questions" -> 201 to QUESTION
                "GET /api/notifications", "GET /api/reglement/questions" -> 200 to "[]"
                else -> 404 to """{"detail": "Not Found"}"""
            }
        }
    }
    private val racine = RacineReelle { serveur.parcours() }
    private val aRendre = mutableListOf<() -> Unit>()

    private fun moi() = FixturesProfil.MOI.replaceFirst("\"id\": 7,", "\"id\": 7, \"photo_url\": \"/uploads/avatars/7.jpg\", \"langue\": ${langue?.let { "\"$it\"" }},")

    @Before
    fun ouvrir() {
        racine.lancer()
        ecran.entrerDansLaResidence("residence.exemple.test", "Les Glycines")
        ecran.attendreTexte("Rien de neuf")
    }

    @After
    fun rendre() {
        retenue.countDown()
        val nonRendus = aRendre.asReversed().mapNotNull { runCatching(it).exceptionOrNull() }
        racine.close()
        theme.ecrire(TablesCommunes.THEME_PAR_DEFAUT)
        LangueAppliquee.garder(contexte, null)
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        serveur.close()
        nonRendus.firstOrNull()?.let { throw it }
    }

    private fun activite(): ActiviteAccueil = racine.lire { it }

    /** « Retirer la photo » part du Profil, et attend. */
    private fun retirerLaPhoto() {
        ecran.ouvrirLaPageDePlus("profil")
        ecran.toucherTag(ReperesProfil.PHOTO_RETIRER)
        ecran.attendreQue("le retrait est parti") { envois.size == 1 }
    }

    /** L'écran reste celui de l'envoi jusqu'à sa réponse, qui se lit ; puis l'app passe à l'anglais, recréée. */
    private fun lIssueSeLitPuisLAnglais(avant: ActiviteAccueil) {
        ecran.waitForIdle()
        assertSame("l'écran de l'envoi est recréé avant sa réponse", avant, activite())
        ecran.amenerTag(ReperesProfil.PHOTO_RETIRER).assertIsNotEnabled()
        retenue.countDown()
        ecran.attendreTexte("Photo de profil retirée")
        ecran.attendreQue("l'app passe à l'anglais") { racine.lire { it.resources.configuration.locales[0].language } == "en" }
        ecran.attendreTexte("Change password")
        assertEquals(envois.toString(), 1, envois.size)
    }

    /** La langue choisie au Profil pendant que la photo se retire. */
    @Test
    fun laLangueDuCompteAttendLaReponse() {
        retirerLaPhoto()
        val avant = activite()
        ecran.toucherTag(ReperesLangue.option("en"))
        ecran.attendreQue("le compte est en anglais") { langue == "en" }
        // Le compte relu, la racine recréerait l'écran aussitôt : le temps qu'elle le fasse.
        Thread.sleep(LE_TEMPS_DE_RECREER_MS)
        lIssueSeLitPuisLAnglais(avant)
    }

    /** La langue de l'app changée dans les réglages du système. */
    @Test
    fun laLangueDeLAppareilAttendLaReponse() {
        retirerLaPhoto()
        val avant = activite()
        val langues = contexte.getSystemService(LocaleManager::class.java)
        aRendre += { langues.applicationLocales = LocaleList.forLanguageTags("fr-FR") }
        langues.applicationLocales = LocaleList.forLanguageTags("en-GB")
        Thread.sleep(LE_TEMPS_DE_RECREER_MS)
        lIssueSeLitPuisLAnglais(avant)
    }

    /** Rien n'attend : la langue s'applique aussitôt. */
    @Test
    fun sansEnvoiLaLangueSAppliqueAussitot() {
        ecran.ouvrirLaPageDePlus("profil")
        ecran.toucherTag(ReperesLangue.option("en"))
        ecran.attendreTexte("Change password")
        assertEquals("en", LangueAppliquee.choixGarde(contexte))
    }

    /** Le thème choisi au Profil : la page et les icônes du système le suivent, quel que soit celui de l'appareil. */
    @Test
    fun leThemeChoisiEtSesIconesPendantUnEnvoi() {
        retirerLaPhoto()
        val avant = activite()
        ecran.toucherTag(ReperesProfil.theme(Apparence.SOMBRE))
        leThemeSeVoit(sombre = true)
        ecran.toucherTag(ReperesProfil.theme(Apparence.CLAIR))
        leThemeSeVoit(sombre = false)
        aRendre += ReglageDeLAppareil.ThemeSombre.poser()
        ecran.attendreQue("l'appareil passe au sombre") { racine.lire { it.resources.configuration.isNightModeActive } }
        leThemeSeVoit(sombre = false)
        assertSame(avant, activite())
        ecran.amenerTag(ReperesProfil.PHOTO_RETIRER).assertIsNotEnabled()
        retenue.countDown()
        ecran.attendreTexte("Photo de profil retirée")
        assertEquals(envois.toString(), 1, envois.size)
    }

    private fun leThemeSeVoit(sombre: Boolean) {
        ecran.attendreQue("la page est ${if (sombre) "sombre" else "claire"}") {
            ecran.amenerTag(ReperesProfil.THEME).captureToImage().toPixelMap()[1, 1].luminance() < 0.5f == sombre
        }
        val sombres = { racine.lire { WindowCompat.getInsetsController(it.window, it.window.decorView).run { isAppearanceLightStatusBars to isAppearanceLightNavigationBars } } }
        ecran.attendreQue("les icônes du système se lisent sur la page", contexte = { "sombres : ${sombres()}" }) { sombres() == (!sombre to !sombre) }
    }

    /** Un pliable en livre, que la fenêtre déclare elle-même : sa question attend la réponse à sa place, mis à plat. */
    @Test
    fun laQuestionPoseeDansLeCarnetQuandIlSAplatit() {
        racine.plier(gauche = racine.lire { it.window.decorView.width } * 3 / 10)
        ecran.toucherTag(ReperesNavigation.carnet("residence"))
        ecran.toucherTag("residence.sommaire.onglet.reglement")
        ecran.amenerTag(ReperesResidence.QUESTION).performTextInput("Puis-je poser un store ?")
        ecran.toucherTag(ReperesResidence.POSER)
        ecran.attendreQue("la question est partie") { envois.size == 1 }
        racine.plier(null)
        ecran.waitForIdle()
        ecran.amenerTag(ReperesResidence.POSER).assertIsNotEnabled()
        retenue.countDown()
        ecran.amenerTag(ReperesResidence.question(7))
        ecran.attendreDisparitionTag(ReperesNavigation.carnet("residence"))
        assertEquals(envois.toString(), 1, envois.size)
    }

    private companion object {
        val SUIVIS = listOf("/uploads/avatar", "/reglement/")
        const val LE_TEMPS_DE_RECREER_MS = 1_500L

        /** La question posée et sa réponse → `[QuestionReglementRead]`. */
        const val QUESTION = """{"id": 7, "texte_id": 1, "question": "Puis-je poser un store ?", "reponse": "<p>Oui.</p>",
            "reponse_sans_renvois": "<p>Oui.</p>", "renvois_sans_extrait": [], "verdict": "oui", "verdict_libelle": "Oui",
            "verdict_ton": "succes", "texte_en_vigueur": true, "cree_le": "2026-12-20T08:00:00", "extraits": []}"""
    }
}
