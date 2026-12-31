// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.acces.ReperesAcces
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.onglets.ReperesOnglets
import fr.coprofirst.app.commun.perimetres.FixturesPerimetres
import fr.coprofirst.app.commun.pieces.PhotoFictive
import fr.coprofirst.app.commun.pieces.PiecesLocales
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.VersionContrat
import java.io.File
import java.util.concurrent.CountDownLatch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** « Matériel & clés » (coprofirst#4362, #814), à l'écran, par le vrai client : ajouter, prendre, confier, rendre, et ce qui l'arrête. */
@RunWith(AndroidJUnit4::class)
class MaterielInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val android = InstrumentationRegistry.getInstrumentation().targetContext
    private val residence = ResidenceSimuleeCS()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(requete = true, repondre = residence::repondre) }
    private val ouvertes = mutableListOf<Destination>()

    /** Le système : le droit accordé, l'appareil photo qui écrit la photo demandée, et le sélecteur qui en rend une. */
    private val systeme = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                val photo = PhotoFictive.ecrire(android, "cle.jpg", 900, 600)
                when (contract) {
                    is RequestPermission -> dispatchResult(requestCode, true)
                    is TakePicture -> {
                        android.contentResolver.openOutputStream(input as Uri)!!.use { it.write(photo.readBytes()) }
                        dispatchResult(requestCode, true)
                    }
                    else -> dispatchResult(requestCode, PhotoFictive.adresse(photo))
                }
            }
        }
    }

    @After
    fun fermer() {
        residence.materiel.depotRetenu?.countDown()
        serveur.close()
    }

    /** `type` : le bandeau à déplier, tous étant pliés à l'arrivée (#831) ; aucun quand le test ajoute une fiche ou en vise une. */
    private fun ouvrir(
        type: String? = null, contrat: String = VersionContrat.MATERIEL_ET_CLES.toString(), sous: String? = null, onglet: String = "materiel",
        administrateur: Boolean = false,
    ) {
        val base = contexteEspaceCS(serveur.session(residenceSimulee("https://residence.test", "Les Glycines", contrat = contrat)))
        val contexte = base.copy(
            ongletVise = OngletVise(onglet, sous), ouvrir = { ouvertes += it; true }, droits = base.droits.copy(administrateur = administrateur),
        )
        ecran.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides systeme) { ThemeCoproFirst { EcranEspaceCS(contexte) } }
        }
        type?.let { ecran.toucherTag(ReperesMateriel.bandeau(it)) }
    }

    private fun saisir(repere: String, texte: String) = ecran.amenerTag(repere).performTextReplacement(texte).let { }

    private fun recues(debut: String) = residence.recues.count { it.startsWith(debut) }

    private fun geste(nom: String, objet: Int, exemplaire: Int? = null) = ReperesMateriel.geste(nom, objet, exemplaire)

    @Test
    fun uneInstallationPlusAncienneNeLeMontrePas() {
        ouvrir(contrat = VersionContrat(4, 46, 99).toString(), onglet = "badges")
        ecran.attendreTag(ReperesOnglets.onglet("badges"))
        assertTrue(ecran.onAllNodesWithTag(ReperesOnglets.onglet("materiel")).fetchSemanticsNodes().isEmpty())
        assertEquals(0, recues("GET /api/materiel"))
    }

    /** « Fait quand » du ticket : ajouter une clé, la prendre, la confier, la rendre. */
    @Test
    fun uneCleSAjouteSePrendSeConfieEtSeRend() {
        ouvrir()
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        saisir(ReperesMateriel.FICHE_NOM, "Cave commune")
        ecran.amenerTag(ReperesMateriel.FICHE_ENREGISTRER).assertIsNotEnabled()
        saisir(ReperesMateriel.FICHE_LIEU, "Tiroir du bureau")
        ecran.toucherTag(ReperesMateriel.FICHE_ENREGISTRER)
        ecran.attendreTexte("Fiche ajoutée")
        ecran.attendreTexte("C-09${Separateur.tiret}Cave commune")
        // La suivante part du même lieu : on vide un tiroir.
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        ecran.amenerTag(ReperesMateriel.FICHE_LIEU).assertTextContains("Tiroir du bureau")
        ecran.toucherTexte("Annuler")
        ecran.attendreDisparitionTag(ReperesMateriel.FICHE_ENREGISTRER)

        ecran.toucherTag(geste("prendre", NEUVE))
        ecran.attendreTexte("C-09 : retour attendu le")
        ecran.attendreTexte("Vous")
        val mien = NEUVE + 1
        ecran.toucherTag(geste("confier", NEUVE, mien))
        ecran.toucherTag(ReperesMateriel.confierGenre("Personne"))
        ecran.amenerTag(ReperesMateriel.CONFIER_ENVOYER).assertIsNotEnabled()
        saisir(ReperesAcces.CONFIER_FONCTION, "Gardien")
        saisir(ReperesAcces.CONFIER_NOM, "Paul ESSAI")
        ecran.toucherTag(ReperesMateriel.GARDE)
        ecran.toucherTag(ReperesMateriel.CONFIER_ENVOYER)
        ecran.attendreTexte("C-09 est confié")
        ecran.attendreTexte("Paul ESSAI${Separateur.tiret}Gardien")
        assertTrue(residence.materiel.dernierCorps, "\"sans_retour\":true" in residence.materiel.dernierCorps && "\"detention_id\":$mien" in residence.materiel.dernierCorps)

        ecran.toucherTag(geste("rendre", NEUVE, mien + 1))
        ecran.attendreTexte("C-09 est rendu : Tiroir du bureau")
        ecran.toucherTag(geste("historique", NEUVE))
        ecran.attendreTexte("Paul ESSAI")
        // #839 : l'heure de Paris, et qui a enregistré le retour, puisque ce n'est pas lui.
        ecran.attendreTexte("du 20 déc. 2026, 10:00 au 21 déc. 2026, 09:12${Separateur.point}retour enregistré par Alix DEMO")
    }

    /** Deux comptes du même nom : leur courriel les distingue, dans la liste et une fois choisi ; un nom seul au monde n'en montre pas. */
    @Test
    fun deuxHomonymesSeDistinguentParLeurCourriel() {
        residence.materiel.homonyme = true
        ouvrir("cle")
        ecran.toucherTag(ReperesMateriel.carte(1))
        ecran.toucherTag(geste("confier", 1))
        ecran.toucherTag(ReperesMateriel.CONFIER_COMPTE)
        ecran.amenerTag(ReperesMateriel.confierChoix(11)).assertTextContains("camille@", substring = true)
        ecran.amenerTag(ReperesMateriel.confierChoix(13)).assertTextContains("camille.bis@", substring = true)
        ecran.toucherTag(ReperesMateriel.confierChoix(13))
        ecran.amenerTag(ReperesMateriel.CONFIER_COMPTE).assertTextContains("camille.bis@", substring = true)
    }

    @Test
    fun unNomSeulNeMontrePasSonCourriel() {
        ouvrir("cle")
        ecran.toucherTag(ReperesMateriel.carte(1))
        ecran.toucherTag(geste("confier", 1))
        ecran.toucherTag(ReperesMateriel.CONFIER_COMPTE)
        ecran.attendreTag(ReperesMateriel.confierChoix(11))
        assertEquals(0, ecran.onAllNodes(hasText("camille@", substring = true)).fetchSemanticsNodes().size)
    }

    /** L'étiquette d'une carte du bas de la liste ne vient pas : on le lit là où l'on est, pas en tête de liste. */
    @Test
    fun uneEtiquetteEnEchecSeLitSansRemonter() {
        residence.materiel.etiquettesEnEchec = 503
        ouvrir("materiel")
        ecran.toucherTag(ReperesMateriel.carte(4))
        ecran.toucherTag(geste("etiquette", 4))
        // Le corps du refus d'un PDF ne se lit pas (`FichierProtege`) : la phrase est celle du statut.
        val phrase = InstrumentationRegistry.getInstrumentation().targetContext.getString(ErreurService.Inattendue.phraseRes)
        ecran.attendreTexte(phrase)
        ecran.onNodeWithText(phrase).assertIsDisplayed()
        ecran.onNodeWithTag(geste("etiquette", 4)).assertIsDisplayed()
        // Le même échec se redit : l'avis précédent s'est effacé.
        ecran.attendreDisparition(hasText(phrase))
        ecran.toucherTag(geste("etiquette", 4))
        ecran.attendreTexte(phrase)
    }

    /** #831 : une fiche d'un type né après cette version s'affiche avec les autres ; ni prêt, ni historique, et le reste sert. */
    @Test
    fun uneFicheDUnTypeInconnuSAffiche() {
        residence.materiel.poser(FixturesMateriel.AVEC_UN_TYPE_INCONNU)
        ouvrir("cle")
        ecran.amenerTag(ReperesMateriel.carte(1))
        ecran.toucherTag(ReperesMateriel.bandeau("inconnu"))
        ecran.toucherTag(ReperesMateriel.carte(6))
        ecran.amenerTag(geste("etiquette", 6))
        listOf("prendre", "confier", "perdre", "historique", "panne").forEach { nom ->
            assertTrue(nom, ecran.onAllNodesWithTag(geste(nom, 6)).fetchSemanticsNodes().isEmpty())
        }
        ecran.toucherTag(geste("vu", 6))
        ecran.attendreTexte("S-01 : vu aujourd’hui")
        ecran.toucherTag(geste("corriger", 6))
        ecran.amenerTag(ReperesMateriel.FICHE_ENREGISTRER).assertIsEnabled()
    }

    /** Depuis la carte repliée, d'un appui ; et un seul geste plein. */
    @Test
    fun onPrendEtOnRendSansOuvrirLaCarte() {
        ouvrir("cle")
        ecran.toucherTag(geste("prendre", 1))
        ecran.attendreTexte("👤 Vous l’avez depuis le")
        ecran.toucherTag(geste("rendre", 1, 100))
        ecran.attendreTexte("C-04 est rendu : Boîte à clés, crochet 4")
        ecran.attendreTag(geste("prendre", 1))
    }

    /** L'écran est en retard : la phrase du serveur se dit, et la liste relue montre qui l'a. */
    @Test
    fun unExemplairePrisAilleursSeDitEtLaListeSeRelit() {
        ouvrir("cle")
        ecran.amenerTag(geste("prendre", 1))
        residence.materiel.prisAilleurs(1)
        ecran.toucherTag(geste("prendre", 1))
        ecran.attendreTexte("Il n'en reste plus à sa place")
        ecran.attendreTexte("👤 Sacha EXEMPLE, depuis le")
        ecran.attendreDisparitionTag(geste("prendre", 1))
        assertEquals(2, residence.recues.count { it == "GET /api/materiel" })
    }

    /** L'alerte d'un retour attendu : sa fiche s'ouvre ; aux Archives ou disparue, on le dit. */
    @Test
    fun lAlerteOuvreSaFiche() {
        ouvrir(sous = "objet-4")
        ecran.attendreTag(geste("historique", 4))
        assertTrue(ecran.onAllNodesWithTag(geste("historique", 1)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun lAlerteDUneFicheArchiveeOuDisparueLeDit() {
        ouvrir(sous = "objet-5")
        ecran.attendreTexte("C-01 est aux Archives, en bas de la liste.")
    }

    @Test
    fun lAlerteDUneFicheSupprimeeLeDit() {
        ouvrir(sous = "objet-77")
        ecran.attendreTexte("Cette fiche n’existe plus.")
    }

    /** « Enregistrer » attend la photo en route ; elle part avec la fiche, et rien n'en reste dans l'appareil. */
    @Test
    fun laPhotoEnRouteRetientLEnregistrement() {
        val retenue = CountDownLatch(1)
        residence.materiel.depotRetenu = retenue
        ouvrir()
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        saisir(ReperesMateriel.FICHE_NOM, "Portail")
        saisir(ReperesMateriel.FICHE_LIEU, "Loge")
        ecran.amenerTag(ReperesMateriel.FICHE_ENREGISTRER).assertIsEnabled()
        val appareil = ecran.onAllNodesWithTag(ReperesMateriel.FICHE_PHOTO).fetchSemanticsNodes().isNotEmpty()
        ecran.toucherTag(if (appareil) ReperesMateriel.FICHE_PHOTO else ReperesMateriel.FICHE_GALERIE)
        ecran.attendreQue("la photo part") { recues("POST /api/uploads/fichier") == 1 }
        ecran.amenerTag(ReperesMateriel.FICHE_ENREGISTRER).assertIsNotEnabled()
        retenue.countDown()
        ecran.attendreTag(ReperesMateriel.ficheRetirerPhoto(0))
        ecran.toucherTag(ReperesMateriel.FICHE_ENREGISTRER)
        ecran.attendreTexte("Fiche ajoutée")
        assertTrue(residence.materiel.dernierCorps, "/uploads/materiel/photo-" in residence.materiel.dernierCorps)
        assertEquals("la photo prise ne reste pas", emptyList<String>(), File(android.cacheDir, PiecesLocales.DOSSIER).list().orEmpty().filter { it.startsWith("prise-") })
    }

    /** Un dépôt refusé se dit, se réessaie, et n'empêche pas d'enregistrer la fiche. */
    @Test
    fun unePhotoRefuseeSeReessaie() {
        residence.materiel.depotEnEchec = 413
        ouvrir("cle")
        ecran.toucherTag(ReperesMateriel.carte(1))
        ecran.toucherTag(geste("corriger", 1))
        ecran.toucherTag(ReperesMateriel.FICHE_GALERIE)
        ecran.attendreTexte("Le fichier est trop lourd")
        ecran.amenerTag(ReperesMateriel.FICHE_ENREGISTRER).assertIsEnabled()
        residence.materiel.depotEnEchec = null
        ecran.toucherTexte("Réessayer")
        ecran.attendreTag(ReperesMateriel.ficheRetirerPhoto(0))
        assertEquals("elle rejoint aussitôt une fiche qui existe", 1, recues("POST /api/materiel/1/photos"))
        ecran.toucherTag(ReperesMateriel.ficheRetirerPhoto(0))
        ecran.toucherTag(ReperesMateriel.CONFIRMER)
        ecran.attendreDisparitionTag(ReperesMateriel.ficheRetirerPhoto(0))
        assertEquals(2, recues("POST /api/materiel/1/photos"))
    }

    /** Une photo qui n'est pas partie ne s'efface pas avec « Enregistrer » sans qu'on l'ait dit. */
    @Test
    fun unePhotoRestanteSeDitAvantDEnregistrer() {
        residence.materiel.depotEnEchec = 413
        ouvrir("cle")
        ecran.toucherTag(ReperesMateriel.carte(1))
        ecran.toucherTag(geste("corriger", 1))
        ecran.toucherTag(ReperesMateriel.FICHE_GALERIE)
        ecran.attendreTexte("Le fichier est trop lourd")
        ecran.toucherTag(ReperesMateriel.FICHE_ENREGISTRER)
        ecran.attendreTag(ReperesMateriel.FICHE_SANS_PHOTO)
        assertEquals("rien n'est parti", 0, recues("PATCH /api/materiel/1"))
        ecran.attendreTexte("Réessayer")
        ecran.toucherTag(ReperesMateriel.FICHE_SANS_PHOTO)
        ecran.attendreDisparitionTag(ReperesMateriel.FICHE_ENREGISTRER)
        assertEquals(1, recues("PATCH /api/materiel/1"))
    }

    /** Une fiche commencée ne se perd pas d'un geste : l'abandonner se confirme. */
    @Test
    fun uneFicheEntameeNeSAbandonnePasSansLeDire() {
        ouvrir()
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        saisir(ReperesMateriel.FICHE_NOM, "Portail")
        ecran.toucherTexte("Annuler")
        ecran.attendreTexte("Abandonner cette fiche ?")
        ecran.toucherTexte("Continuer la saisie")
        ecran.amenerTag(ReperesMateriel.FICHE_NOM).assertTextContains("Portail")
        ecran.toucherTexte("Annuler")
        ecran.toucherTag(ReperesMateriel.FICHE_ABANDONNER)
        ecran.attendreDisparitionTag(ReperesMateriel.FICHE_ENREGISTRER)
        assertEquals(0, recues("POST /api/materiel"))
    }

    /** Le même balayage ferme une fiche vide et laisse une fiche commencée : sa saisie ne part pas d'un geste. */
    @Test
    fun balayerNeFermePasUneFicheEntamee() {
        fun balayer() = ecran.amenerTag(ReperesMateriel.FICHE_NOM).performTouchInput { swipeDown(startY = centerY, endY = centerY + 2_000f) }
        ouvrir()
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        balayer()
        ecran.attendreDisparitionTag(ReperesMateriel.FICHE_ENREGISTRER)
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        saisir(ReperesMateriel.FICHE_NOM, "Portail")
        balayer()
        ecran.waitForIdle()
        ecran.amenerTag(ReperesMateriel.FICHE_NOM).assertTextContains("Portail")
    }

    /** #838 : le périmètre du rangement se choisit à côté du lieu exact, se lit sur la carte, et passe à la fiche suivante. */
    @Test
    fun lePerimetreDuRangementSeSaisitEtSeLitSurLaCarte() {
        residence.materiel.perimetreDuRangement = true
        ouvrir(contrat = VersionContrat.PERIMETRE_DU_RANGEMENT.toString())
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        saisir(ReperesMateriel.FICHE_NOM, "Portail")
        saisir(ReperesMateriel.FICHE_LIEU, "Local eau")
        ecran.toucherTag(ReperesMateriel.FICHE_PERIMETRE)
        ecran.toucherTag("${ReperesMateriel.FICHE_PERIMETRE}.choix.bat_a")
        ecran.toucherTag(ReperesMateriel.FICHE_ENREGISTRER)
        ecran.attendreTexte("Fiche ajoutée")
        assertTrue(residence.materiel.dernierCorps, "\"rangement_perimetre\":[\"bat_a\"]" in residence.materiel.dernierCorps)
        ecran.attendreTexte("Bâtiment A › Toit${Separateur.tiret}Local eau")
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        ecran.attendreTag("${ReperesMateriel.FICHE_PERIMETRE}.lieu", useUnmergedTree = true)
    }

    /** #838 : corrigé, le nouveau lieu part ; le dernier retiré, c'est « Toute la copropriété », comme le site — jamais une liste vide. */
    @Test
    fun corrigerPuisRetirerLePerimetreDuRangement() {
        residence.materiel.perimetreDuRangement = true
        ouvrir("cle", contrat = VersionContrat.PERIMETRE_DU_RANGEMENT.toString())
        ecran.toucherTag(ReperesMateriel.carte(1))
        fun toucherLeLieu(code: String, envoye: String) {
            ecran.toucherTag(geste("corriger", 1))
            ecran.toucherTag(ReperesMateriel.FICHE_PERIMETRE)
            ecran.toucherTag("${ReperesMateriel.FICHE_PERIMETRE}.choix.$code")
            ecran.toucherTag(ReperesMateriel.FICHE_ENREGISTRER)
            ecran.attendreDisparitionTag(ReperesMateriel.FICHE_ENREGISTRER)
            assertTrue(residence.materiel.dernierCorps, "\"rangement_perimetre\":[\"$envoye\"]" in residence.materiel.dernierCorps)
        }
        toucherLeLieu("bat_a", envoye = "bat_a")
        toucherLeLieu("bat_a", envoye = FixturesPerimetres.CODE_PAR_DEFAUT)
    }

    @Test
    fun uneInstallationPlusAncienneNeProposePasLePerimetreDuRangement() {
        ouvrir()
        ecran.toucherTag(ReperesMateriel.AJOUTER)
        ecran.amenerTag(ReperesMateriel.FICHE_LIEU)
        ecran.onNodeWithTag(ReperesMateriel.FICHE_PERIMETRE).assertDoesNotExist()
    }

    /** Une photo ajoutée à une fiche qui existe est déjà gardée : il n'y a rien à abandonner. */
    @Test
    fun unePhotoDejaGardeeNeRetientPasLaFiche() {
        ouvrir("cle")
        ecran.toucherTag(ReperesMateriel.carte(1))
        ecran.toucherTag(geste("corriger", 1))
        ecran.toucherTag(ReperesMateriel.FICHE_GALERIE)
        ecran.attendreTag(ReperesMateriel.ficheRetirerPhoto(0))
        ecran.toucherTexte("Annuler")
        ecran.attendreDisparitionTag(ReperesMateriel.FICHE_ENREGISTRER)
        assertEquals(1, recues("POST /api/materiel/1/photos"))
    }

    @Test
    fun lesArchivesSeRestaurentEtLeConseilNeSupprimePas() {
        ouvrir("cle")
        ecran.toucherTag(ReperesMateriel.carte(1))
        ecran.toucherTag(geste("archiver", 1))
        ecran.attendreTexte("C-04 rejoindra les Archives.")
        ecran.toucherTag(ReperesMateriel.CONFIRMER)
        ecran.attendreTexte("Archivé")
        ecran.toucherTag(ReperesMateriel.ARCHIVES)
        ecran.amenerTag(geste("restaurer", 1))
        assertTrue("réservé à l'administrateur", ecran.onAllNodesWithTag(geste("supprimer", 1)).fetchSemanticsNodes().isEmpty())
        ecran.toucherTag(geste("restaurer", 1))
        ecran.attendreTexte("Restauré")
    }

    @Test
    fun lAdministrateurSupprimeUneFicheArchivee() {
        ouvrir(administrateur = true)
        ecran.toucherTag(ReperesMateriel.ARCHIVES)
        ecran.toucherTag(ReperesMateriel.carte(5))
        ecran.toucherTag(geste("supprimer", 5))
        ecran.attendreTexte("C-01 « Ancienne cave », son historique et ses photos")
        ecran.toucherTag(ReperesMateriel.CONFIRMER)
        ecran.attendreTexte("Fiche supprimée")
        ecran.attendreDisparitionTag(ReperesMateriel.ARCHIVES)
    }

    @Test
    fun laPerteSeConfirmeEtLaPanneOuvreUnDossier() {
        ouvrir("cle")
        ecran.toucherTag(ReperesMateriel.carte(2))
        ecran.toucherTag(geste("perdre", 2, 51))
        ecran.attendreTexte("Ascenseurs du Parc (fictif) a perdu C-05 ? L’exemplaire ne compte plus parmi ceux qui restent.")
        ecran.toucherTag(ReperesMateriel.CONFIRMER)
        ecran.attendreTexte("1 exemplaire perdu")
        ecran.toucherTag(geste("historique", 2))
        ecran.attendreTexte("perdu${Separateur.point}noté par Alix DEMO")
        ecran.toucherTag(ReperesMateriel.bandeau("materiel"))
        ecran.toucherTag(ReperesMateriel.carte(3))
        ecran.toucherTag(geste("dossier", 3))
        ecran.attendreQue("un dossier s'ouvre, la panne choisie") { ouvertes == listOf(Destination.Page("mes-demandes", "nouvelle", "panne")) }
    }

    @Test
    fun laRechercheEtLesFiltres() {
        ouvrir()
        saisir(ReperesMateriel.RECHERCHE, "echelle")
        ecran.amenerTag(ReperesMateriel.carte(4))
        ecran.attendreDisparitionTag(ReperesMateriel.carte(1))
        saisir(ReperesMateriel.RECHERCHE, "ancienne")
        ecran.attendreTexte("Rien ne correspond hors des Archives")
        saisir(ReperesMateriel.RECHERCHE, "")
        ecran.toucherTag(ReperesMateriel.suivi("EnRetard"))
        ecran.attendreDisparitionTag(ReperesMateriel.carte(1))
        ecran.toucherTag(ReperesMateriel.nature("materiel"))
        ecran.attendreTexte("Rien ne correspond")
        ecran.attendreTexte("Étiquettes du matériel (PDF)")
    }

    private companion object {
        /** L'identifiant que le serveur simulé donne à la première fiche ajoutée ; les suivants s'enchaînent. */
        const val NEUVE = 100
    }
}
