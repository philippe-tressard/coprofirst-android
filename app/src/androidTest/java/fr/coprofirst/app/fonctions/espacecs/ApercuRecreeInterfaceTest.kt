// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.ReperesApercu
import fr.coprofirst.app.commun.acces.DemandesSimulees
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.demandes.ReperesDemandes
import fr.coprofirst.app.navigation.OngletVise
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** #823 : l'aperçu qu'on relit avant d'envoyer, puis l'activité recréée, la vraie : il revient, sur le même envoi. */
@RunWith(AndroidJUnit4::class)
class ApercuRecreeInterfaceTest {
    @get:Rule
    val ecran = createEmptyComposeRule()
    private val demandes = DemandesSimulees()
    private val conseil = ResidenceSimuleeCS().also { it.demandes = demandes }
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = conseil::repondre) }
    private val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines"))

    @After
    fun fermer() = serveur.close()

    private fun montrer(activite: ComponentActivity) = activite.setContent {
        ThemeCoproFirst { EcranEspaceCS(contexteEspaceCS(session).copy(ongletVise = OngletVise("badges", null))) }
    }

    private fun recreer(ouvrirLApercu: () -> Unit, suite: () -> Unit) = ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        scenario.onActivity(::montrer)
        ouvrirLApercu()
        ecran.attendreTag(ReperesApercu.canal(0))
        scenario.recreate()
        scenario.onActivity(::montrer)
        ecran.attendreTag(ReperesApercu.canal(0))
        assertEquals("rien ne part sans confirmer", emptyList<String>(), demandes.envois)
        suite()
    }

    @Test
    fun leStockQuOnRelisaitSEnvoie() = recreer({ ecran.toucherTag(ReperesDemandes.STOCK_ENVOYER) }) {
        ecran.toucherTag(ReperesDemandes.APERCU)
        ecran.attendreTexte("Stock envoyé au syndic")
        assertEquals(listOf("État du stock"), demandes.envois)
    }

    /** Le montant saisi, que la demande n'a pas encore : celui qu'on a relu est celui qui part. */
    @Test
    fun laFacturationQuOnRelisaitGardeSonMontant() {
        demandes.suite = listOf("facturation")
        val id = demandes.demander()
        recreer({
            ecran.toucherTag(ReperesDemandes.carte(id))
            ecran.amenerTag(ReperesDemandes.geste("montant")).performTextReplacement("31,50")
            ecran.toucherTag(ReperesDemandes.geste("facturation.relire"))
        }) {
            ecran.toucherTag(ReperesDemandes.APERCU)
            ecran.attendreTexte("Demande terminée")
            assertEquals(listOf("Badge à facturer", "Votre badge"), demandes.envois)
            val facture = conseil.recues.single { it.startsWith("POST") && "factur" in it && "apercu" !in it }
            assertEquals(facture, true, "3150" in facture)
        }
    }
}
