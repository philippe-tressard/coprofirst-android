// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ActiviteAccueil
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #698 : « Se connecter avec une passkey » par le navigateur, sur un appareil qui ne sait pas la présenter
 * (Android 13 et moins, simulé : l'émulateur est plus récent) — le bouton, ou ce qui le permettrait ; et
 * l'adresse de retour, que le système mène à l'app.
 */
@RunWith(AndroidJUnit4::class)
class PasskeyParNavigateurInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private val aJour = residenceSimulee()
    private val gestes = mutableListOf<Any>()
    private var reconnue by mutableStateOf(aJour)
    private val parcours = object : ActionsEntree by ActionsEntree.Inertes {
        override val navigateur = object : ActionsNavigateur {
            override fun seConnecter(moyen: MoyenNavigateur) { gestes += moyen }
            override fun relireLaResidence() {
                gestes += "relire"
                reconnue = aJour
            }
            override fun allerA(adresse: AdresseInstallation) { gestes += adresse }
        }
    }

    private fun montrer(installation: Installation, offert: MoyenNavigateur?) {
        val faux = object : NavigateurDeConnexion {
            override val moyen = offert
            override fun ouvrir(page: PageNavigateur) = Unit
        }
        reconnue = installation
        ecran.setContent {
            CompositionLocalProvider(LocalNavigateurDeConnexion provides faux) {
                ThemeCoproFirst { ParPasskey(EtatEntree(reconnue = reconnue), parcours, parLAppareil = false) }
            }
        }
    }

    @Test
    fun leBoutonPasseParLeNavigateur() {
        montrer(aJour, MoyenNavigateur.Lien)
        ecran.toucherTag(Reperes.PASSKEY)
        ecran.runOnIdle { assertEquals(listOf<Any>(MoyenNavigateur.Lien), gestes) }
    }

    /** Connue d'avant cette version de l'app : son contrat gardé tairait la passkey, il se relit (#724). */
    @Test
    fun uneResidenceAuContratGardeTropAncienSeRelit() {
        montrer(residenceSimulee(contrat = "1.0.0"), MoyenNavigateur.Onglet)
        ecran.attendreTag(Reperes.PASSKEY)
        ecran.runOnIdle { assertEquals(listOf<Any>("relire"), gestes) }
    }

    @Test
    fun sansNavigateurQuiRendeLaMainLeGesteNeSOffrePas() {
        montrer(aJour, offert = null)
        ecran.onNodeWithTag(Reperes.PASSKEY).assertDoesNotExist()
        ecran.onNodeWithText("mettez à jour votre navigateur", substring = true).assertExists()
    }

    @Test
    fun unSecondNomProposeLAdresseDeclaree() {
        montrer(aJour.copy(adresseDeclaree = "https://autre.exemple.test"), MoyenNavigateur.Onglet)
        ecran.onNodeWithTag(Reperes.PASSKEY).assertDoesNotExist()
        ecran.toucherTexte("Utiliser cette adresse")
        ecran.runOnIdle { assertEquals(listOf<Any>(AdresseInstallation.normaliser("autre.exemple.test")!!), gestes) }
    }

    /** Le manifeste INSTALLÉ : le retour a son filtre, et ceux des liens ne s'y croisent pas. */
    @Test
    fun lAppRecoitLeRetourEtSesLiensDAujourdhui() {
        val contexte = InstrumentationRegistry.getInstrumentation().targetContext
        fun recoit(adresse: String) = contexte.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, adresse.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(contexte.packageName), 0,
        ).any { it.activityInfo.name == ActiviteAccueil::class.java.name }
        for (lien in listOf(DemandeNavigateur.ADRESSE_RETOUR + "#code=a", "https://demo.coprofirst.fr/tickets/12", "https://5hostachy.fr/auth/connexion", "https://demo.coprofirst.fr/espace-cs/materiel#objet-12")) {
            assertTrue(lien, recoit(lien))
        }
        for (autre in listOf("https://coprofirst.fr/", "https://coprofirst.fr/tickets/12", "https://demo.coprofirst.fr/app/retour", "https://5hostachy.fr/auth/connexion-app", "https://demo.coprofirst.fr/espace-cs", "https://demo.coprofirst.fr/espace-cs/materiel/x")) {
            assertTrue("reste au navigateur : $autre", !recoit(autre))
        }
    }
}
