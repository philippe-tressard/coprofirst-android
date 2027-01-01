// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.ReperesApercu
import fr.coprofirst.app.commun.Reconstruction
import fr.coprofirst.app.commun.acces.DemandesSimulees
import fr.coprofirst.app.commun.acces.ReperesDemandeAcces
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.commun.validations.ReperesValidations
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.admin.EcranAdmin
import fr.coprofirst.app.fonctions.espacecs.demandes.ReperesDemandes
import fr.coprofirst.app.fonctions.monlot.MesLotsDEssai
import fr.coprofirst.app.fonctions.monlot.ReperesMesDemandes
import fr.coprofirst.app.fonctions.monlot.ReperesMonLot
import fr.coprofirst.app.fonctions.monlot.ResidenceSimulee
import fr.coprofirst.app.fonctions.profil.AccesSimules
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.navigation.PagesParDefaut
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Les demandes de badge pas à pas et le stock (coprofirst#4370, #812), à l'écran, par le vrai client, des deux côtés. */
@RunWith(AndroidJUnit4::class)
class DemandesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val demandes = DemandesSimulees()
    private val conseil = ResidenceSimuleeCS().also { it.demandes = demandes }
    private val resident = ResidenceSimulee().also { it.demandes = demandes }
    private val serveurCS = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = conseil::repondre) }
    private val serveurDuResident = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = resident::repondre) }
    private val reconstruction = Reconstruction(ecran)

    /** Qui regarde : le conseil, ou le résident qui a demandé. */
    private var auConseil by mutableStateOf(true)

    @After
    fun fermer() {
        serveurCS.close()
        serveurDuResident.close()
    }

    private fun ouvrir(contrat: String = VersionContrat.DEMANDES_DE_BADGE.toString(), sous: String? = null, onglet: String = "badges") {
        val installation = residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat)
        val contexte = contexteEspaceCS(serveurCS.session(installation)).copy(ongletVise = OngletVise(onglet, sous))
        val session = serveurDuResident.session(installation)
        ecran.setContent {
            ThemeCoproFirst { reconstruction.Contenu { if (auConseil) EcranEspaceCS(contexte) else MesLotsDEssai(session) } }
        }
    }

    private fun geste(nom: String) = ReperesDemandes.geste(nom)

    /** Du côté du résident, sa demande dit `suivi`. */
    private fun leResidentLit(demande: Int, vararg dits: String) {
        ecran.runOnIdle { auConseil = false }
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.amenerTag(ReperesMesDemandes.demande(demande))
        dits.forEach { ecran.attendre(hasText(it, substring = true) and hasAnyAncestor(hasTestTag(ReperesMesDemandes.demande(demande)))) }
    }

    private fun leConseilReprend(demande: Int) {
        ecran.runOnIdle { auConseil = true }
        ecran.toucherTag(ReperesDemandes.carte(demande))
    }

    private fun prendreLeCodePropose(code: String) {
        ecran.attendreTexte("Prendre $code")
        ecran.toucherTag(geste("codes.valider"))
        ecran.attendreTexte("Pris pour cette demande : $code")
    }

    private fun remettreEnMainPropre() {
        ecran.toucherTag(geste("remise.par"))
        ecran.toucherTag(ReperesDemandes.remettant(2))
        ecran.toucherTag(ReperesDemandes.lieu("main_propre"))
        ecran.toucherTag(geste("remise.valider"))
        ecran.attendreTexte("Remise enregistrée")
    }

    /** « Fait quand » du ticket : demandée dans l'app, la demande s'y traite jusqu'à « Terminée », et son demandeur en lit chaque étape. */
    @Test
    fun uneDemandeSeTraiteJusquAuBoutEtSonDemandeurLaSuit() {
        auConseil = false
        ouvrir()
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.toucherTag(ReperesMonLot.GESTES)
        ecran.toucherTag(ReperesMonLot.DEMANDER)
        ecran.toucherTexte("Bât. A / Logement 21 (lot 15)")
        ecran.amenerTag(ReperesMonLot.ENREGISTRER).assertIsNotEnabled()
        ecran.toucherTag(ReperesDemandeAcces.raison("perte"))
        ecran.attendreTexte("Le syndic vous facturera")
        ecran.amenerTag(ReperesDemandeAcces.COMMENTAIRE).performTextReplacement("Perdu au marché.")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Demande envoyée au conseil syndical")
        leResidentLit(PREMIERE, "Reçue", "Perdu au marché.")
        leConseilReprend(PREMIERE)

        ecran.attendreTexte("Commentaire du demandeur")
        ecran.amenerTag(geste("ancien.valider")).assertIsNotEnabled()
        ecran.toucherTag(geste("ancien.choix"))
        ecran.toucherTag(ReperesDemandes.ancien(7))
        ecran.toucherTag(geste("ancien.marque"))
        ecran.amenerTag(geste("ancien.valider")).assertIsNotEnabled()
        ecran.toucherTag(geste("ancien.coupe"))
        ecran.toucherTag(geste("ancien.valider"))
        prendreLeCodePropose("V-2101")
        leResidentLit(PREMIERE, "En préparation")
        leConseilReprend(PREMIERE)

        ecran.attendreTexte("Affecter dans Les Glycines")
        ecran.toucherTag(geste("affectation.valider"))
        ecran.toucherTag(geste("site.valider"))
        remettreEnMainPropre()
        leResidentLit(PREMIERE, "Remise", "V-2101", "En main propre")
        leConseilReprend(PREMIERE)

        ecran.amenerTag(geste("montant")).assertTextContains("25")
        ecran.toucherTag(geste("facturation.relire"))
        ecran.attendreTag(ReperesApercu.canal(1))
        assertEquals("l'aperçu n'envoie rien", emptyList<String>(), demandes.envois)
        ecran.toucherTag(ReperesDemandes.APERCU)
        ecran.attendreTexte("Demande terminée")
        assertEquals(listOf("Badge à facturer", "Votre badge"), demandes.envois)
        leResidentLit(PREMIERE, "Terminée")
    }

    /** L'ordre est au serveur : une suite que l'app ne pouvait pas deviner se déroule telle quelle, une étape inconnue renvoie au site. */
    @Test
    fun lesEtapesSontCellesDuServeurDansSonOrdre() {
        demandes.suite = listOf("affectation", "remise", "stock", "etape_a_venir")
        val id = demandes.demander(raison = "vol")
        ouvrir(sous = "demande-acces-$id")
        ecran.attendreTag(geste("affectation.valider"))
        ecran.toucherTag(geste("affectation.valider"))
        remettreEnMainPropre()
        prendreLeCodePropose("V-2101")
        ecran.amenerTag(geste("site"))
    }

    /** Un autre membre du conseil est passé avant : sa phrase se dit, et la carte montre l'étape où la demande en est. */
    @Test
    fun uneEtapeDejaFaiteParUnAutreFaitRelireLaDemande() {
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.attendreTag(geste("codes.valider"))
        demandes.faiteAilleurs = true
        ecran.toucherTag(geste("codes.valider"))
        ecran.attendreTexte("Cette étape est déjà faite")
        ecran.attendreTag(geste("affectation.valider"))
    }

    /**
     * Le commentaire du conseil et le refus : le demandeur lit le motif, jamais le commentaire. Le contrat de ses demandes
     * (`CommandeSuivie`) n'a pas ce champ ; ce serveur-ci le sert en trop, et l'app ne doit pas le montrer.
     */
    @Test
    fun leDemandeurLitLeMotifDuRefusEtJamaisLeCommentaireDuConseil() {
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.toucherTag(geste("commentaire"))
        ecran.amenerTag(geste("commentaire.texte")).performTextReplacement("Déjà trois badges.")
        ecran.toucherTag(geste("commentaire.enregistrer"))
        ecran.attendreTexte("Commentaire enregistré")
        ecran.toucherTag(geste("refuser"))
        ecran.amenerTag(geste("refuser.motif")).performTextReplacement("Un badge par occupant.")
        ecran.toucherTag(geste("refuser.confirmer"))
        ecran.attendreTexte("Demande refusée")
        ecran.runOnIdle { auConseil = false }
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.attendreTexte("Motif du refus : Un badge par occupant.")
        assertEquals(0, ecran.onAllNodes(hasText("Déjà trois badges.", substring = true)).fetchSemanticsNodes().size)
    }

    /** Rien en stock : la demande attend, l'entrée en stock s'ouvre d'elle, et le code reçu s'y propose aussitôt. */
    @Test
    fun leBadgeRecuEntreEnStockEtSertALaDemande() {
        demandes.vider(DemandesSimulees.VIGIK)
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.attendreTexte("En attente de stock")
        ecran.toucherTag(geste("recu"))
        ecran.amenerTag(ReperesDemandes.STOCK_ENREGISTRER).assertIsNotEnabled()
        ecran.amenerTag(ReperesDemandes.stockCase("vigik-tous")).performTextReplacement("V-3001")
        ecran.amenerTag(ReperesDemandes.STOCK_ENREGISTRER).assertIsEnabled()
        ecran.toucherTag(ReperesDemandes.STOCK_ENREGISTRER)
        ecran.attendreTexte("Stock enregistré")
        prendreLeCodePropose("V-3001")
    }

    /** L'état du stock part après lecture : le tableau du courriel se lit ligne à ligne. */
    @Test
    fun leStockPartAuSyndicApresLApercu() {
        ouvrir()
        ecran.toucherTag(ReperesDemandes.STOCK_ENVOYER)
        ecran.attendreTexte("Télécommandes ?")
        ecran.toucherTexte("Annuler")
        ecran.attendreDisparitionTag(ReperesDemandes.APERCU)
        assertEquals("annuler n'envoie rien", emptyList<String>(), demandes.envois)
        ecran.toucherTag(ReperesDemandes.STOCK_ENVOYER)
        ecran.attendreTexte("Télécommandes ?")
        ecran.toucherTag(ReperesDemandes.APERCU)
        ecran.attendreTexte("Stock envoyé au syndic")
        assertEquals(listOf("État du stock"), demandes.envois)
        ecran.attendreTexte("Envoyé au syndic le")
    }

    /** Une ligne du stock montre les siens dans la liste du dessous. */
    @Test
    fun uneLigneDuStockFiltreLaListe() {
        conseil.stockDansLeParc = true
        ouvrir()
        ecran.toucherTag(ReperesDemandes.stockLigne("vigik-tous"))
        // Le décompte est au pied des filtres : sous le bas d'un petit écran (320 dp en CI), il s'amène.
        ecran.amener(hasText("3 badges sur 9", substring = true))
        // La liste est pliée par porteur (coprofirst#4423) : le stock, seul à répondre, s'y montre déplié.
        ecran.amenerTag(ReperesEspaceCS.badge("vigik-900")).assertIsDisplayed()
    }

    /** L'écran reconstruit en pleine étape garde la carte dépliée, l'étape reprise et ce qui est saisi. */
    @Test
    fun uneRotationGardeLEtapeEtSaSaisie() {
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.amenerTag(geste("code.autre")).performTextReplacement("V-9001")
        reconstruction.reconstruire()
        ecran.amenerTag(geste("code.autre")).assertTextContains("V-9001")
        prendreLeCodePropose("V-9001")
        assertEquals(listOf("V-9001"), demandes.codesDe(id))
    }

    /** Une demande close s'ouvre par son lien, dans les siennes ; une demande disparue se dit. */
    @Test
    fun leLienDUneDemandeCloseLOuvre() {
        demandes.suite = listOf("affectation")
        val id = demandes.demander()
        demandes.repondre("POST", "/acces/demandes/$id/refus", "", """{"motif": "Doublon"}""")
        ouvrir(sous = "demande-acces-$id")
        ecran.attendreTexte("Doublon")
    }

    @Test
    fun leLienDUneDemandeDisparueSeDit() {
        ouvrir(sous = "demande-acces-999")
        ecran.attendreTexte("Cette demande n’existe plus.")
    }

    /** « Comptes & accès » ne traite plus : « Traiter » ouvre la demande dans « Badges & télécommandes ». */
    @Test
    fun laFileOuvreLaDemande() {
        val id = demandes.demander()
        ouvrir(onglet = "validations")
        ecran.toucherTag(ReperesValidations.traiter(id))
        ecran.attendreTag(geste("codes.valider"))
    }

    /** La liste à relire : le conseil l'envoie, le demandeur répond, et la demande n'a pas attendu. */
    @Test
    fun leDemandeurRelitSaListe() {
        val id = demandes.demander()
        ouvrir()
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.toucherTag(geste("liste"))
        ecran.attendreTexte("Liste envoyée")
        ecran.attendreTag(geste("codes.valider"))
        ecran.runOnIdle { auConseil = false }
        ecran.toucherTag(ReperesMonLot.onglet("badges"))
        ecran.toucherTag(ReperesMesDemandes.listeAJour(id))
        ecran.attendreDisparitionTag(ReperesMesDemandes.listeAJour(id))
        ecran.runOnIdle { auConseil = true }
        ecran.toucherTag(ReperesDemandes.carte(id))
        ecran.attendreTexte("Relue par le demandeur le")
    }

    /** La fiche d'une personne dit où en est sa demande, et y mène. */
    @Test
    fun laFicheOuvreLaDemande() {
        val id = demandes.demander()
        ouvrir(onglet = "fiches")
        ecran.toucherTag(ReperesFiches.trouvee(0))
        ecran.toucherTag(ReperesFiches.traiter(id))
        ecran.attendreTag(geste("codes.valider"))
    }

    /** Un administrateur sans l'Espace CS voit la demande dans « À traiter » ; elle se traite sur le site, à son ancre. */
    @Test
    fun lAdministrateurSansEspaceCSVaAuSite() {
        val id = demandes.demander()
        val ouvertes = mutableListOf<String>()
        val navigateur = object : UriHandler {
            override fun openUri(uri: String) {
                ouvertes += uri
            }
        }
        val installation = residenceSimulee("https://residence.test", "Les Glycines", contrat = VersionContrat.DEMANDES_DE_BADGE.toString())
        val contexte = contexteEspaceCS(serveurCS.session(installation)).copy(
            page = PagesParDefaut.toutes.first { it.id == "admin" },
            ongletVise = OngletVise("a_traiter", null),
            droits = DroitsOnglet.depuis(listOf("propriétaire", "admin"), null, "copropriétaire_résident", estModerateur = true, accesMenu = AccesSimules.ADMINISTRATEUR),
        )
        ecran.setContent { CompositionLocalProvider(LocalUriHandler provides navigateur) { ThemeCoproFirst { EcranAdmin(contexte) } } }
        ecran.toucherTag(ReperesValidations.traiter(id))
        assertEquals(1, ouvertes.size)
        assertTrue(ouvertes.single(), ouvertes.single().endsWith("#demande-acces-$id"))
    }

    /** Sous la porte : le parc seul, comme avant, et la file qui accepte ou rejette. */
    @Test
    fun uneInstallationPlusAncienneGardeLeParcSeul() {
        ouvrir(contrat = "4.44.0")
        ecran.attendreTag(ReperesEspaceCS.BADGES_RECHERCHE)
        listOf(ReperesDemandes.CLOSES, ReperesDemandes.STOCK, ReperesEspaceCS.BADGES_EN_STOCK).forEach {
            assertEquals(it, 0, ecran.onAllNodesWithTag(it).fetchSemanticsNodes().size)
        }
        assertTrue(conseil.recues.none { "/acces/demandes" in it || "/acces/stock" in it })
        // Toucher la rubrique ouvre son premier onglet, « Comptes & accès » (#809).
        ecran.toucherTag(ReperesOnglets.rubrique("À traiter"))
        ecran.attendreTag(ReperesValidations.COMPTEUR_COMMANDES)
        assertTrue(conseil.recues.any { "/admin/commandes-acces" in it })
        listOf("approuver", "rejeter").forEach { ecran.amenerTag("${ReperesValidations.commande(71)}.$it").assertIsEnabled() }
        assertEquals(0, ecran.onAllNodesWithTag(ReperesValidations.traiter(71)).fetchSemanticsNodes().size)
    }

    private companion object {
        /** La première demande de la résidence simulée. */
        const val PREMIERE = 40
    }
}
