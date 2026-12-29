// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.EtatHorsLigne
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.LocalHorsLigne
import fr.coprofirst.app.commun.ReglagesEnMemoire
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.versionInstallee
import fr.coprofirst.app.entree.ServeurDeTest
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** #791 (coprofirst#4301) : la résidence sert la version minimale de l'app ; en dessous, un bandeau invite, sans bloquer. */
@RunWith(AndroidJUnit4::class)
class InvitationMiseAJourInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()
    private val lues = CopyOnWriteArrayList<String>()
    private val ouverts = mutableListOf<String>()
    private val navigateur = object : UriHandler {
        override fun openUri(uri: String) {
            ouverts += uri
        }
    }
    private val sortie = object : GestesDeSortie {
        override fun deconnecter() = Unit
        override fun oublierTout() = Unit
    }
    private var ouverture by mutableIntStateOf(0)

    /** `config` : ce que sert GET /config ; `null`, une panne. */
    private fun ouvrir(config: String?, consultation: Instant? = null) {
        serveur.serveur.dispatcher = repartiteur(requete = true) { _, chemin, corps ->
            lues += chemin + corps
            when {
                !chemin.startsWith(CONFIG) -> 404 to "{}"
                config == null -> 500 to "{}"
                else -> 200 to config
            }
        }
        val session = serveur.session(residenceSimulee("https://residence.exemple.test", "Les Glycines"))
        val invitation = InvitationMiseAJour(INSTALLEE, FICHE, ReglagesEnMemoire())
        ecran.setContent {
            CompositionLocalProvider(
                LocalUriHandler provides navigateur,
                LocalInvitationMiseAJour provides invitation,
                LocalHorsLigne provides EtatHorsLigne(consultation, enLigne = consultation == null),
            ) {
                ThemeCoproFirst { key(ouverture) { EcranResidence(session, sortie, serveur.apparence()) } }
            }
        }
        ecran.attendreTexte(PagesParDefaut.TITRE_DU_FIL)
    }

    private fun lectureFaite(fois: Int = 1) = ecran.attendreQue("GET /config, lue $fois fois") { lues.count { it == CONFIG } >= fois }

    private fun aucunBandeau() {
        // La réponse se lit hors du fil d'interface, que `waitForIdle` ne suit pas.
        Thread.sleep(500)
        ecran.attendreDisparitionTag(ReperesMiseAJour.BANDEAU)
    }

    @After
    fun fermer() = serveur.close()

    /** La clé telle que le serveur la nomme, écrite ici en toutes lettres. */
    @Test
    fun sousLaVersionMinimaleLeBandeauInviteSurChaquePageSansBloquer() {
        ouvrir("""{"site_nom": "Les Glycines", "version_minimale_coprofirst-android": "v0.9.500"}""")
        ecran.attendreTag(ReperesMiseAJour.BANDEAU)
        ecran.attendreTexte("Une nouvelle version de l'application est disponible.")
        ecran.ouvrirLaPageDePlus("profil")
        ecran.attendreTag(ReperesMiseAJour.BANDEAU)
        ecran.toucherTag(ReperesMiseAJour.OUVRIR)
        assertEquals(listOf(FICHE), ouverts)
        // La version installée ne part pas : la route se lit nue.
        assertEquals(listOf(CONFIG), lues.filter { it.startsWith(CONFIG) })
        assertTrue(lues.none { it.contains(INSTALLEE) })
    }

    @Test
    fun plusTardLaFermeEtLaTaitALOuvertureSuivante() {
        ouvrir("""{"site_nom": "Les Glycines", "${InvitationMiseAJour.CLE_SERVIE}": "v0.9.500"}""")
        ecran.toucherTag(ReperesMiseAJour.PLUS_TARD)
        aucunBandeau()
        ouverture++
        lectureFaite(fois = 2)
        aucunBandeau()
        assertEquals(emptyList<String>(), ouverts)
    }

    @Test
    fun uneCleVideNeDitRien() {
        ouvrir("""{"site_nom": "Les Glycines", "${InvitationMiseAJour.CLE_SERVIE}": ""}""")
        lectureFaite()
        aucunBandeau()
    }

    @Test
    fun uneInstallationQuiNeLaSertPasNeDitRien() {
        ouvrir("""{"site_nom": "Les Glycines"}""")
        lectureFaite()
        aucunBandeau()
    }

    @Test
    fun uneLectureQuiEchoueNeDitRien() {
        ouvrir(config = null)
        lectureFaite()
        aucunBandeau()
    }

    /** La version que porte l'app construite se compare : un suffixe tairait l'invitation pour toujours. */
    @Test
    fun laVersionInstalleeSeLit() {
        val contexte = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(InvitationMiseAJour(versionInstallee(contexte), FICHE, ReglagesEnMemoire()).due("v9999.0.0"))
    }

    /** Hors ligne, la fiche du magasin ne s'ouvrirait pas : rien ne se lit ni ne se dit. */
    @Test
    fun horsLigneRienNeSeLit() {
        ouvrir("""{"site_nom": "Les Glycines", "${InvitationMiseAJour.CLE_SERVIE}": "v0.9.500"}""", consultation = Instant.now())
        aucunBandeau()
        assertTrue(lues.none { it.startsWith(CONFIG) })
    }

    private companion object {
        const val CONFIG = "/api/config"
        const val INSTALLEE = "0.8.400"
        const val FICHE = "https://magasin.exemple.test/fiche"
    }
}
