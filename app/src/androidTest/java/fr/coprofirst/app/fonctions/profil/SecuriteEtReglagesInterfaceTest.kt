// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.lignesDuTexteEntier
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Profil › Sécurité : « Passkeys » mène au site (#707) ; et les réglages se lisent en entier sur le plus petit téléphone. */
@RunWith(AndroidJUnit4::class)
class SecuriteEtReglagesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private val ouvertes = mutableListOf<String>()
    private val navigateur = object : UriHandler {
        override fun openUri(uri: String) {
            ouvertes += uri
        }
    }

    private fun securite(installation: Installation) = ecran.setContent {
        CompositionLocalProvider(LocalUriHandler provides navigateur) { ThemeCoproFirst { SectionSecurite(installation) {} } }
    }

    private fun passkeys() = ecran.onAllNodes(hasTestTag(ReperesProfil.PASSKEYS)).fetchSemanticsNodes().size

    @Test
    fun lesPasskeysSOuvrentAuProfilDuSite() {
        securite(residenceSimulee(url = "https://residence.exemple.test"))
        ecran.attendreTexte("Les passkeys s’ajoutent et se retirent sur le site")
        ecran.toucherTag(ReperesProfil.PASSKEYS)
        ecran.waitForIdle()
        assertEquals(listOf("https://residence.exemple.test/profil"), ouvertes)
    }

    @Test
    fun laDemonstrationNOffrePasDePasskeys() {
        securite(residenceSimulee(url = AdresseInstallation.DEMO.url))
        ecran.attendreTag(ReperesProfil.MOT_DE_PASSE)
        assertEquals(0, passkeys())
    }

    @Test
    fun uneResidenceSousLePlancherNOffrePasDePasskeys() {
        securite(residenceSimulee(contrat = "1.0.0"))
        ecran.attendreTag(ReperesProfil.MOT_DE_PASSE)
        assertEquals(0, passkeys())
    }

    /** Les trois choix de la langue et ceux du thème, sur 320 dp, au texte ordinaire puis au plus grand. */
    @Test
    fun lesChoixDeLaLangueEtDuThemeSeLisentEnEntier() {
        var echelle by mutableFloatStateOf(1f)
        val apparence = ServeurDeTest().use { it.apparence() }
        ecran.setContent { PetitTelephone(echelle, apparence) }
        listOf(1f, PLUS_GRAND_TEXTE).forEach { taille ->
            ecran.runOnUiThread { echelle = taille }
            ecran.waitForIdle()
            mapOf(
                ReperesLangue.CHOIX to listOf("Automatique", "Français", "English"),
                ReperesProfil.THEME to apparence.options.map { it.libelle },
            ).forEach { (choix, libelles) ->
                libelles.forEach { libelle ->
                    val lignes = ecran.onNode(hasText(libelle) and hasAnyAncestor(hasTestTag(choix)), useUnmergedTree = true)
                        .lignesDuTexteEntier(libelle, "$choix, texte ×$taille")
                    assertTrue("« $libelle » sur une ligne", lignes == 1)
                }
            }
        }
    }

    private fun preferences(contrat: String, effet: Boolean?): MutableList<String> {
        val envoyees = mutableListOf<String>()
        val ouvert = ServiceProfilApi(SessionOuverte(residenceSimulee(contrat = contrat), SessionsParHote()))
        val simule = object : ServiceProfil by ouvert {
            override suspend fun enregistrerPreferences(json: String, restreindre: Boolean) {
                envoyees += json
            }
        }
        val lu = effet?.let { compte.copy(regleAutresBatimentsMail = it) } ?: compte
        ecran.setContent { ThemeCoproFirst { FeuillePreferences(lu, simule, fermer = {}) {} } }
        ecran.attendreTag(ReperesPreferences.cle("mon_batiment_mail"))
        return envoyees
    }

    private fun cases(cle: String) = ecran.onAllNodes(hasTestTag(ReperesPreferences.cle(cle))).fetchSemanticsNodes().size

    private fun lignes(texte: String) = ecran.onAllNodes(hasText(texte), useUnmergedTree = true).fetchSemanticsNodes().size

    /** #733 : tue, la case garde sa valeur à l'enregistrement ; la cloche garde ses deux cases. */
    @Test
    fun laCaseCourrielSansEffetSeTaitEtGardeSaValeur() {
        val envoyees = preferences(AVEC_LA_REGLE, effet = false)
        assertEquals(0, cases("autres_batiments_mail"))
        assertEquals(1, cases("autres_batiments_app"))
        assertEquals(2, lignes("De mon ou mes bâtiments, et tous les documents publiés"))
        ecran.attendreTexte("son e-mail suit la première case")
        ecran.toucherTag(ReperesPreferences.ENREGISTRER)
        ecran.attendreTexte("Préférences enregistrées")
        assertTrue(envoyees.single(), "\"autres_batiments_mail\":true" in envoyees.single())
    }

    @Test
    fun laCaseCourrielSeMontreAuCompteOuElleAgit() {
        preferences(AVEC_LA_REGLE, effet = true)
        assertEquals(1, cases("autres_batiments_mail"))
        assertEquals(2, lignes("De mon ou mes bâtiments, et tous les documents publiés"))
    }

    /** Une installation plus ancienne ne sert pas le champ : l'écran reste celui d'avant. */
    @Test
    fun uneInstallationPlusAncienneGardeSesQuatreCases() {
        preferences(VERSION_CONTRAT_PLANCHER, effet = null)
        assertEquals(1, cases("autres_batiments_mail"))
        assertEquals(2, lignes("De mon ou mes bâtiments"))
    }

    /** Le compte de référence, et un service que personne n'appelle : aucun choix n'est touché. */
    private val compte = Serializer.kotlinxSerializationJson.decodeFromString<UserRead>(FixturesProfil.MOI)
    private val service = ServiceProfilApi(SessionOuverte(residenceSimulee(), SessionsParHote()))

    @Composable
    private fun PetitTelephone(echelle: Float, apparence: Apparence) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = echelle)) {
            ThemeCoproFirst {
                Box(Modifier.requiredWidth(LARGEUR_MINIMALE)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        SectionLangue(compte, service) {}
                        SectionApparence(apparence)
                    }
                }
            }
        }
    }

    private companion object {
        val LARGEUR_MINIMALE = 320.dp
        const val PLUS_GRAND_TEXTE = 2f
        val AVEC_LA_REGLE = VersionContrat.COURRIEL_AUTRES_BATIMENTS.toString()
    }
}
