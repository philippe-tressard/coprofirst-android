// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.apercu.QuiLaLira
import fr.coprofirst.app.commun.apercu.SaisieLecture
import fr.coprofirst.app.commun.apercu.ServiceLectures
import fr.coprofirst.app.fonctions.apropos.EcranAPropos
import fr.coprofirst.app.fonctions.apropos.ReperesAPropos
import fr.coprofirst.app.fonctions.apropos.ServiceAPropos
import fr.coprofirst.app.session.ErreurService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** #799 : ce qui se partage une ligne tient à 200 %, et ce qui se suit garde un seul bord. */
@RunWith(AndroidJUnit4::class)
class BordsCommunsInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private fun poser(echelle: Float = 1f, largeur: Dp = LARGEUR, contenu: @Composable () -> Unit) = ecran.setContent {
        ThemeCoproFirst {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, echelle)) { Box(Modifier.width(largeur)) { contenu() } }
        }
    }

    private fun texte(texte: String) = ecran.onNodeWithText(texte, useUnmergedTree = true).getUnclippedBoundsInRoot()

    /** « inaccessible » laissait à la phrase une colonne d'un mot, à côté de « Réessayer ». */
    @Test
    fun auGrandTexteReessayerPasseSousLaPhrase() {
        poser(echelle = 2f) { MessageErreur(PHRASE) {} }
        assertTrue("dessous", texte("Réessayer").top >= texte(PHRASE).bottom)
        assertTrue("la phrase prend la largeur", texte(PHRASE).run { right - left } > LARGEUR * 0.6f)
    }

    /** Dans une carte d'un téléphone de 360 dp, le plus étroit des courants : la mise en page d'avant #799 n'y change pas. */
    @Test
    fun auTexteCourantReessayerResteACoteDUnePhraseDePlusieursLignes() {
        poser(largeur = 288.dp) { MessageErreur(PHRASE) {} }
        val phrase = texte(PHRASE)
        val geste = texte("Réessayer")
        assertTrue("à droite", geste.left >= phrase.right)
        assertTrue("sur la même ligne", geste.top < phrase.bottom && geste.bottom > phrase.top)
    }

    /** Une colonne étroite, au texte courant : le même défaut, la même réponse. */
    @Test
    fun dansUneColonneEtroiteReessayerPasseSousLaPhrase() {
        poser(largeur = 240.dp) { MessageErreur(PHRASE) {} }
        assertTrue(texte("Réessayer").top >= texte(PHRASE).bottom)
    }

    @Test
    fun leTitreDeQuiLaLiraTientLeBordDeSaCarte() {
        val service = object : ServiceLectures {
            override suspend fun lecture(saisie: SaisieLecture) = error("aucune saisie, aucune demande")
        }
        poser { QuiLaLira(null, service, CARTE) }
        assertEquals(ecran.onNodeWithTag(CARTE).getUnclippedBoundsInRoot().left.value, texte("QUI LA LIRA").left.value, 0.6f)
    }

    /** À propos : la licence laissait au nom de la bibliothèque une colonne d'une lettre. */
    @Test
    fun auGrandTexteLaLicencePasseSousLeNomDuComposant() {
        val service = object : ServiceAPropos {
            override suspend fun aPropos() = throw ErreurService.HorsLigne
            override suspend fun texteLegal(cle: String, langue: String) = null
        }
        poser(echelle = 2f, largeur = 411.dp) { EcranAPropos(service, "Les Glycines") { true } }
        ecran.amenerTag(ReperesAPropos.composant(COMPOSANT))
        val nom = texte(COMPOSANT)
        val licence = texte("LicenseRef-Android-SDK")
        assertTrue("dessous", licence.top >= nom.bottom)
        assertEquals("au même bord", nom.left.value, licence.left.value, 0.6f)
        assertTrue("le nom prend la largeur", nom.right - nom.left > 200.dp)
    }

    private companion object {
        const val COMPOSANT = "Google Play services (Wearable, Cloud Messaging)"
        const val PHRASE = "Votre résidence est inaccessible : vérifiez votre connexion, puis réessayez."
        const val CARTE = "carte"

        /** La page d'un téléphone de 411 dp, ses marges ôtées. */
        val LARGEUR = 371.dp
    }
}
