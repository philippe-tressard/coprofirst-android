// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.R
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.ChampDate
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.LigneValeur
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.audience.QuestionMesure
import fr.coprofirst.app.commun.masquages.AuteurAMasquer
import fr.coprofirst.app.commun.masquages.Masquage
import fr.coprofirst.app.commun.masquages.ReperesMasquage
import fr.coprofirst.app.commun.masquages.ServiceMasquages
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.entree.ServeurDeTest
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/** #797 : un seul bord gauche et un seul bord droit, et aucun mot coupé en lettres au plus grand texte. */
@RunWith(AndroidJUnit4::class)
class AlignementProfilInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private val serveur = ServeurDeTest()

    @After
    fun fermer() = serveur.close()

    private fun bords(noeud: SemanticsNodeInteraction): DpRect = noeud.getUnclippedBoundsInRoot()

    private fun texte(texte: String) = bords(ecran.onNodeWithText(texte, useUnmergedTree = true))

    @Test
    fun leTitreLesChampsLeursNotesEtLeBoutonPartagentLeursBords() {
        val service = ServiceProfilApi(serveur.session(residenceSimulee()))
        ecran.setContent { ThemeCoproFirst { FormulaireMotDePasse(service) {} } }
        ecran.attendreTag(ReperesProfil.MOT_DE_PASSE_ACTUEL)
        val champ = bords(ecran.onNodeWithTag(ReperesProfil.MOT_DE_PASSE_ACTUEL))
        val bouton = bords(ecran.onNodeWithTag(ReperesProfil.MOT_DE_PASSE_MODIFIER))
        assertEquals("le titre", champ.left.value, texte("Mot de passe").left.value, TOLERANCE)
        assertEquals("la note", champ.left.value, texte("Saisissez d’abord votre mot de passe actuel.").left.value, TOLERANCE)
        assertEquals("le bouton, à gauche", champ.left.value, bouton.left.value, TOLERANCE)
        assertEquals("le bouton, à droite", champ.right.value, bouton.right.value, TOLERANCE)
    }

    /** Un menu déroulant posait la marge une seconde fois : il rentrait de 20 dp de chaque côté. */
    @Test
    fun unMenuDeroulantTientLesBordsDesChamps() {
        serveur.serveur.dispatcher = repartiteur { _, _, _ -> 200 to "[]" }
        val service = ServiceProfilApi(serveur.session(residenceSimulee()))
        ecran.setContent { ThemeCoproFirst { FeuilleDemandeModification(service) {} } }
        ecran.attendreTag(ReperesProfil.DEMANDE_ENVOYER)
        val menu = bords(ecran.onNodeWithTag(ReperesProfil.DEMANDE_STATUT))
        val champ = bords(ecran.onNodeWithTag(ReperesProfil.DEMANDE_MOTIF))
        assertEquals("à gauche", champ.left.value, menu.left.value, TOLERANCE)
        assertEquals("à droite", champ.right.value, menu.right.value, TOLERANCE)
    }

    /** Le squelette ajoutait la marge du haut à celle de la page : le Profil remontait de 20 dp une fois lu. */
    @Test
    fun laPageNeBougePasALaFinDuChargement() {
        val session = serveur.session(residenceSimulee())
        val lu = CompletableDeferred<Unit>()
        val service = object : ServiceProfil by ServiceProfilApi(session) {
            override suspend fun moi(): UserRead {
                lu.await()
                return Serializer.kotlinxSerializationJson.decodeFromString(FixturesProfil.MOI)
            }
        }
        val sortie = object : GestesDeSortie {
            override fun deconnecter() = Unit
            override fun oublierTout() = Unit
        }
        val apparence = serveur.apparence()
        val question = QuestionMesure(null, reposee = false, plusTard = {}) { }
        ecran.setContent { ThemeCoproFirst { EcranProfil(service, session.installation, sortie, apparence, question = question) } }
        ecran.attendreTexte("RÉSIDENCE")
        val avant = texte("RÉSIDENCE").top
        lu.complete(Unit)
        ecran.attendreTag(ReperesProfil.DEMANDE_MODIFICATION)
        ecran.attendreQue("un seul titre, le squelette parti") { ecran.onAllNodesWithText("RÉSIDENCE", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
        assertEquals(avant.value, texte("RÉSIDENCE").top.value, TOLERANCE)
    }

    @Test
    fun uneValeurPasseSousSonLibelleQuandLaPlaceManque() {
        poserLigne(echelle = 2f)
        val libelle = texte(LIBELLE)
        val valeur = texte(VALEUR)
        assertTrue("la valeur se lit dessous", valeur.top >= libelle.bottom)
        assertEquals("au même bord gauche", libelle.left.value, valeur.left.value, TOLERANCE)
    }

    @Test
    fun uneValeurTientAuBordDroitQuandLaPlaceSuffit() {
        poserLigne(echelle = 1f)
        assertEquals(bords(ecran.onNodeWithTag(LIGNE)).right.value, texte(VALEUR).right.value, TOLERANCE)
        assertTrue("sur la même ligne", texte(VALEUR).top < texte(LIBELLE).bottom)
    }

    /** « Date de l'achat » se lisait sur trois lignes, un mot coupé, à côté du jour et d'« Effacer ». */
    @Test
    fun uneDatePasseSousSonLibelleQuandLaPlaceManque() {
        poserDate(320.dp) { ChampDate(LIBELLE, LocalDate.of(2026, 12, 1), LIGNE, effacer = {}) {} }
        val jour = bords(ecran.onNodeWithTag(LIGNE))
        assertTrue("le jour se lit dessous", jour.top >= texte(LIBELLE).bottom)
        assertEquals("« Effacer » au bord droit", 320f, bords(ecran.onNodeWithTag("$LIGNE.effacer")).right.value, TOLERANCE)
    }

    /** « non renseignée » se pliait sur deux lignes à côté de « Date d'entrée » (les baux, à 200 %). */
    @Test
    fun uneDateAbsenteNeSePliePasACoteDeSonLibelle() {
        poserDate(LARGEUR) { ChampDate("Date d'entrée", null, LIGNE, vide = R.string.monlot_entree_non_renseignee) {} }
        assertTrue("elle se lit dessous", bords(ecran.onNodeWithTag(LIGNE)).top >= texte("Date d'entrée").bottom)
    }

    private fun poserDate(largeur: Dp, champ: @Composable () -> Unit) = ecran.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
            ThemeCoproFirst { Box(Modifier.width(largeur)) { champ() } }
        }
    }

    @Test
    fun unLongNomNeSeCoupePas() {
        val service = object : ServiceMasquages {
            override suspend fun masques() = listOf(Masquage(31, NOM_LONG, Instant.parse("2026-11-02T10:00:00Z")))
            override suspend fun masquer(auteur: AuteurAMasquer) = Unit
            override suspend fun demasquer(auteurId: Int) = Unit
        }
        ecran.setContent { ThemeCoproFirst { FeuillePersonnesMasquees(service) {} } }
        ecran.attendreTag(ReperesMasquage.masque(31))
        val geste = bords(ecran.onNodeWithTag(ReperesMasquage.demasquer(31)))
        assertTrue("le geste passe sous le nom", geste.top >= texte(NOM_LONG).bottom)
    }

    private fun poserLigne(echelle: Float) = ecran.setContent {
        ThemeCoproFirst {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = echelle)) {
                LigneValeur(LIBELLE, VALEUR, Modifier.width(LARGEUR).testTag(LIGNE))
            }
        }
    }

    private companion object {
        const val LIBELLE = "Profil d'utilisateur"
        const val VALEUR = "Copropriétaire résident"
        const val NOM_LONG = "Dominique Jean-Baptiste EXEMPLE DEMO"
        const val LIGNE = "ligne"
        const val TOLERANCE = 0.6f

        /** Une carte sur un téléphone de 411 dp. */
        val LARGEUR = 339.dp
    }
}
