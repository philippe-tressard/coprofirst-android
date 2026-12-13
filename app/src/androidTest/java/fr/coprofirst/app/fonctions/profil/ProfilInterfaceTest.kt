// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.commun.REPERE_CONFIRMER_SORTIE
import fr.coprofirst.app.commun.Roles
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.lignesDuTexteEntier
import fr.coprofirst.app.commun.toucherDescription
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.NavigationEntree
import fr.coprofirst.app.entree.REPERE_AVIS_SORTIE
import fr.coprofirst.app.entree.entrerDansLaResidence
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.ouvrirLaPageDePlus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plus › Profil, comme l'iOS (`SuppressionCompteUITests`) : la demande de suppression du
 * compte depuis l'app — ce qui sera effacé dit d'abord, le mot de passe exigé, la phrase
 * du serveur sur un refus, la demande retirable. Contre un serveur local en HTTPS, qui
 * refuse le mot de passe « refuse » comme le ferait le vrai.
 */
@RunWith(AndroidJUnit4::class)
class ProfilInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()

    /** La demande en cours, côté serveur. */
    @Volatile
    private var demandeOuverte = false
    private val motsDePasseRecus = mutableListOf<String>()
    private val saisies = mutableListOf<String>()

    /** #177 : le serveur ne répond pas à la déconnexion. */
    @Volatile
    private var logoutInjoignable = false
    private val nomsDemandes = mutableListOf<Int>()

    /** #324 : l'export des statistiques refusé par le serveur, tant que ce drapeau est levé. */
    @Volatile
    private var exportRefuse = false

    private fun JsonObject.texte(cle: String) = (this[cle] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private val residence = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val chemin = request.url.encodedPath
            return when {
                chemin.endsWith("/config") -> json(200, """{"site_nom": "Les Glycines"}""")
                chemin.endsWith("/auth/logout") && logoutInjoignable -> json(503, "{}")
                chemin.endsWith("/auth/login") || chemin.endsWith("/auth/logout") -> json(200, "{}")
                chemin.endsWith("/auth/me") -> {
                    val corps = request.body?.utf8().orEmpty()
                    if (request.method == "PATCH") synchronized(saisies) { saisies += corps }
                    // #324 : un prénom que le serveur refuse, pour la phrase du refus.
                    if ("Refusé" in corps) json(400, REFUS_IDENTITE) else json(200, FixturesProfil.MOI)
                }
                chemin.endsWith("/auth/change-password") -> if ("\"mauvais\"" in request.body?.utf8().orEmpty()) {
                    json(400, REFUS_MOT_DE_PASSE)
                } else {
                    MockResponse.Builder().code(204).build()
                }
                chemin.endsWith("/auth/me/demande-modification") ->
                    if ("refuse" in request.body?.utf8().orEmpty()) json(400, REFUS_DEMANDE) else json(201, DEMANDE_MODIFICATION)
                chemin.endsWith("/auth/me/telemetrie") -> if (exportRefuse) json(400, REFUS_EXPORT) else json(200, """{"pages": []}""")
                chemin.endsWith("/auth/demande-suppression") -> suppression(request)
                chemin.endsWith("/noms/affiche") -> {
                    synchronized(nomsDemandes) { nomsDemandes += 1 }
                    val saisi = Json.parseToJsonElement(request.body?.utf8().orEmpty()).jsonObject
                    val nom = listOf(saisi.texte("prenom"), saisi.texte("nom").uppercase()).filter { it.isNotEmpty() }.joinToString(" ")
                    json(200, """{"nom_affiche": "$nom"}""")
                }
                else -> json(404, """{"detail": "Introuvable."}""")
            }
        }
    }

    private fun suppression(request: RecordedRequest): MockResponse = when (request.method) {
        "POST" -> {
            val corps = request.body?.utf8().orEmpty()
            synchronized(motsDePasseRecus) { motsDePasseRecus += corps }
            if ("\"refuse\"" in corps) {
                json(400, FixturesProfil.MOT_DE_PASSE_INCORRECT)
            } else {
                demandeOuverte = true
                json(201, FixturesProfil.DEMANDE)
            }
        }
        "DELETE" -> {
            demandeOuverte = false
            MockResponse.Builder().code(204).build()
        }
        else -> json(200, if (demandeOuverte) FixturesProfil.ETAT_AVEC_DEMANDE else FixturesProfil.ETAT_SANS_DEMANDE)
    }

    private fun json(code: Int, corps: String) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(corps).build()

    @Before
    fun ouvrirLeProfil() {
        serveur.serveur.dispatcher = residence
        val parcours = serveur.parcours()
        ecran.setContent { NavigationEntree(serveur.apparence(), parcours) }
        ecran.entrerDansLaResidence("residence.exemple.test", "Les Glycines")
        ecran.ouvrirLaPageDePlus("profil")
        ecran.attendreTexte("Camille EXEMPLE")
    }

    @After
    fun fermer() = serveur.close()

    @Test
    fun leProfilDitLaResidenceEtLeStatutServis() {
        ecran.attendreTexte("Bât. A, T3, 2ème")
        ecran.attendreTexte("Copropriétaire résident")
        ecran.attendreTexte("Conseil syndical")
    }

    /**
     * #431 : « Mes appareils › Mes TV » ne paraît qu'à une installation qui sert la TV du compte
     * (contrat 2.18.0) ; celle-ci ne dit pas son contrat : rien ne s'offre.
     */
    @Test
    fun sansLeContratDesTVMesTVNeParaitPas() {
        ecran.attendreTag(ReperesProfil.THEME)
        assertTrue(
            "Mes TV offert sans le contrat 2.18.0",
            ecran.onAllNodes(hasTestTag(ReperesTelevisions.PROFIL), useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
    }

    /** Le thème de l'appareil se choisit au Profil ; la sortie y est, et se confirme. */
    @Test
    fun leThemeSeChoisitEtLaSortieSeConfirme() {
        ecran.toucherTag(ReperesProfil.theme("sombre"))
        ecran.toucherTag(ReperesProfil.DECONNECTER)
        ecran.toucherTag(REPERE_CONFIRMER_SORTIE)
        ecran.attendreTexte("Connectez-vous à votre espace")
    }

    @Test
    fun laDemandeSeFaitAvecLeMotDePasseEtSeRetire() {
        ecran.toucherTag(ReperesProfil.SUPPRESSION_DEMANDER)

        // La feuille dit ce qui sera effacé (phrases servies) avant de demander quoi que ce soit.
        ecran.attendreTexte("Ancien résident")
        ecran.onNodeWithTag(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER).assertIsNotEnabled()

        // Un mot de passe refusé par le serveur : sa phrase, la feuille reste.
        val motDePasse = ecran.onNodeWithTag(ReperesProfil.FEUILLE_SUPPRESSION_MOT_DE_PASSE)
        motDePasse.performTextInput("refuse")
        ecran.toucherTag(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER)
        ecran.attendreTexte("Mot de passe incorrect.")

        // Le bon mot de passe : la demande part, la feuille se ferme, on peut la retirer.
        motDePasse.performTextClearance()
        motDePasse.performTextInput("secret")
        ecran.toucherTag(ReperesProfil.FEUILLE_SUPPRESSION_CONFIRMER)
        ecran.attendreTexte("Un accusé de réception vous est adressé.")
        ecran.amenerTag(ReperesProfil.SUPPRESSION_RETIRER)
        assertTrue(ecran.onAllNodes(hasTestTag(ReperesProfil.SUPPRESSION_DEMANDER)).fetchSemanticsNodes().isEmpty())
        assertTrue("le mot de passe est parti, au serveur local seul", motsDePasseRecus.size == 2)

        // Retirée : le compte est conservé, le geste revient.
        ecran.toucherTag(ReperesProfil.SUPPRESSION_RETIRER)
        ecran.attendreTexte("votre compte est conservé")
        ecran.amenerTag(ReperesProfil.SUPPRESSION_DEMANDER)
    }

    /** #47 : un nouveau mot de passe trop court se dit avant l'envoi, à la longueur du serveur. */
    @Test
    fun unMotDePasseTropCourtSeDitAvantLEnvoi() {
        ecran.toucherTag(ReperesProfil.MOT_DE_PASSE)
        ecran.onNodeWithTag(ReperesProfil.MOT_DE_PASSE_ACTUEL).performTextInput("ancien")
        ecran.onNodeWithTag(ReperesProfil.MOT_DE_PASSE_NOUVEAU).performTextInput("court")
        ecran.attendreTexte("caractères au minimum")
        ecran.onNodeWithTag(ReperesProfil.MOT_DE_PASSE_MODIFIER).assertIsNotEnabled()
    }

    /** #47 : la saisie d'une affaire se choisit au Profil, part sur le compte, et la pastille suit. */
    @Test
    fun laSaisieDUneAffaireSeChoisitSurLeCompte() {
        ecran.toucherTag("profil.saisie.complete")
        ecran.waitUntil(DELAI_MS) { synchronized(saisies) { saisies.any { "\"saisie_affaire\":\"complete\"" in it.replace(" ", "") } } }
        ecran.onNodeWithTag("profil.saisie.complete").assertIsSelected()
    }

    /**
     * #470, #479 : la langue se choisit au Profil et part sur le compte. Le compte n'a rien choisi :
     * « Automatique » est cochée ; Français part `"fr"`, Automatique repart `""` — le champ VIDE,
     * pas omis : c'est ce qui rend le choix à l'appareil (coprofirst#3301). Le drapeau décore :
     * la pastille ne se lit que par son nom.
     */
    @Test
    fun laLangueSeChoisitSurLeCompte() {
        ecran.onNodeWithTag(ReperesLangue.option("auto")).assertIsSelected()
        val francais = ecran.onNodeWithTag(ReperesLangue.option("fr")).fetchSemanticsNode().config
        assertEquals(listOf("Français"), francais[SemanticsProperties.ContentDescription])
        assertEquals("Français", francais[SemanticsProperties.Text].joinToString { it.text })
        ecran.toucherTag(ReperesLangue.option("fr"))
        ecran.waitUntil(DELAI_MS) { synchronized(saisies) { saisies.any { "\"langue\":\"fr\"" in it.replace(" ", "") } } }
        ecran.onNodeWithTag(ReperesLangue.option("fr")).assertIsSelected()
        ecran.toucherTag(ReperesLangue.option("auto"))
        ecran.waitUntil(DELAI_MS) { synchronized(saisies) { saisies.any { "\"langue\":\"\"" in it.replace(" ", "") } } }
        ecran.onNodeWithTag(ReperesLangue.option("auto")).assertIsSelected()
    }

    /**
     * #47 : « Ce que j'affiche » dit ce qui n'a jamais été réglé, et « Enregistrer » envoie
     * toutes les clés — celle qu'on vient de décocher, celle déjà réglée, les défauts.
     */
    @Test
    fun ceQueJAfficheSeRegleEtSEnregistre() {
        ecran.toucherTag(ReperesPreferences.OUVRIR)
        ecran.attendreTexte("N'afficher que les contenus")
        assertTrue(ecran.onAllNodesWithText("réglage par défaut").fetchSemanticsNodes().size == 3)
        ecran.toucherTag(ReperesPreferences.cle("mon_batiment_mail"))
        ecran.toucherTag(ReperesPreferences.ENREGISTRER)
        ecran.attendreTexte("Préférences enregistrées")
        val envoye = synchronized(saisies) { saisies.last() }.replace(" ", "")
        assertTrue(envoye, "mon_batiment_mail\\\":false" in envoye)
        assertTrue(envoye, "autres_batiments_mail\\\":true" in envoye)
        assertTrue(envoye, "\"restreindre_a_mes_batiments\":false" in envoye)
        ecran.onAllNodesWithText("réglage par défaut").assertCountEquals(0)
    }

    /**
     * #47 : sous le prénom et le nom, le nom tel qu'il sera affiché, rendu par le serveur —
     * celui du compte d'emblée, sans le redemander ; la saisie changée, celui de la saisie.
     */
    @Test
    fun leNomAfficheSuitLaSaisieDeLIdentite() {
        ecran.toucherTag(ReperesProfil.MODIFIER_IDENTITE)
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasTestTag(REPERE_NOM) and hasText("Camille EXEMPLE", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("le nom du compte ne se redemande pas", synchronized(nomsDemandes) { nomsDemandes.isEmpty() })
        ecran.onNodeWithTag(ReperesProfil.IDENTITE_PRENOM).performTextClearance()
        ecran.onNodeWithTag(ReperesProfil.IDENTITE_PRENOM).performTextInput("Dominique")
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasTestTag(REPERE_NOM) and hasText("Dominique EXEMPLE", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    /**
     * #324 : « Informations personnelles » : un refus du serveur dit sa phrase et garde la
     * feuille ; enregistrées, la feuille se ferme et le profil le dit.
     */
    @Test
    fun lIdentiteSEnregistreOuDitLeRefusDuServeur() {
        ecran.toucherTag(ReperesProfil.MODIFIER_IDENTITE)
        val prenom = ecran.onNodeWithTag(ReperesProfil.IDENTITE_PRENOM)
        prenom.performTextClearance()
        prenom.performTextInput("Refusé")
        ecran.toucherTag(ReperesProfil.IDENTITE_ENREGISTRER)
        ecran.attendreTexte("Ce prénom n'est pas accepté.")
        prenom.performTextClearance()
        prenom.performTextInput("Dominique")
        ecran.toucherTag(ReperesProfil.IDENTITE_ENREGISTRER)
        ecran.attendreTexte("Profil mis à jour")
        assertTrue(synchronized(saisies) { saisies.any { "Dominique" in it } })
    }

    /** #324 : « Modifier le mot de passe » : le refus du serveur se dit, puis le changement réussi se confirme. */
    @Test
    fun leMotDePasseSeChangeOuDitLeRefusDuServeur() {
        ecran.toucherTag(ReperesProfil.MOT_DE_PASSE)
        val actuel = ecran.onNodeWithTag(ReperesProfil.MOT_DE_PASSE_ACTUEL)
        actuel.performTextInput("mauvais")
        ecran.onNodeWithTag(ReperesProfil.MOT_DE_PASSE_NOUVEAU).performTextInput(NOUVEAU_MOT_DE_PASSE)
        ecran.onNodeWithTag(ReperesProfil.MOT_DE_PASSE_CONFIRMATION).performTextInput(NOUVEAU_MOT_DE_PASSE)
        ecran.toucherTag(ReperesProfil.MOT_DE_PASSE_MODIFIER)
        ecran.attendreTexte("Mot de passe actuel incorrect.")
        actuel.performTextClearance()
        actuel.performTextInput("ancien")
        ecran.toucherTag(ReperesProfil.MOT_DE_PASSE_MODIFIER)
        ecran.attendreTexte("Mot de passe modifié")
    }

    /**
     * #324 : la demande de modification : le refus du serveur se dit sous le bouton ; la
     * demande partie, il s'efface et la réussite se dit.
     */
    @Test
    fun laDemandeDeModificationPartOuDitLeRefusDuServeur() {
        ecran.toucherTag(ReperesProfil.DEMANDE_MODIFICATION)
        ecran.toucherTag(ReperesProfil.DEMANDE_STATUT)
        ecran.toucherTexte(Roles.statut("locataire").libelle)
        val motif = ecran.onNodeWithTag(ReperesProfil.DEMANDE_MOTIF)
        motif.performTextInput("refuse")
        ecran.toucherTag(ReperesProfil.DEMANDE_ENVOYER)
        ecran.attendreTexte("Une demande est déjà en attente.")
        motif.performTextClearance()
        motif.performTextInput("Changement de bail")
        ecran.toucherTag(ReperesProfil.DEMANDE_ENVOYER)
        ecran.attendreTexte("Demande envoyée au conseil syndical")
        ecran.onAllNodesWithText("Une demande est déjà en attente.").assertCountEquals(0)
    }

    /** #324 : l'export des statistiques : le refus du serveur se dit, puis l'export prêt se partage. */
    @Test
    fun lExportSePrepareOuDitLeRefusDuServeur() {
        exportRefuse = true
        ecran.toucherTag(ReperesProfil.DROITS_EXPORTER)
        ecran.attendreTexte("L'export n'est pas disponible.")
        exportRefuse = false
        ecran.toucherTag(ReperesProfil.DROITS_EXPORTER)
        ecran.attendreTexte("Export prêt.")
        ecran.amenerTag(ReperesProfil.DROITS_PARTAGER)
    }

    /** #177 : une déconnexion sans réponse du serveur se dit sur la connexion, sans empêcher d'en sortir. */
    @Test
    fun uneDeconnexionSansReponseLeDitSurLaConnexion() {
        logoutInjoignable = true
        ecran.toucherTag(ReperesProfil.DECONNECTER)
        ecran.toucherTag(REPERE_CONFIRMER_SORTIE)
        ecran.waitUntil(DELAI_MS) { ecran.onAllNodes(hasTestTag(REPERE_AVIS_SORTIE)).fetchSemanticsNodes().isNotEmpty() }
        ecran.attendreTexte("Le serveur n'a pas répondu")
    }

    /**
     * #419, comme coprofirst-ios#437 : le titre d'une feuille du Profil est dans le contenu
     * (`EnTeteDeFormulaire`), annoncé comme titre, et se lit en entier ; la barre n'en a plus.
     * Le plus grand texte ne se pose pas ici : une feuille (`Dialog`) a sa propre fenêtre, qui
     * tient sa densité de l'appareil. Le passage à la ligne de `EnTeteDeFormulaire` à ×2 se
     * prouve par la porte du mot de passe temporaire (`MotDePasseTemporaireInterfaceTest`).
     */
    @Test
    fun lesTitresDesFeuillesSeLisentEnEntier() {
        for ((ouvrir, titre) in listOf(ReperesProfil.MODIFIER_IDENTITE to "Informations personnelles", ReperesProfil.DEMANDE_MODIFICATION to "Demande de modification")) {
            ecran.toucherTag(ouvrir)
            ecran.waitForIdle()
            val enTete = hasText(titre) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
            ecran.onNode(enTete).apply { assertExists("« $titre » annoncé comme titre") }.lignesDuTexteEntier(titre, "texte par défaut")
            ecran.toucherDescription("Annuler")
            ecran.waitForIdle()
            assertEquals("la feuille fermée", 0, ecran.onAllNodes(enTete).fetchSemanticsNodes().size)
        }
    }

    private companion object {
        const val REPERE_NOM = "profil.identite.nom-affiche"
        const val NOUVEAU_MOT_DE_PASSE = "correct-cheval-pile-agrafe"
        const val REFUS_IDENTITE = """{"detail": "Ce prénom n'est pas accepté."}"""
        const val REFUS_MOT_DE_PASSE = """{"detail": "Mot de passe actuel incorrect."}"""
        const val REFUS_DEMANDE = """{"detail": "Une demande est déjà en attente."}"""
        const val REFUS_EXPORT = """{"detail": "L'export n'est pas disponible."}"""
        const val DEMANDE_MODIFICATION =
            """{"id": 3, "utilisateur_id": 7, "statut_souhaite": "locataire", "statut_demande": "en_attente", "cree_le": "2026-11-24T09:00:00"}"""
        const val DELAI_MS = 10_000L
    }
}
