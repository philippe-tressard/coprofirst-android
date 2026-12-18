// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.ChaineGardee
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.validations.ReperesValidations
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.profil.AccesSimules
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.PagesParDefaut
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L'Espace conseil syndical (#24) à l'écran, comme l'iOS (`EspaceCSUITests`) : les
 * onglets du site, dans son ordre ; approuver un compte en nouvel arrivant, accepter une
 * commande avec le code remis, chercher un badge — contre la résidence simulée, servie en
 * HTTPS à l'app par son vrai client. Les repères sont les identifiants de l'iOS.
 */
@RunWith(AndroidJUnit4::class)
class EspaceCSInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply {
        serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre)
    }

    /** Le menu affiché ; un test le remonte face à un autre contrat (`monter`, coprofirst#3702). */
    private var contexte by mutableStateOf<ContexteDeMenu?>(null)

    @Before
    fun ouvrir() {
        monter()
        ecran.setContent { ThemeCoproFirst { contexte?.let { key(it.session) { EcranEspaceCS(it) } } } }
    }

    /** La session et le menu, face à une résidence qui sert `contrat` (le plancher, par défaut). */
    private fun monter(contrat: String = VERSION_CONTRAT_PLANCHER) {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat))
        contexte = ContexteDeMenu(
            page = PagesParDefaut.toutes.first { it.id == "espace-cs" },
            session = session,
            droits = DroitsOnglet.depuis(listOf("conseil_syndical"), null, "copropriétaire_résident", estModerateur = true, accesMenu = AccesSimules.CONSEIL),
            sortie = object : GestesDeSortie {
                override fun deconnecter() = Unit
                override fun oublierTout() = Unit
            },
            apparence = Apparence(object : ChaineGardee {
                override fun lire(): String? = null
                override fun ecrire(valeur: String) = Unit
            }),
            barre = BarreDuHaut(),
        )
    }

    @After
    fun fermer() = serveur.close()

    /** Une pastille de choix : touchée par le geste commun, puis attendue retenue. */
    private fun retenir(repere: String) {
        val retenue = { ecran.onAllNodes(hasTestTag(repere) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        if (!retenue()) ecran.toucherTag(repere)
        ecran.waitUntil(DELAI_MS, retenue)
    }

    @Test
    fun lesOngletsDuSite() {
        listOf("validations", "badges", "reporting", "annonces-hall", "annuaire", "courriels").forEach {
            ecran.attendreTag(ReperesOnglets.onglet(it))
        }
        // « Écrans du hall » n'est plus servi (coprofirst#3183, plancher v3.134.0, #454) : ni dans la barre, ni « Bientôt ».
        assertTrue(ecran.onAllNodes(hasTestTag(ReperesOnglets.onglet("ecrans"))).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun approuverUnNouvelArrivantPuisAccepterUneCommande() {
        ecran.attendreTag(ReperesValidations.compte(501))
        ecran.attendreTag(ReperesValidations.COMPTEUR_COMPTES)
        ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")
        ecran.toucherTag(ReperesValidations.NOUVEL_ARRIVANT)
        ecran.attendreTexte("Ancien résident")
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesValidations.compte(501))
        ecran.attendreTexte("Compte activé — 1 lot rattaché.")
        assertTrue(residence.recues.any { it.startsWith("POST /api/admin/utilisateurs/501/accueil-arrivant") })

        ecran.toucherTag("${ReperesValidations.commande(71)}.approuver")
        ecran.toucherTag(ReperesValidations.COMMANDE_CODES)
        ecran.onNodeWithTag(ReperesValidations.COMMANDE_CODES).performTextInput("4521")
        ecran.toucherTag(ReperesValidations.COMMANDE_ACCEPTER)
        ecran.attendreDisparitionTag(ReperesValidations.commande(71))
        ecran.attendreTexte("Commande approuvée")
        assertTrue(residence.recues.any { it.contains("/admin/commandes-acces/71/traiter") && it.contains("\"4521\"") })
    }

    /** #324 : un compte traité ailleurs entre-temps : la feuille dit la phrase du serveur et reste ouverte. */
    @Test
    fun unCompteDejaTraiteDitLeRefusDuServeur() {
        ecran.attendreTag(ReperesValidations.compte(501))
        residence.traiterAilleurs(501)
        ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        ecran.attendreTexte("Compte déjà traité")
        ecran.attendreTag(ReperesValidations.VALIDATION_ENREGISTRER)
    }

    @Test
    fun rejeterUnCompte() {
        ecran.toucherTag("${ReperesValidations.compte(503)}.rejeter")
        ecran.attendreTexte("Rejeter le compte de Alix MODÈLE ?")
        ecran.toucherTag(ReperesValidations.REJET_CONFIRMER)
        ecran.attendreDisparitionTag(ReperesValidations.compte(503))
        ecran.attendreTexte("Compte rejeté")
    }

    @Test
    fun chercherUnBadge() {
        ecran.toucherTag(ReperesOnglets.onglet("badges"))
        // Les écarts du parc précèdent la liste (coprofirst#3702) : sur un petit écran, le premier badge
        // n'est composé qu'une fois amené.
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-1"))
        // Le compte clôt la liste paresseuse : il ne se compose qu'une fois amené (#539).
        ecran.amenerTag(ReperesEspaceCS.BADGES_COMPTE)
        ecran.attendreTag(ReperesEspaceCS.BADGES_COMPTE, "6 badges")
        ecran.toucherTag(ReperesEspaceCS.BADGES_RECHERCHE)
        ecran.onNodeWithTag(ReperesEspaceCS.BADGES_RECHERCHE).performTextInput("celeste")
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-4"))
        ecran.attendreDisparitionTag(ReperesEspaceCS.badge("vigik-1"))
        ecran.amenerTag(ReperesEspaceCS.BADGES_COMPTE)
        ecran.attendreTag(ReperesEspaceCS.BADGES_COMPTE, "1 badge sur 6")
    }

    /** #593 (coprofirst#3607) : le porteur sans compte se dit en pastille (au plancher depuis v3.155.0). */
    @Test
    fun lePorteurSansCompteSeDitEnPastille() {
        val sansCompte = hasTestTag(ReperesEspaceCS.badge("vigik-6")) and hasAnyDescendant(hasText("Sans compte"))
        ecran.toucherTag(ReperesOnglets.onglet("badges"))
        ecran.amener(sansCompte).assertIsDisplayed()
    }

    /**
     * coprofirst#3702, #607 : l'exception du conseil en pastille avec son commentaire, le prestataire
     * en pastille ; en tête, les écarts des badges, repliés sur leur nombre, puis dépliés avec tous
     * les lots qu'ils citent (comme l'iOS).
     */
    @Test
    fun lExceptionLeCommentaireEtLePrestataireSeDisent() {
        ecran.toucherTag(ReperesOnglets.onglet("badges"))
        val badge = hasTestTag(ReperesEspaceCS.badge("vigik-1"))
        ecran.amener(badge and hasAnyDescendant(hasText("Exception CS"))).assertIsDisplayed()
        ecran.amener(badge and hasAnyDescendant(hasText("Ouvre aussi le bât. B : décision du conseil du 12 mars."))).assertIsDisplayed()
        ecran.amener(hasTestTag(ReperesEspaceCS.badge("vigik-4")) and hasAnyDescendant(hasText("Prestataire"))).assertIsDisplayed()
        val constats = hasTestTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Vigik))
        ecran.amener(constats and hasAnyDescendant(hasText("2 constats"))).assertIsDisplayed()
        ecran.onNodeWithTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Vigik)).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Replié"))
        ecran.toucherTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Vigik))
        ecran.amener(constats and hasAnyDescendant(hasText("Lots 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 14, 15"))).assertIsDisplayed()
    }

    /**
     * Le constat des télécommandes : absent au plancher (aucun appel), en second encart au contrat
     * 3.14.0 ; « Lot » ne précède que le lot, la télécommande sans lot le suit, ou paraît seule
     * (#609, comme le site).
     */
    @Test
    fun lesEcartsDesTelecommandesDerriereLeurPorte() {
        ecran.toucherTag(ReperesOnglets.onglet("badges"))
        ecran.amenerTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Vigik))
        assertTrue("au plancher, aucun encart", ecran.onAllNodesWithTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Telecommande)).fetchSemanticsNodes().isEmpty())
        assertTrue("ni appel", residence.recues.none { it.contains("constats-telecommandes") })
        monter(VersionContrat.CONSTATS_TELECOMMANDES.toString())
        ecran.toucherTag(ReperesOnglets.onglet("badges"))
        val encart = hasTestTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Telecommande))
        ecran.amener(encart and hasAnyDescendant(hasText("2 constats"))).assertIsDisplayed()
        ecran.toucherTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Telecommande))
        ecran.amener(encart and hasAnyDescendant(hasText("Lot 105${Separateur.point}télécommande TC-0003"))).assertIsDisplayed()
        ecran.amener(encart and hasAnyDescendant(hasText("télécommande TC-0011"))).assertIsDisplayed()
    }

    /**
     * coprofirst#3702 : les deux encarts d'écarts, repliés, laissent voir le premier badge sans
     * défiler, même sur le petit écran de la CI (320 × 640) — dépliés d'office, ils le cachaient.
     */
    @Test
    fun lesEcartsNeCachentPasLeParc() {
        monter(VersionContrat.CONSTATS_TELECOMMANDES.toString())
        ecran.toucherTag(ReperesOnglets.onglet("badges"))
        ecran.attendreTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Telecommande))
        // Le premier badge du parc, rangé par porteur : « 417D5927 », de Basile Fictif.
        ecran.attendreTag(ReperesEspaceCS.badge("vigik-2"))
        ecran.onNodeWithTag(ReperesEspaceCS.badge("vigik-2")).assertIsDisplayed()
    }

    /** Une lecture de constats en échec tait son encart : le parc reste, sans phrase d'erreur. */
    @Test
    fun unConstatIllisibleSeTait() {
        residence.constatsEnEchec = 500
        ecran.toucherTag(ReperesOnglets.onglet("badges"))
        ecran.attendreTag(ReperesEspaceCS.badge("vigik-1"))
        assertTrue("aucun encart", ecran.onAllNodesWithTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Vigik)).fetchSemanticsNodes().isEmpty())
    }

    /**
     * #539 : le parc croît avec la résidence. Il se compose à la fenêtre visible : le dernier de
     * 200 badges n'existe pas avant d'être amené, puis le geste commun l'atteint.
     */
    @Test
    fun leParcSeComposeALaDemande() {
        residence.grandParc = 200
        ecran.toucherTag(ReperesOnglets.onglet("badges"))
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-${FixturesEspaceCS.PREMIER_DU_GRAND_PARC}"))
        val dernier = ReperesEspaceCS.badge("vigik-${FixturesEspaceCS.PREMIER_DU_GRAND_PARC + 199}")
        assertTrue("le dernier badge est composé avant d'être amené", ecran.onAllNodesWithTag(dernier).fetchSemanticsNodes().isEmpty())
        ecran.amenerTag(dernier).assertIsDisplayed()
    }

    @Test
    fun unCourrielSeDeplie() {
        ecran.toucherTag(ReperesOnglets.onglet("courriels"))
        ecran.attendreTexte("Les 50 derniers messages")
        ecran.toucherTag(ReperesEspaceCS.courriel(40))
        ecran.attendreTexte("Aucun dossier ne porte le numéro TK-E000066")
        ecran.attendreTexte("Camille Essai ·\u00A0envoyé le")
        ecran.toucherTag(ReperesEspaceCS.courriel(41))
        ecran.attendreTag(ReperesEspaceCS.courrielAffaire(41))
        ecran.attendreTexte("Dossier #TK-A00012")
    }

    @Test
    fun creerPuisArchiverUneAnnonce() {
        ecran.toucherTag(ReperesOnglets.onglet("annonces-hall"))
        // Le format et le périmètre AVANT toute frappe (#112). toucher() amène A5 à l'écran
        // à travers la page PUIS la rangée des formats, et attend qu'il soit immobile (#119).
        retenir(ReperesEspaceCS.nouvelleFormat("a5"))
        retenir("${ReperesEspaceCS.NOUVELLE_PERIMETRE}.bat_a")
        // Le lieu que le serveur nomme : il se lit d'un bloc, « Lieu : … » (EtiquetteLieu) —
        // par sa description, pas par son texte (#129).
        ecran.waitUntil(DELAI_MS) {
            ecran.onAllNodes(hasTestTag("${ReperesEspaceCS.NOUVELLE_PERIMETRE}.lieu") and hasContentDescription("Bâtiment A ›", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        ecran.toucherTag(ReperesEspaceCS.NOUVELLE_TITRE)
        ecran.onNodeWithTag(ReperesEspaceCS.NOUVELLE_TITRE).performTextInput("Ascenseur à l'arrêt")
        ecran.onNodeWithTag(ReperesEspaceCS.NOUVELLE_MESSAGE).performTextInput("Lundi matin.")
        ecran.toucherTag(ReperesEspaceCS.NOUVELLE_CREER)
        ecran.attendreTexte("Annonce A5 créée et envoyée à 1 membre du CS")
        val creation = synchronized(residence) { residence.recues.toList() }.single { it.startsWith("POST /api/annonces-hall ") }
        assertTrue(creation, creation.contains("\"a5\"") && creation.contains("\"perimetre_cible\":[\"bat_a\"]"))

        // Les archives : en cours puis archivées ; le menu « … » range une affiche.
        ecran.attendreTag(ReperesEspaceCS.annonce(2))
        ecran.toucherTag(ReperesEspaceCS.annonceGestes(5))
        ecran.toucherTag(ReperesEspaceCS.ANNONCE_ARCHIVER)
        ecran.attendreTexte("Annonce archivée")
        assertTrue(residence.recues.any { it.startsWith("PATCH /api/annonces-hall/5") })
    }

    @Test
    fun leReportingEtSesModes() {
        ecran.toucherTag(ReperesOnglets.onglet("reporting"))
        ecran.attendreTag(ReperesEspaceCS.REPORTING_TOTAL)
        ecran.attendreTexte("dossiers non fermés")
        ecran.attendreTag(ReperesEspaceCS.reportingAffaire(12))
        ecran.attendreTexte("Nouveau message depuis le dernier résumé")
        ecran.toucherTag(ReperesEspaceCS.reportingMode("entretien"))
        ecran.attendreTexte("À venir")
        assertTrue(residence.recues.any { it.startsWith("GET /api/suivi-affaires?mode=entretien") })
        ecran.toucherTag(ReperesEspaceCS.reportingMode("renouvellements"))
        ecran.attendreTag(ReperesEspaceCS.RENOUVELLEMENTS_PREAVIS)
        ecran.attendreTexte("Préavis en cours")
        ecran.attendreTag(ReperesEspaceCS.renouvellementDiagnostic(1))
    }

    /** Annuaire CS & Syndic : les fiches, l'en-tête du conseil en feuille, puis un interlocuteur monté d'un rang. */
    @Test
    fun lAnnuaireDuConseilEtDuSyndic() {
        ecran.toucherTag(ReperesOnglets.onglet("annuaire"))
        ecran.attendreTag(ReperesEspaceCS.annuaireConseil(0))
        ecran.attendreTexte("Camille EXEMPLE")
        ecran.toucherTag(ReperesEspaceCS.ANNUAIRE_CONSEIL_MODIFIER)
        ecran.attendreTag(ReperesEspaceCS.FEUILLE_ENTETE_CONSEIL)
        ecran.onNodeWithTag(repereEnregistrer(ReperesEspaceCS.FEUILLE_ENTETE_CONSEIL)).toucher()
        ecran.attendreDisparitionTag(ReperesEspaceCS.FEUILLE_ENTETE_CONSEIL)
        ecran.attendreTexte("Conseil Syndical enregistré")
        assertTrue(residence.recues.any { it.startsWith("PUT /api/admin/annuaire/cs") && it.contains("\"ag_annee\":2026") })

        ecran.toucherTag("${ReperesEspaceCS.annuaireSyndic(1)}.gestes")
        ecran.toucherTag("${ReperesEspaceCS.annuaireSyndic(1)}.monter")
        ecran.attendreTexte("Syndic enregistré")
        assertTrue(residence.recues.any { it.startsWith("PUT /api/admin/annuaire/syndic") && it.indexOf("Sacha") < it.indexOf("Dominique") })
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
