// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.onglets.toucherLOnglet
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.validations.ReperesValidations
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.acces.ReperesDuParc
import org.junit.After
import org.junit.Assert.assertEquals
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

    @Before
    fun ouvrir() {
        val contexte = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines")))
        ecran.setContent { ThemeCoproFirst { EcranEspaceCS(contexte) } }
    }

    @After
    fun fermer() = serveur.close()

    /** Une pastille de choix : touchée par le geste commun, puis attendue retenue. */
    private fun retenir(repere: String) {
        val retenue = { ecran.onAllNodes(hasTestTag(repere) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        if (!retenue()) ecran.toucherTag(repere)
        ecran.waitUntil(DELAI_MS, retenue)
    }

    /** Déplie le porteur dont `premier` est le premier accès (coprofirst#4423) : ses badges et ses télécommandes se montrent. */
    private fun deplierLePorteur(premier: String) = ecran.toucherTag(ReperesEspaceCS.badgesPorteur(premier))

    @Test
    fun lesOngletsDuSite() {
        // Les rubriques du site (#809, coprofirst#4363) : une seule montre ses onglets.
        val rubriques = mapOf(
            "À traiter" to listOf("validations", "courriels"),
            "Lots & occupants" to listOf("fiches", "baux", "plan-lots"),
            "Accès & matériel" to listOf("badges", "materiel"),
            "Conseil" to listOf("reporting", "annonces-hall", "annuaire"),
        )
        val tous = rubriques.values.flatten() + "ecrans"
        rubriques.forEach { (rubrique, onglets) ->
            ecran.toucherTag(ReperesOnglets.rubrique(rubrique))
            // Toucher une rubrique ouvre son premier onglet, comme le site.
            ecran.attendre(hasTestTag(ReperesOnglets.onglet(onglets.first())) and isSelected())
            val montres = tous.filter { ecran.onAllNodes(hasTestTag(ReperesOnglets.onglet(it))).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(rubrique, onglets.sorted(), montres.sorted())
        }
    }

    @Test
    fun approuverUnNouvelArrivant() {
        ecran.attendreTag(ReperesValidations.compte(501))
        ecran.attendreTag(ReperesValidations.COMPTEUR_COMPTES)
        ecran.toucherTag("${ReperesValidations.compte(501)}.approuver")
        ecran.toucherTag(ReperesValidations.NOUVEL_ARRIVANT)
        ecran.attendreTexte("Ancien résident")
        ecran.toucherTag(ReperesValidations.VALIDATION_ENREGISTRER)
        ecran.attendreDisparitionTag(ReperesValidations.compte(501))
        ecran.attendreTexte("Compte activé — 1 lot rattaché.")
        assertTrue(residence.recues.any { it.startsWith("POST /api/admin/utilisateurs/501/accueil-arrivant") })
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
        ecran.toucherLOnglet("badges")
        // Les écarts du parc précèdent la liste (coprofirst#3702) : sur un petit écran, le premier porteur
        // n'est composé qu'une fois amené.
        ecran.amenerTag(ReperesEspaceCS.badgesPorteur("vigik-1"))
        // Le compte clôt la liste paresseuse : il ne se compose qu'une fois amené (#539).
        ecran.amenerTag(ReperesEspaceCS.BADGES_COMPTE)
        ecran.attendreTag(ReperesEspaceCS.BADGES_COMPTE, "6 badges")
        ecran.toucherTag(ReperesEspaceCS.BADGES_RECHERCHE)
        ecran.onNodeWithTag(ReperesEspaceCS.BADGES_RECHERCHE).performTextInput("celeste")
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-4"))
        ecran.attendreDisparitionTag(ReperesEspaceCS.badgesPorteur("vigik-1"))
        ecran.amenerTag(ReperesEspaceCS.BADGES_COMPTE)
        ecran.attendreTag(ReperesEspaceCS.BADGES_COMPTE, "1 badge sur 6")
    }

    /** #593 (coprofirst#3607) : le porteur sans compte se dit en pastille (au plancher depuis v3.155.0). */
    @Test
    fun lePorteurSansCompteSeDitEnPastille() {
        val sansCompte = hasTestTag(ReperesEspaceCS.badge("vigik-6")) and hasAnyDescendant(hasText("Sans compte"))
        ecran.toucherLOnglet("badges")
        deplierLePorteur("vigik-6")
        ecran.amener(sansCompte).assertIsDisplayed()
    }

    /** #632 (coprofirst#3777) : la personne extérieure à qui le lot a confié l'accès se dit dans sa carte. */
    @Test
    fun laPersonneExterieureSeDit() {
        ecran.toucherLOnglet("badges")
        deplierLePorteur("telecommande-5")
        val carte = hasTestTag(ReperesEspaceCS.badge("telecommande-5"))
        ecran.amener(carte and hasAnyDescendant(hasText("Personne extérieure"))).assertIsDisplayed()
        ecran.amener(carte and hasAnyDescendant(hasText("Firmin FICTIF", substring = true))).assertIsDisplayed()
    }

    /**
     * coprofirst#3702, #607 : l'exception du conseil en pastille avec son commentaire, le prestataire
     * en pastille ; en tête, les écarts des badges, repliés sur leur nombre, puis dépliés avec tous
     * les lots qu'ils citent (comme l'iOS).
     */
    @Test
    fun lExceptionLeCommentaireEtLePrestataireSeDisent() {
        ecran.toucherLOnglet("badges")
        deplierLePorteur("vigik-1")
        val badge = hasTestTag(ReperesEspaceCS.badge("vigik-1"))
        ecran.amener(badge and hasAnyDescendant(hasText("Exception CS"))).assertIsDisplayed()
        ecran.amener(badge and hasAnyDescendant(hasText("Ouvre aussi le bât. B : décision du conseil du 12 mars."))).assertIsDisplayed()
        ecran.amener(badge and hasAnyDescendant(hasText("Modifié le 18/12/2026 par Céleste Inventé"))).assertIsDisplayed()
        deplierLePorteur("vigik-4")
        ecran.amener(hasTestTag(ReperesEspaceCS.badge("vigik-4")) and hasAnyDescendant(hasText("Prestataire"))).assertIsDisplayed()
        // Le locataire du bail qui l'a en main, nommé, inscrit ou non (coprofirst#3958, #668).
        deplierLePorteur("vigik-2")
        ecran.amener(hasTestTag(ReperesEspaceCS.badge("vigik-2")) and hasAnyDescendant(hasText("Chez le locataire${Separateur.tiret}Camille EXEMPLE"))).assertIsDisplayed()
        val constats = hasTestTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Vigik))
        ecran.amener(constats and hasAnyDescendant(hasText("2 constats"))).assertIsDisplayed()
        ecran.onNodeWithTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Vigik)).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Replié"))
        ecran.toucherTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Vigik))
        ecran.amener(constats and hasAnyDescendant(hasText("Lots 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 14, 15"))).assertIsDisplayed()
    }

    /**
     * Le constat des télécommandes, en second encart (au plancher depuis v3.158.1, #603) ; « Lot » ne
     * précède que le lot, la télécommande sans lot le suit, ou paraît seule (#609, comme le site).
     */
    @Test
    fun lesEcartsDesTelecommandesSeDisent() {
        ecran.toucherLOnglet("badges")
        val encart = hasTestTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Telecommande))
        ecran.amener(encart and hasAnyDescendant(hasText("2 constats"))).assertIsDisplayed()
        ecran.toucherTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Telecommande))
        ecran.amener(encart and hasAnyDescendant(hasText("Lot 105${Separateur.point}télécommande TC-0003"))).assertIsDisplayed()
        ecran.amener(encart and hasAnyDescendant(hasText("télécommande TC-0011"))).assertIsDisplayed()
    }

    /**
     * coprofirst#3702 : les deux encarts d'écarts, repliés, tiennent à l'écran avec le premier porteur,
     * même sur le petit écran de la CI (320 × 640) — dépliés d'office, ils le cachaient.
     */
    @Test
    fun lesEcartsNeCachentPasLeParc() {
        ecran.toucherLOnglet("badges")
        ecran.amenerTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Telecommande))
        // Le premier porteur du parc : Basile Fictif, qui a le « 417D5927 ».
        ecran.amenerTag(ReperesEspaceCS.badgesPorteur("vigik-2"))
        ecran.amenerTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Vigik))
        // Le premier encart calé en haut de la liste : `amener` s'arrête où il peut, et le porteur pouvait rester sous le pli.
        ecran.onNode(hasScrollToKeyAction() and hasAnyDescendant(hasTestTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Vigik)))).performScrollToKey("constats-badges")
        ecran.onNodeWithTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Vigik)).assertIsDisplayed()
        ecran.onNodeWithTag(ReperesEspaceCS.badgesEcartsEntete(TypeAcces.Telecommande)).assertIsDisplayed()
        ecran.onNodeWithTag(ReperesEspaceCS.badgesPorteur("vigik-2")).assertIsDisplayed()
    }

    /** Une lecture de constats en échec tait son encart : le parc reste, sans phrase d'erreur. */
    @Test
    fun unConstatIllisibleSeTait() {
        residence.constatsEnEchec = 500
        ecran.toucherLOnglet("badges")
        ecran.amenerTag(ReperesEspaceCS.badgesPorteur("vigik-1"))
        // L'encart suivrait les actions du registre, sous ce titre : la liste paresseuse le composerait avec elles.
        ecran.amener(hasText("Tous les badges de la copropriété"))
        ecran.amenerTag(ReperesDuParc.exporter(TypeAcces.entries.last().code))
        assertTrue("aucun encart", ecran.onAllNodesWithTag(ReperesEspaceCS.badgesEcarts(TypeAcces.Vigik)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun unCourrielSeDeplie() {
        ecran.toucherLOnglet("courriels")
        ecran.attendreTexte("tous ceux qui restent à classer")
        ecran.toucherTag(ReperesEspaceCS.courriel(40))
        ecran.attendreTexte("Aucun dossier ne porte le numéro TK-E000066")
        ecran.attendreTexte("Camille Essai ·\u00A0envoyé le")
        ecran.toucherTag(ReperesEspaceCS.courriel(41))
        ecran.attendreTag(ReperesEspaceCS.courrielAffaire(41))
        ecran.attendreTexte("Dossier #TK-A00012")
    }

    @Test
    fun creerPuisArchiverUneAnnonce() {
        ecran.toucherLOnglet("annonces-hall")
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
        ecran.toucherLOnglet("reporting")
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
        ecran.toucherLOnglet("annuaire")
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
        ecran.attendreQue("l'ordre part") { residence.recues.any { it.startsWith("PUT /api/admin/annuaire/syndic") } }
        assertTrue(residence.recues.any { it.startsWith("PUT /api/admin/annuaire/syndic") && it.indexOf("Sacha") < it.indexOf("Dominique") })
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
