// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #712 (coprofirst#4067) : un lot n'est dit vacant, ou occupé, qu'une fois ses baux LUS. La réponse des baux est retenue,
 * les lots déjà servis, puis rendue ou refusée : l'écran n'affirme rien avant elle, et son refus se dit.
 */
@RunWith(AndroidJUnit4::class)
class BauxIllisiblesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    // Seuls les baux disent ici qui occupe un lot : aucun locataire sans bail.
    private val residence = ResidenceSimulee(moi = FixturesMonLot.moiBailleur).apply { retours.sansBail = "[]" }
    private val bauxRendus = CountDownLatch(1)
    private val bauxDemandes = CountDownLatch(1)
    private val lotsServis = CountDownLatch(1)

    // La retenue est dans le test, hors de `ResidenceSimulee.repondre`, qui sert une requête à la fois : les lots attendraient aussi.
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur { methode, chemin, corps ->
            if (chemin.endsWith("/bailleur/mes-baux")) {
                bauxDemandes.countDown()
                bauxRendus.await(ATTENTE_S, TimeUnit.SECONDS)
            }
            residence.repondre(methode, chemin, corps).also { if (chemin.endsWith("/lots/mes-lots")) lotsServis.countDown() }
        }
    }

    @After
    fun fermer() {
        bauxRendus.countDown()
        serveur.close()
    }

    /** L'écran ouvert, ses lots servis et ses baux encore attendus : rien n'est affirmé d'un lot. */
    private fun ouvrirSansLesBaux() {
        ecran.ouvrirMesLots(serveur)
        ecran.attendreQue("les lots servis, les baux demandés") { lotsServis.count == 0L && bauxDemandes.count == 0L }
        ecran.waitForIdle()
        rienNEstAffirme()
    }

    private fun rienNEstAffirme() = listOf("Vacant", "Occupé", "Lots vacants", "Aucun bail").forEach {
        ecran.onAllNodesWithText(it, substring = true).assertCountEquals(0)
    }

    @Test
    fun desBauxRefusesSeDisentSansLotVacant() {
        residence.mesBaux = null
        ouvrirSansLesBaux()
        bauxRendus.countDown()
        ecran.attendre(hasText("Bât. A / Logement 21 (lot 15)") and isHeading())
        rienNEstAffirme()
        ecran.attendreTexte(ERREUR)
        listOf("location", "badges").forEach { onglet ->
            ecran.toucherTag(ReperesMonLot.onglet(onglet))
            ecran.attendreTexte(ERREUR)
            rienNEstAffirme()
        }
    }

    @Test
    fun desBauxLusDisentLeLotOccupeEtLesVacants() {
        ouvrirSansLesBaux()
        bauxRendus.countDown()
        ecran.attendreTexte("Occupé")
        ecran.attendreTexte("Lots vacants (2)")
        ecran.onAllNodesWithText(ERREUR).assertCountEquals(0)
    }

    private companion object {
        const val ERREUR = "Erreur de chargement des baux"
        const val ATTENTE_S = 30L
    }
}
