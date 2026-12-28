// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.navigation.FixturesMoyens
import fr.coprofirst.app.navigation.MoyenDEntree
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Après une réinitialisation du mot de passe (#758) : ce qui ouvre encore le compte se garde ou se retire, ligne par ligne, rien de
 * choisi d'avance ; un refus garde les réponses ; « Plus tard » laisse entrer.
 */
@RunWith(AndroidJUnit4::class)
class MoyensDEntreeInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()
    private val reponses = CopyOnWriteArrayList<String>()

    @Volatile
    private var aRevoir = true
    private val passkey = MoyenDEntree(MoyenDEntree.Genre.Passkey, 3, "Téléphone d'essai", null)
    private val google = MoyenDEntree(MoyenDEntree.Genre.Compte, 3, "Google", null)

    @After
    fun fermer() = serveur.close()

    private fun entrer() {
        serveur.serveur.dispatcher = repartiteur { _, chemin, corps ->
            when {
                chemin.endsWith("/config") -> 200 to """{"site_nom": "Les Glycines", "version_contrat": "$VERSION_CONTRAT_PLANCHER"}"""
                chemin.endsWith("/auth/login") -> 200 to "{}"
                chemin.endsWith("/auth/me") -> 200 to FixturesMoyens.compte(aRevoir)
                chemin.endsWith("/auth/passkeys") -> 200 to FixturesMoyens.PASSKEYS
                chemin.endsWith("/auth/identites") -> 200 to FixturesMoyens.IDENTITES
                chemin.endsWith("/auth/moyens-d-entree/revue") -> {
                    reponses += corps
                    if ("un-secret" in corps) {
                        aRevoir = false
                        200 to FixturesMoyens.compte(aRevoir = false)
                    } else {
                        403 to """{"detail": "$REFUS"}"""
                    }
                }
                chemin.endsWith("/flux") -> 200 to ServeurDeTest.FIL_VIDE
                else -> 404 to """{"detail": "Introuvable."}"""
            }
        }
        ecran.setContent { NavigationEntree(serveur.apparence(), serveur.parcours()) }
        ecran.entrerDansLaResidence("residence.exemple.test", "Les Glycines")
    }

    @Test
    fun chaqueLigneSeGardeOuSeRetire() {
        entrer()
        ecran.attendreTexte("Ce qui ouvre votre compte")
        ecran.attendreTexte("Passkey « Téléphone d'essai »")
        ecran.attendreTexte("Dernière connexion :")
        ecran.attendreTexte("Compte Google")
        ecran.attendreTexte("Pas encore utilisé")
        for (moyen in listOf(passkey, google)) for (garder in listOf(true, false)) {
            ecran.onNodeWithTag(ReperesMoyens.reponse(moyen, garder)).assertIsNotSelected()
        }
        ecran.toucherTag(ReperesMoyens.reponse(passkey, true))
        ecran.amenerTag(ReperesMoyens.MOT_DE_PASSE).performTextInput("faux")
        ecran.amenerTag(ReperesMoyens.ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTag(ReperesMoyens.reponse(google, false))
        ecran.amenerTag(ReperesMoyens.ENREGISTRER).assertIsEnabled()
        ecran.toucherTag(ReperesMoyens.ENREGISTRER)

        ecran.attendreTexte(REFUS)
        ecran.amenerTag(ReperesMoyens.reponse(passkey, true)).assertIsSelected()
        ecran.amenerTag(ReperesMoyens.reponse(google, false)).assertIsSelected()
        ecran.amenerTag(ReperesMoyens.MOT_DE_PASSE).performTextReplacement("un-secret")
        ecran.toucherTag(ReperesMoyens.ENREGISTRER)
        ecran.attendreTexte("Vos réponses sont enregistrées.")
        ecran.attendreDisparitionTag(ReperesMoyens.TITRE)
        assertEquals(
            listOf("faux", "un-secret").map {
                """{"mot_de_passe":"$it","garder":[{"genre":"passkey","id":3}],"retirer":[{"genre":"identite","id":3}]}"""
            },
            reponses.toList(),
        )
    }

    @Test
    fun plusTardLaisseEntrerSansRepondre() {
        entrer()
        ecran.attendreTag(ReperesMoyens.TITRE)
        assertFalse("la porte se remet : pas de déconnexion à sa place", existe(ReperesPorte.DECONNECTER))
        ecran.toucherTag(ReperesPorte.PLUS_TARD)
        ecran.attendreDisparitionTag(ReperesMoyens.TITRE)
        ecran.attendreTexte("Rien de neuf")
        assertEquals(emptyList<String>(), reponses.toList())
    }

    @Test
    fun rienARevoirLaResidenceSOuvre() {
        aRevoir = false
        entrer()
        ecran.attendreTexte("Rien de neuf")
        assertFalse(existe(ReperesMoyens.TITRE))
    }

    private fun existe(repere: String) = ecran.onAllNodes(hasTestTag(repere)).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        /** Une phrase de serveur inventée : l'app affiche celle qu'elle reçoit. */
        const val REFUS = "Refus d'essai : ce mot de passe n'est pas le bon."
    }
}
