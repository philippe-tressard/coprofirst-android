// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import android.graphics.pdf.PdfDocument
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.pieces.REPERE_PARTAGER
import fr.coprofirst.app.commun.pieces.REPERE_TELECHARGEMENT
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.ReperesFiches
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * « Mes lots & accès › Ma fiche » (coprofirst#4026, #696) à l'écran : les sections de la fiche, sans « À vérifier » ni la
 * coordonnée d'un autre — le serveur simulé, lui, en sert trop (`FixturesMaFiche`) —, son PDF, et l'anglais.
 */
@RunWith(AndroidJUnit4::class)
class MaFicheInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimulee()
    private val ouvertes = mutableListOf<Destination>()
    private val barre = BarreDuHaut()

    /** Le PDF ne part que `pret` ouvert ; ouvert d'avance, sauf pour qui regarde l'attente. */
    @Volatile
    private var pret = CountDownLatch(0)
    private val pdfDemandes = AtomicInteger()

    /** La résidence simulée, et un vrai PDF d'une page : le répartiteur commun ne sert que du texte. */
    private val serveur = ServeurDeTest().apply {
        val json = repartiteur(repondre = residence::repondre)
        serveur.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (!request.url.encodedPath.endsWith("/ma-fiche/pdf") || residence.pdfDeMaFiche.first != 200) return json.dispatch(request)
                pdfDemandes.incrementAndGet()
                pret.await(30, TimeUnit.SECONDS)
                return MockResponse.Builder().code(200).body(Buffer().write(unePage())).build()
            }
        }
    }

    private fun unePage(): ByteArray = Buffer().also { sortie ->
        PdfDocument().apply {
            finishPage(startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create()))
            writeTo(sortie.outputStream())
            close()
        }
    }.readByteArray()

    private fun ouvrir(langue: String? = null) {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines"))
        val contexte = LangueAppliquee.envelopper(InstrumentationRegistry.getInstrumentation().targetContext, langue ?: "fr")
        ecran.setContent {
            CompositionLocalProvider(LocalContext provides contexte) {
                ThemeCoproFirst {
                    EcranMonLot(ServiceMonLotApi(session), session, barre, DroitsOnglet(), { ouvertes += it; true }) { ServiceCompteApi(session).moiOuRien() }
                }
            }
        }
        ecran.attendreTag(ReperesMonLot.onglet("lots"))
    }

    @After
    fun fermer() {
        pret.countDown()
        // La suite partage le processus : un anglais resté ici parlerait dans les tests suivants.
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        serveur.close()
    }

    /** Du haut au pied, rien de ce qui appartient au conseil ou à un autre ; ses dossiers, eux, s'ouvrent. */
    @Test
    fun saFicheSansRienDuConseilNiDUnAutre() {
        ouvrir()
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.attendreQue("les gestes d'accès dans la barre") { barre.actions != null }
        ecran.toucherTag(ReperesMonLot.onglet("fiche"))
        ecran.attendreTexte("Sacha EXEMPLE")
        ecran.runOnIdle { assertNull("les gestes d'accès quittent la barre", barre.actions) }
        listOf("identite", "lots", "baux", "mandats", "acces", "dossiers", "participation", "compte").forEach { code ->
            ecran.amenerTag(ReperesFiches.section(code))
            rienDuConseil()
        }
        ecran.amener(hasText("document personnel", substring = true)).assertIsDisplayed()
        rienDuConseil()
        ecran.attendreDisparitionTag(ReperesFiches.SITE)

        ecran.amener(hasText(FixturesMaFiche.NOTE, substring = true)).assertIsDisplayed()
        ecran.amener(hasText("Locataire") and hasText("Céleste MODÈLE")).assertIsDisplayed()
        ecran.toucherTag(ReperesFiches.dossier(12))
        ecran.runOnIdle { assertEquals(listOf<Destination>(Destination.Element("affaire", "12")), ouvertes) }
    }

    private fun rienDuConseil() {
        val refuses = FixturesMaFiche.AU_CONSEIL.map { hasText(it, substring = true) } + listOf(
            hasText("À vérifier", substring = true), hasText("réservée au conseil", substring = true), hasTestTag(ReperesFiches.section("a-verifier")),
            hasText("Céleste MODÈLE") and hasClickAction(), hasText("Claude FICTIF") and hasClickAction(), hasText("Logement 31 (lot 12)") and hasClickAction(),
        )
        refuses.forEach { assertEquals(it.description, 0, ecran.onAllNodes(it).fetchSemanticsNodes().size) }
    }

    /** Le PDF s'ouvre dans l'app, d'où il se partage ; un refus du serveur se dit sous le bouton. */
    @Test
    fun sonPdfSOuvreEtSePartage() {
        residence.pdfDeMaFiche = 429 to "{}"
        ouvrir()
        ecran.toucherTag(ReperesMonLot.onglet("fiche"))
        ecran.toucherTag(ReperesMonLot.EXPORTER_MA_FICHE)
        ecran.attendreTexte("Trop d'essais. Patientez quelques minutes avant de réessayer.")
        residence.pdfDeMaFiche = 200 to ""
        ecran.toucherTag(ReperesMonLot.EXPORTER_MA_FICHE)
        ecran.attendreTag(REPERE_PARTAGER)
    }

    /** #721 : le temps que le PDF se compose, l'attente est SUR le bouton, qui n'en redemande pas ; rien ne s'ouvre avant lui. */
    @Test
    fun lAttenteDuPdfSeVoitSurSonBouton() {
        pret = CountDownLatch(1)
        ouvrir()
        ecran.toucherTag(ReperesMonLot.onglet("fiche"))
        ecran.toucherTag(ReperesMonLot.EXPORTER_MA_FICHE)
        val attente = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate) and hasAnyAncestor(hasTestTag(ReperesMonLot.EXPORTER_MA_FICHE))
        ecran.attendre(attente, useUnmergedTree = true)
        ecran.attendreQue("le PDF demandé") { pdfDemandes.get() == 1 }
        ecran.onNode(hasTestTag(ReperesMonLot.EXPORTER_MA_FICHE)).assertIsDisplayed().assertIsNotEnabled()
        ecran.attendreDisparitionTag(REPERE_TELECHARGEMENT)
        pret.countDown()
        ecran.attendreTag(REPERE_PARTAGER)
        ecran.attendreDisparition(attente, useUnmergedTree = true)
        ecran.onNode(hasTestTag(ReperesMonLot.EXPORTER_MA_FICHE)).assertIsEnabled()
        assertEquals("un seul PDF demandé", 1, pdfDemandes.get())
    }

    @Test
    fun saFicheEnAnglais() {
        ouvrir(langue = "en")
        ecran.attendreTag(ReperesMonLot.onglet("fiche"), "My record")
        ecran.toucherTag(ReperesMonLot.onglet("fiche"))
        ecran.attendreTexte("Sacha EXEMPLE")
        ecran.amener(hasText("personal document", substring = true)).assertIsDisplayed()
        ecran.amener(hasTestTag(ReperesMonLot.EXPORTER_MA_FICHE) and hasText("Export to PDF")).assertIsDisplayed()
        assertEquals(0, ecran.onAllNodes(hasText("To check", substring = true)).fetchSemanticsNodes().size)
    }

    /** Où sont ses lots (#660) : son étage, sans la fiche de personne à ouvrir ; le lot non dessiné, nommé sans lien. */
    @Test
    fun saFicheDitOuSontSesLots() {
        ouvrir()
        ecran.toucherTag(ReperesMonLot.onglet("fiche"))
        ecran.amener(hasText("Pas encore dessiné sur le plan :")).assertIsDisplayed()
        ecran.attendreDisparitionTag(ReperesPlan.voir(45))
        ecran.amenerTag(ReperesPlan.dessin(3))
        ecran.toucherTag(ReperesPlan.zone(31))
        ecran.amenerTag(ReperesPlan.NOM)
        ecran.attendreDisparitionTag(ReperesPlan.fiche(12))
        // Ses étages seulement : le plan de la résidence reste au conseil.
        assertEquals(setOf("GET /api/plan/mes-niveaux"), residence.recues.filter { it.contains("/plan") }.toSet())
    }
}
