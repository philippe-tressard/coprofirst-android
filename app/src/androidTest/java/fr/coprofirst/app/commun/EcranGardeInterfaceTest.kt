// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.app.UiAutomation
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ActiviteAccueil
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.Orientation
import fr.coprofirst.app.R
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.acces.ReperesAcces
import fr.coprofirst.app.commun.miseenpage.REPERE_COLONNE
import fr.coprofirst.app.commun.onglets.toucherLOnglet
import fr.coprofirst.app.commun.reponses.ReperesReponses
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.EcranEspaceCS
import fr.coprofirst.app.fonctions.espacecs.ReperesMateriel
import fr.coprofirst.app.fonctions.espacecs.ResidenceSimuleeCS
import fr.coprofirst.app.fonctions.espacecs.contexteEspaceCS
import fr.coprofirst.app.fonctions.fil.FilInterfaceTest
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.navigation.EcranResidence
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.navigation.ouvrirLaPageDePlus
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #817 : l'appareil change pendant qu'un envoi attend sa réponse — taille du texte, thème, pliable déplié, rotation. La vraie
 * activité, et les vrais réglages de l'appareil : elle garde ses écrans, l'envoi arrive une fois, et son résultat se dit.
 */
@RunWith(AndroidJUnit4::class)
class EcranGardeInterfaceTest {
    @get:Rule
    val ecran = createEmptyComposeRule()
    private val automate: UiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val residence = ResidenceSimuleeCS()

    private val gestes: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** La réponse d'un geste (POST), retenue jusqu'à ce que l'essai la lâche ; le statut qu'elle prend alors s'il échoue. */
    @Volatile
    private var retenue: CountDownLatch? = null

    @Volatile
    private var refus: Int? = null
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(requete = true) { methode, chemin, corps ->
            if (methode == "POST" && ("/materiel" in chemin || "/commenter" in chemin)) {
                gestes += chemin
                retenue?.await(20, TimeUnit.SECONDS)
                refus?.let { return@repartiteur it to """{"detail": "Le serveur redémarre"}""" }
            }
            when {
                chemin == "/api/auth/me" -> 200 to FixturesProfil.MOI
                chemin.startsWith("/api/flux") -> 200 to FilInterfaceTest.fil(Instant.now())
                chemin == "/api/sondages/3" -> 200 to FilInterfaceTest.SONDAGE
                chemin == "/api/sondages/3/commenter" -> 201 to COMMENTAIRE
                else -> residence.repondre(methode, chemin, corps)
            }
        }
    }
    private val aRendre = mutableListOf<() -> Unit>()
    private lateinit var scenario: ActivityScenario<ActiviteAccueil>
    private lateinit var ouverte: ActiviteAccueil

    @After
    fun rendre() {
        retenue?.countDown()
        val nonRendus = aRendre.asReversed().mapNotNull { runCatching(it).exceptionOrNull() }
        if (::scenario.isInitialized) scenario.close()
        LangueAppliquee.garder(InstrumentationRegistry.getInstrumentation().targetContext, null)
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        serveur.close()
        nonRendus.firstOrNull()?.let { throw it }
    }

    private fun ouvrir(contenu: @Composable () -> Unit) {
        scenario = ActivityScenario.launch(ActiviteAccueil::class.java)
        scenario.onActivity { activite ->
            ouverte = activite
            activite.setContent { contenu() }
        }
    }

    private fun ouvrirLeMateriel() {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = VersionContrat.MATERIEL_ET_CLES.toString()))
        val contexte = contexteEspaceCS(session).copy(ongletVise = OngletVise("materiel", null))
        ouvrir { ThemeCoproFirst { EcranEspaceCS(contexte) } }
    }

    /** La résidence entière : la place d'une page y change avec la largeur (la barre du bas, puis la barre latérale). */
    private fun ouvrirLaResidence() {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = VersionContrat.MATERIEL_ET_CLES.toString()))
        val sortie = object : GestesDeSortie {
            override fun deconnecter() = Unit
            override fun oublierTout() = Unit
        }
        ouvrir { ThemeCoproFirst { EcranResidence(session, sortie, serveur.apparence()) } }
    }

    private fun tourner() {
        aRendre += { automate.setRotation(UiAutomation.ROTATION_UNFREEZE) }
        automate.setRotation(UiAutomation.ROTATION_FREEZE_90)
        ecran.attendreQue("l'écran tourne") { configuration().orientation == Configuration.ORIENTATION_LANDSCAPE }
        scenario.onActivity { assertSame("la rotation recrée l'activité", ouverte, it) }
    }

    private fun configuration(): Configuration {
        lateinit var lue: Configuration
        scenario.onActivity { lue = Configuration(it.resources.configuration) }
        return lue
    }

    /** Pose le réglage, et attend que l'activité affichée le porte — la même : une activité recréée perd l'envoi. */
    private fun changer(reglage: ReglageDeLAppareil, vu: (Configuration) -> Boolean) {
        aRendre += reglage.poser()
        ecran.attendreQue("$reglage : l'activité le porte") { vu(configuration()) }
        scenario.onActivity { assertSame("$reglage : l'activité est recréée, l'envoi parti est perdu", ouverte, it) }
    }

    private fun retenir() {
        retenue = CountDownLatch(1)
    }

    private fun lacher() = requireNotNull(retenue).countDown()

    private fun saisir(repere: String, texte: String) = ecran.amenerTag(repere).performTextReplacement(texte).let { }

    @Test
    fun jePrendsPendantQueLeTexteGrandit() {
        ouvrirLeMateriel()
        ecran.toucherTag(ReperesMateriel.bandeau("cle"))
        val prendre = ReperesMateriel.geste("prendre", 1)
        retenir()
        ecran.toucherTag(prendre)
        ecran.attendreQue("« Je prends » est parti") { gestes.size == 1 }
        changer(ReglageDeLAppareil.TailleDuTexte) { it.fontScale == 1.3f }
        ecran.amenerTag(prendre).assertIsNotEnabled()
        lacher()
        ecran.attendreTexte("C-04 : retour attendu le")
        assertEquals(gestes.toString(), 1, gestes.size)
    }

    @Test
    fun enregistrerPendantQueLeThemeChange() {
        ouvrirLeMateriel()
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        saisir(ReperesMateriel.FICHE_NOM, "Cave commune")
        saisir(ReperesMateriel.FICHE_LIEU, "Tiroir du bureau")
        retenir()
        ecran.toucherTag(ReperesMateriel.FICHE_ENREGISTRER)
        ecran.attendreQue("« Enregistrer » est parti") { gestes.size == 1 }
        changer(ReglageDeLAppareil.ThemeSombre) { it.isNightModeActive }
        ecran.amenerTag(ReperesMateriel.FICHE_ENREGISTRER).assertIsNotEnabled()
        lacher()
        ecran.attendreTexte("Fiche ajoutée")
        ecran.attendreDisparitionTag(ReperesMateriel.FICHE_ENREGISTRER)
        assertEquals(gestes.toString(), 1, gestes.size)
    }

    /** Dans la résidence entière. L'échec se dit dans la feuille restée ouverte, saisie gardée, et le second envoi part. */
    @Test
    fun confierPendantQuUnPliableSeDeplieEtEchoue() {
        ouvrirLaResidence()
        ecran.ouvrirLaPageDePlus("espace-cs")
        ecran.toucherLOnglet("materiel")
        ecran.toucherTag(ReperesMateriel.bandeau("cle"))
        ecran.toucherTag(ReperesMateriel.carte(1))
        ecran.toucherTag(ReperesMateriel.geste("confier", 1))
        ecran.toucherTag(ReperesMateriel.confierGenre("Personne"))
        saisir(ReperesAcces.CONFIER_FONCTION, "Gardien")
        saisir(ReperesAcces.CONFIER_NOM, "Paul ESSAI")
        retenir()
        refus = 503
        ecran.toucherTag(ReperesMateriel.CONFIER_ENVOYER)
        ecran.attendreQue("« Confier » est parti") { gestes.size == 1 }
        changer(ReglageDeLAppareil.Deplie) { it.smallestScreenWidthDp >= Orientation.GRAND_ECRAN_DP }
        lacher()
        ecran.attendreQue("l'échec rend la feuille") {
            runCatching { ecran.amenerTag(ReperesMateriel.CONFIER_ENVOYER).assertIsEnabled() }.isSuccess
        }
        assertEquals(gestes.toString(), 1, gestes.size)
        refus = null
        ecran.toucherTag(ReperesMateriel.CONFIER_ENVOYER)
        ecran.attendreTexte("C-04 est confié")
        assertEquals(gestes.toString(), 2, gestes.size)
    }

    /** La fiche d'une liste, poussée en portrait, passe à côté d'elle en paysage (#69) : elle change de place, pas l'envoi. */
    @Test
    fun repondrePendantQueLaTabletteTourne() {
        aRendre += ReglageDeLAppareil.Deplie.poser()
        ouvrirLaResidence()
        ecran.attendreQue("une fenêtre large, en portrait") { configuration().let { it.screenWidthDp in Orientation.GRAND_ECRAN_DP until it.screenHeightDp } }
        ecran.toucherTag("fil.sondage_ouvert:3")
        ecran.amenerTag(ReperesReponses.SAISIE).performTextInput("Je viendrai avec des chaises")
        retenir()
        ecran.toucherTag(ReperesReponses.ENVOYER)
        ecran.attendreQue("la réponse est partie") { gestes.size == 1 }
        tourner()
        ecran.attendreTag(REPERE_COLONNE)
        ecran.amenerTag(ReperesReponses.SAISIE).assertTextContains("Je viendrai avec des chaises")
        ecran.amenerTag(ReperesReponses.ENVOYER).assertIsNotEnabled()
        lacher()
        ecran.attendreTexte("Commentaire publié")
        ecran.attendreDisparition(hasText("Je viendrai avec des chaises"))
        assertEquals(gestes.toString(), 1, gestes.size)
    }

    /**
     * Ce que la recréation faisait, l'activité gardée le fait : l'interface suit la taille du texte, le thème et la fenêtre, dans la
     * langue du compte (`LangueAppliquee`) ; dépliée, elle tourne ; repliée, elle revient au portrait (#69).
     */
    @Test
    fun lInterfaceSuitLAppareilSansSeRecreer() {
        LangueAppliquee.garder(InstrumentationRegistry.getInstrumentation().targetContext, "en")
        var vue = Vue()
        ouvrir {
            ThemeCoproFirst {
                val configuration = LocalConfiguration.current
                vue = Vue(
                    LocalDensity.current.fontScale, LocalDensity.current.density, LocalCouleurs.current.surface.toString(), configuration.screenWidthDp,
                    configuration.orientation, stringResource(R.string.profil_langue),
                )
            }
        }
        ecran.attendreQue("l'écran en anglais") { vue.langue == "Language" }
        val clair = vue

        changer(ReglageDeLAppareil.TailleDuTexte) { it.fontScale == 1.3f }
        ecran.attendreQue("le texte grandit", contexte = { "$vue" }) { vue.echelle == 1.3f }
        changer(ReglageDeLAppareil.ThemeSombre) { it.isNightModeActive }
        ecran.attendreQue("les couleurs s'assombrissent", contexte = { "$vue" }) { vue.surface != clair.surface }
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, orientationVoulue())
        changer(ReglageDeLAppareil.Deplie) { it.smallestScreenWidthDp >= Orientation.GRAND_ECRAN_DP }
        ecran.attendreQue("l'écran s'élargit, à sa densité", contexte = { "$vue" }) { vue.largeur == 900 && vue.densite == DENSITE_DEPLIEE / 160f }
        ecran.attendreQue("déplié, il peut tourner") { orientationVoulue() == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }

        tourner()
        ecran.attendreQue("il tourne", contexte = { "$vue" }) { vue.orientation == Configuration.ORIENTATION_LANDSCAPE }
        automate.setRotation(UiAutomation.ROTATION_UNFREEZE)
        shell("wm size reset")
        shell("wm density reset")
        ecran.attendreQue("replié, il revient au portrait") { orientationVoulue() == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        assertEquals("Language", vue.langue)
        scenario.onActivity { assertSame(ouverte, it) }
    }

    private fun orientationVoulue(): Int {
        var voulue = 0
        scenario.onActivity { voulue = it.requestedOrientation }
        return voulue
    }

    private companion object {
        /** POST /sondages/3/commenter → `ReponseCommunauteRead`. */
        const val COMMENTAIRE = """{"id": 9, "contenu": "Je viendrai avec des chaises", "cree_le": "2026-12-31T09:00:00Z",
            "auteur_nom": "Camille EXEMPLE", "auteur_id": 7, "auteur_role": "Résident", "est_cs": false, "peut_supprimer": true}"""
    }

    /** Ce que l'interface affichée lit de l'appareil. */
    private data class Vue(
        val echelle: Float = 0f, val densite: Float = 0f, val surface: String = "", val largeur: Int = 0, val orientation: Int = 0, val langue: String = "",
    )
}
