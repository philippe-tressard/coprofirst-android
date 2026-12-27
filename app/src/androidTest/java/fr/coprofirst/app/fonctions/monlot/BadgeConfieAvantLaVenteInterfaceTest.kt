// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.acces.ReperesAcces
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #748 (coprofirst#4181) : un badge confié avant la vente du lot. La fiche masquée se lit par son libellé servi, sans
 * coordonnées, et ne se corrige pas : « Confier » ouvre une saisie vierge, « Reprendre » reste. Lisible, ou servie par une
 * installation qui ignore `masquee`, elle se corrige comme avant. Chaque état, en français et en anglais.
 */
@RunWith(AndroidJUnit4::class)
class BadgeConfieAvantLaVenteInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private lateinit var residence: ResidenceSimulee
    private lateinit var serveur: ServeurDeTest

    /** Les mots de l'écran dans la langue du lecteur. */
    private enum class Mots(val langue: String, val confier: String, val modifier: String, val reprendre: String) {
        Francais("fr", "Confier", "Modifier la personne", "Reprendre"),
        Anglais("en", "Hand over", "Edit the person", "Take back"),
    }

    @After
    fun fermer() {
        // La suite partage le processus : un anglais resté ici parlerait dans les tests suivants.
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        serveur.close()
    }

    private fun ouvrir(vigiks: String, mots: Mots) {
        residence = ResidenceSimulee(vigiksServis = vigiks)
        serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(repondre = residence::repondre) }
        ecran.ouvrirMesLots(serveur, mots.langue)
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.amenerTag(ReperesMonLot.confier(BADGE))
    }

    /** Le libellé tel que l'écran l'écrit, au séparateur du site : son espace insécable ne se retape pas ici. */
    private fun enUneLigne(fonction: String, nom: String) = fonction + Separateur.tiret + nom

    private fun saisi(repere: String): String =
        ecran.onNodeWithTag(repere).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text ?: error("« $repere » n'est pas un champ")

    private fun confierAUnAutre(personne: String, libelle: String, mots: Mots) {
        ouvrir(FixturesPersonneMasquee.vigiks(personne), mots)
        ecran.attendreTexte(libelle, useUnmergedTree = true)
        ecran.attendreDisparition(hasText(TELEPHONE, substring = true), useUnmergedTree = true)
        ecran.attendreTag(ReperesMonLot.reprendre(BADGE), mots.reprendre)
        ecran.attendreDisparition(hasText(mots.modifier))
        ecran.attendreTag(ReperesMonLot.confier(BADGE), mots.confier)

        ecran.toucherTag(ReperesMonLot.confier(BADGE))
        ecran.attendre(hasText(mots.confier) and isHeading())
        assertEquals("la saisie est vierge", listOf("", ""), listOf(saisi(ReperesMonLot.CONFIER_FONCTION), saisi(ReperesMonLot.CONFIER_NOM)))
        ecran.onNodeWithTag(ReperesMonLot.ENREGISTRER).assertIsNotEnabled()
        ecran.amenerTag(ReperesMonLot.CONFIER_FONCTION).performTextInput("Voisin")
        ecran.amenerTag(ReperesMonLot.CONFIER_NOM).performTextInput("Paul ESSAI")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte(enUneLigne("Voisin", "Paul ESSAI"), useUnmergedTree = true) // la liste est relue
        assertEquals(
            listOf("PUT /api/acces/vigik/$BADGE/personne-exterieure {\"fonction\":\"Voisin\",\"nom\":\"Paul ESSAI\"}"),
            residence.recues.filterNot { it.startsWith("GET") },
        )
        // La fiche qu'il vient d'écrire, il la lit : elle se corrige.
        ecran.attendreTag(ReperesMonLot.confier(BADGE), mots.modifier)
    }

    private fun corriger(vigiks: String, mots: Mots) {
        ouvrir(vigiks, mots)
        ecran.attendreTexte(enUneLigne("Infirmière", "Lucie EXEMPLE"), useUnmergedTree = true)
        ecran.amener(hasTestTag(ReperesAcces.PERSONNE_EXTERIEURE) and hasAnyDescendant(hasText(TELEPHONE, substring = true)), useUnmergedTree = true)
        ecran.attendreTag(ReperesMonLot.reprendre(BADGE), mots.reprendre)
        ecran.attendreTag(ReperesMonLot.confier(BADGE), mots.modifier)
        ecran.toucherTag(ReperesMonLot.confier(BADGE))
        ecran.attendre(hasText(mots.modifier) and isHeading())
        assertEquals(listOf("Infirmière", "Lucie EXEMPLE"), listOf(saisi(ReperesMonLot.CONFIER_FONCTION), saisi(ReperesMonLot.CONFIER_NOM)))
    }

    @Test
    fun masqueeEnFrancais() =
        confierAUnAutre(FixturesPersonneMasquee.MASQUEE, enUneLigne("Confié avant la vente", "nom connu du conseil syndical"), Mots.Francais)

    @Test
    fun masqueeEnAnglais() =
        confierAUnAutre(FixturesPersonneMasquee.MASQUEE_EN_ANGLAIS, enUneLigne("Handed over before the sale", "name known to the co-owners' council"), Mots.Anglais)

    @Test
    fun lisibleEnFrancais() = corriger(FixturesPersonneMasquee.vigiks(FixturesPersonneMasquee.LISIBLE), Mots.Francais)

    @Test
    fun lisibleEnAnglais() = corriger(FixturesPersonneMasquee.vigiks(FixturesPersonneMasquee.LISIBLE), Mots.Anglais)

    @Test
    fun sansLeChampEnFrancais() = corriger(FixturesMonLot.MES_VIGIKS, Mots.Francais)

    @Test
    fun sansLeChampEnAnglais() = corriger(FixturesMonLot.MES_VIGIKS, Mots.Anglais)

    private companion object {
        const val BADGE = 11
        const val TELEPHONE = "06 39 98 00 01"
    }
}
