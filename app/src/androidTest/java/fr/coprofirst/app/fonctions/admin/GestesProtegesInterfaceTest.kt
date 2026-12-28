// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.admin

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.NavigationEntree
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.entree.entrerDansLaResidence
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.navigation.ouvrirLaPageDePlus
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Les gestes de la fiche d'un compte que le serveur protège (#758), de l'entrée à la fiche : un rôle donné sous le mot de passe de
 * qui agit, le lien de qui n'en a pas, le nouveau nom à confirmer — et la fiche d'avant sur une installation plus ancienne.
 */
@RunWith(AndroidJUnit4::class)
class GestesProtegesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()

    /** Ce que la fiche a envoyé : la méthode, le chemin, le corps. */
    private val envois = CopyOnWriteArrayList<String>()

    @Volatile
    private var compte = FixturesUtilisateurs.NOM_CHANGE

    @Volatile
    private var sansMotDePasse = false

    @After
    fun fermer() = serveur.close()

    private fun moi() = FixturesProfil.MOI
        .replaceFirst("{", """{"sans_mot_de_passe": $sansMotDePasse, """)
        .replace(""""roles": ["propriétaire", "conseil_syndical"]""", """"roles": ["propriétaire", "admin"]""")
        .replace(""""acces_menu": ["tous", "resident", "cs", "cs-ou-aidant"]""", """"acces_menu": ["tous", "resident", "admin"]""")

    private fun ouvrirLaFiche() {
        serveur.serveur.dispatcher = repartiteur { methode, chemin, corps ->
            if (methode != "GET" && "/auth/login" !in chemin) envois += "$methode ${chemin.removePrefix("/api")} $corps"
            when {
                chemin.endsWith("/config") -> 200 to """{"site_nom": "Les Glycines", "version_contrat": "$VERSION_CONTRAT_PLANCHER"}"""
                chemin.endsWith("/auth/login") -> 200 to "{}"
                chemin.endsWith("/auth/me") -> 200 to moi()
                chemin.endsWith("/auth/mot-de-passe-oublie") -> 202 to "{}"
                chemin.endsWith("/admin/utilisateurs") -> 200 to "[$compte]"
                chemin.endsWith("/ajouter-role") && "un-secret" !in corps && "sous_preuve" in compte -> 403 to """{"detail": "$REFUS"}"""
                chemin.endsWith("/ajouter-role") -> 200 to FixturesUtilisateurs.USER
                methode == "PATCH" && chemin.endsWith("/admin/utilisateurs/11") -> {
                    compte = compte.replace(""""ancien_nom": "Camille FICTIF", """, "")
                    200 to FixturesUtilisateurs.USER
                }
                else -> 404 to """{"detail": "Introuvable."}"""
            }
        }
        ecran.setContent { NavigationEntree(serveur.apparence(), serveur.parcours()) }
        ecran.entrerDansLaResidence("residence.exemple.test", "Les Glycines")
        ecran.ouvrirLaPageDePlus(OngletsAdmin.PAGE)
        ecran.toucherTag(ReperesOnglets.onglet("utilisateurs"))
        ecran.attendreTag(ReperesAdmin.utilisateur(11))
    }

    @Test
    fun unRoleSousPreuveRedemandeLeMotDePasse() {
        ouvrirLaFiche()
        ecran.toucherTag(ReperesAdmin.utilisateur(11))
        ecran.toucherTag(ReperesAdmin.role("admin"))
        ecran.attendreTexte("Tous les administrateurs en seront prévenus par courriel.")
        ecran.onNodeWithTag(ReperesAdmin.FICHE_CONFIRMER).assertIsNotEnabled()

        ecran.onNodeWithTag(ReperesAdmin.FICHE_MOT_DE_PASSE).performTextInput("faux")
        ecran.onNodeWithTag(ReperesAdmin.FICHE_CONFIRMER).assertIsEnabled()
        ecran.toucherTag(ReperesAdmin.FICHE_CONFIRMER)
        // Refusé : la phrase du serveur dans la boîte restée ouverte, et le mot de passe se reprend.
        ecran.attendreTexte(REFUS)
        ecran.onNodeWithTag(ReperesAdmin.FICHE_MOT_DE_PASSE).assertIsDisplayed()
        ecran.onNodeWithTag(ReperesAdmin.FICHE_MOT_DE_PASSE).performTextReplacement("un-secret")
        ecran.toucherTag(ReperesAdmin.FICHE_CONFIRMER)
        ecran.attendreDisparitionTag(ReperesAdmin.FICHE_FERMER)
        ecran.attendreTexte("Rôle Admin ajouté à Camille EXEMPLE.")
        assertEquals(
            listOf("faux", "un-secret").map { """POST /admin/utilisateurs/11/ajouter-role {"role":"admin","mot_de_passe_actuel":"$it"}""" },
            envois.toList(),
        )
    }

    /** Un compte créé par Google ou Apple n'a pas de mot de passe à redonner : il reçoit de quoi en choisir un. */
    @Test
    fun quiNAPasDeMotDePasseRecoitLeLien() {
        sansMotDePasse = true
        ouvrirLaFiche()
        ecran.toucherTag(ReperesAdmin.utilisateur(11))
        ecran.toucherTag(ReperesAdmin.role("operateur"))
        ecran.attendreTag(ReperesAdmin.FICHE_RECEVOIR_LE_LIEN)
        assertFalse("pas de champ à remplir", existe(ReperesAdmin.FICHE_MOT_DE_PASSE))
        ecran.toucherTag(ReperesAdmin.FICHE_RECEVOIR_LE_LIEN)
        ecran.attendreTexte("Un lien vient de partir à camille@exemple.test.")
        ecran.onNodeWithTag(ReperesAdmin.FICHE_CONFIRMER).assertIsNotEnabled()
        assertEquals(listOf("""POST /auth/mot-de-passe-oublie {"email":"camille@exemple.test"}"""), envois.toList())
    }

    @Test
    fun leNouveauNomSeConfirme() {
        ouvrirLaFiche()
        ecran.attendreTexte("A changé de nom, avant : Camille FICTIF")
        ecran.toucherTag(ReperesAdmin.utilisateur(11))
        ecran.attendreQue("l'ancien nom, dans la liste et en tête de fiche") {
            ecran.onAllNodes(hasText("A changé de nom, avant : Camille FICTIF", substring = true)).fetchSemanticsNodes().size == 2
        }
        ecran.toucherTag(ReperesAdmin.FICHE_CONFIRMER_NOM)
        ecran.toucherTag(ReperesAdmin.FICHE_CONFIRMER)
        ecran.attendreDisparitionTag(ReperesAdmin.FICHE_FERMER)
        ecran.attendreTexte("Utilisateur mis à jour.")
        ecran.attendreDisparition(hasText("A changé de nom", substring = true))
        assertEquals(listOf("""PATCH /admin/utilisateurs/11 {"nom_confirme":true}"""), envois.toList())
    }

    @Test
    fun uneInstallationPlusAncienneGardeSaFiche() {
        compte = FixturesUtilisateurs.CAMILLE
        ouvrirLaFiche()
        assertFalse(ecran.onAllNodes(hasText("A changé de nom", substring = true)).fetchSemanticsNodes().isNotEmpty())
        ecran.toucherTag(ReperesAdmin.utilisateur(11))
        assertFalse(existe(ReperesAdmin.FICHE_CONFIRMER_NOM))
        ecran.toucherTag(ReperesAdmin.role("operateur"))
        ecran.attendreTag(ReperesAdmin.FICHE_CONFIRMER)
        assertFalse(existe(ReperesAdmin.FICHE_MOT_DE_PASSE))
        ecran.toucherTag(ReperesAdmin.FICHE_CONFIRMER)
        ecran.attendreQue("le rôle donné") { envois.isNotEmpty() }
        assertEquals(listOf("""POST /admin/utilisateurs/11/ajouter-role {"role":"operateur"}"""), envois.toList())
    }

    private fun existe(repere: String) = ecran.onAllNodes(hasTestTag(repere)).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        /** Une phrase de serveur inventée : l'app affiche celle qu'elle reçoit. */
        const val REFUS = "Refus d'essai : ce mot de passe n'est pas le bon."
    }
}
