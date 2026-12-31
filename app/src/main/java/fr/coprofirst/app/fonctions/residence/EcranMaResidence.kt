// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.residence

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.largeurDeLecture
import fr.coprofirst.app.commun.Actualisable
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.CibleSignalement
import fr.coprofirst.app.commun.EtatAccordeon
import fr.coprofirst.app.commun.PageHorsLigne
import fr.coprofirst.app.commun.ServiceSignalementsApi
import fr.coprofirst.app.commun.miseenpage.FicheOuFeuille
import fr.coprofirst.app.commun.miseenpage.LocalPageDuCarnet
import fr.coprofirst.app.commun.miseenpage.OccuperLaColonneDeFiche
import fr.coprofirst.app.commun.onglets.BarreOnglets
import fr.coprofirst.app.commun.perimetres.Perimetre
import fr.coprofirst.app.commun.pieces.AvisOuverture
import fr.coprofirst.app.commun.pieces.Visionneuse
import fr.coprofirst.app.commun.pieces.rememberOuverture
import fr.coprofirst.app.fonctions.annuaire.AncreAnnuaire
import fr.coprofirst.app.fonctions.annuaire.EcranAnnuaire
import fr.coprofirst.app.fonctions.annuaire.ServiceAnnuaire
import fr.coprofirst.app.fonctions.annuaire.ServiceAnnuaireApi
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.navigation.OngletDuSite
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.navigation.ouverts
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte

/** Les repères des tests d'interface : les identifiants d'accessibilité de l'iOS. */
object ReperesResidence {
    const val SYNDIC = "residence.syndic"
    const val PERIMETRE = "carnet.perimetre"
    const val QUESTION = "reglement.question"
    const val POSER = "reglement.poser"
    const val FONDEMENTS = "avis.fondements"
    const val FERMER = "residence.feuille.ok"
    fun rubrique(rubrique: RubriqueFiche) = "residence.rubrique.${rubrique.id}"
    fun equipement(cle: String) = "carnet.equipement.$cle"
    fun question(id: Int) = "reglement.question.$id"
    fun fondement(renvoi: String) = "avis.fondement.$renvoi"
    fun section(section: SectionAvis) = "avis.section.${section.name.lowercase()}"
    fun extrait(renvoi: String?) = renvoi?.let { "avis.extrait.$it" } ?: "avis.extrait"
}

/** Les onglets que l'écran sait rendre ; leurs libellés, leur ordre et leurs réserves viennent du site. */
object OngletsResidence {
    /** L'identifiant de la page dans `pages.ts`. */
    const val PAGE = "residence"
    const val FICHE = "fiche"
    const val CARNET = "carnet"
    const val REGLEMENT = "reglement"
    private val rendus = setOf(FICHE, CARNET, REGLEMENT)

    /**
     * Les onglets que ce compte ouvre (`OngletsDuSite.ouverts`), moins le Règlement quand
     * l'administration n'a pas ouvert l'assistant (`accesReglement == false`) ; tant qu'elle
     * n'a pas répondu (`null`), l'onglet reste, comme sur le site.
     */
    fun ouverts(droits: DroitsOnglet, accesReglement: Boolean?): List<OngletDuSite> =
        OngletsDuSite.ouverts(PAGE, droits).filter { it.id in rendus && (it.id != REGLEMENT || accesReglement != false) }
}

/** Où se rangent les copies des rapports ouverts (`Ouverture.fichier`). */
internal const val RAPPORTS = "rapports"

/** Les natures de ce que l'écran ouvre à côté de lui (`FicheOuFeuille`, `rangeeChoisie`). */
internal const val NATURE_AVIS = "avis-reglement"
internal const val NATURE_SYNDIC = "syndic"

/** Ce que l'écran ouvre par-dessus lui : un avis, ou l'annuaire placé sur le syndic. */
sealed interface PageOuverte {
    data class Avis(val question: QuestionReglement) : PageOuverte
    data object Syndic : PageOuverte
}

/** « Ma résidence » (page `residence`, #17) : l'écran du registre. */
@Composable
fun EcranMaResidence(contexte: ContexteDeMenu) {
    val service = remember(contexte.session) { ServiceResidenceApi(contexte.session) }
    val annuaire = remember(contexte.session) { ServiceAnnuaireApi(contexte.session) }
    PageHorsLigne { EcranMaResidence(service, annuaire, contexte.droits, contexte.session, contexte.ouvrir, contexte.ongletVise) }
}

/**
 * « Ma résidence », comme l'iOS (`ResidenceView`) : la Fiche, le Carnet d'entretien et le
 * Règlement — ces deux derniers réservés aux propriétaires et au conseil syndical.
 *
 * ⚠️ Divergence déclarée : en fenêtre étroite, l'iOS POUSSE l'avis d'une question et l'annuaire
 * du syndic dans la pile de l'onglet ; ici ils s'ouvrent dans une feuille pleine hauteur (« OK »,
 * geste de retour), la barre du haut n'offrant pas de retour à une sous-page d'un écran. En
 * fenêtre large, comme l'iOS, ils s'ouvrent à côté de la page (`FicheOuFeuille`, #69).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EcranMaResidence(
    service: ServiceResidence,
    annuaire: ServiceAnnuaire,
    droits: DroitsOnglet,
    session: SessionOuverte?,
    porte: (Destination) -> Boolean = { false },
    ongletVise: OngletVise? = null,
) {
    // La porte peut viser un onglet (`Destination.Page.onglet`) : une alerte du Règlement y mène (#701).
    var onglet by rememberSaveable(ongletVise) { mutableStateOf(ongletVise?.onglet ?: OngletsResidence.FICHE) }
    var accesReglement by remember { mutableStateOf<Boolean?>(null) }
    var relecture by rememberSaveable { mutableIntStateOf(0) }
    var destination by remember { mutableStateOf<PageOuverte?>(null) }
    // Le bandeau ouvert de la Fiche se garde d'un onglet à l'autre ; un lien vers un document ou un rapport y vise sa rubrique (#840).
    val plis = rememberSaveable(saver = EtatAccordeon.Saver) { EtatAccordeon() }
    var cible by rememberSaveable(ongletVise) { mutableStateOf(CibleDeLaFiche.deLAncre(ongletVise?.sous)) }
    // La page tient la colonne de fiche en fenêtre large : l'avis, le syndic, l'affaire du carnet.
    OccuperLaColonneDeFiche()
    LaunchedEffect(droits.proprioOuCS) {
        if (!droits.proprioOuCS) return@LaunchedEffect
        // Une réponse en échec ne masque rien : l'onglet ouvert dira l'erreur.
        accesReglement = try {
            service.accesReglement()
        } catch (_: ErreurService) {
            true
        }
    }
    val ouverts = OngletsResidence.ouverts(droits, accesReglement)
    // Un onglet qui se ferme (rôle, accès retiré) ramène sur la Fiche.
    val actif = onglet.takeIf { id -> ouverts.any { it.id == id } } ?: OngletsResidence.FICHE
    val ouverture = session?.let { rememberOuverture(it) }
    // 🚩 la réponse de l'assistant (#282) : seulement si l'installation sert la modération.
    val signalements = remember(session) {
        session?.takeIf { it.installation.sertLePlancher }?.let { ServiceSignalementsApi(it) }
    }
    val ouvrir = OuvrirFiche(
        document = { ouverture?.document(it.id, it.fichier, it.titre) },
        rapport = { ouverture?.fichier(RAPPORTS, it.id.toString(), it.fichier, "rapport-${it.id}", it.titre, appel = ServiceResidenceApi.rapport(it.id)) },
        rapportEnCours = ouverture?.enCours?.removePrefix("$RAPPORTS-")?.toIntOrNull(),
        syndic = { destination = PageOuverte.Syndic },
        cible = cible,
        vu = { cible = null },
        relire = { relecture++ },
    )
    val fermer = { destination = null }
    val ouvrirAvis: (QuestionReglement) -> Unit = { destination = PageOuverte.Avis(it) }
    /** Une page de la résidence, qu'on tire pour actualiser, à la largeur de lecture ; les onglets en tête, s'il y en a. */
    val corps: @Composable (onglets: Boolean, contenu: @Composable () -> Unit) -> Unit = { onglets, contenu ->
        Actualisable(enCours = false, actualiser = { relecture++ }, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (onglets && ouverts.size > 1) {
                    BarreOnglets(ouverts, actif, marges = PaddingValues(horizontal = Mise.marge)) { onglet = it }
                }
                Column(
                    Modifier.largeurDeLecture().fillMaxWidth().padding(horizontal = Mise.marge, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(Mise.ecart),
                ) {
                    ouverture?.let { AvisOuverture(it) }
                    contenu()
                }
            }
        }
    }
    val carnetDEntretien: @Composable () -> Unit = { Carnet(service, droits.cs, session?.installation?.url.orEmpty(), relecture, porte) }
    // Dans le carnet du pliable (#287) : le sommaire à gauche du pli, la page choisie en face.
    val pageDuCarnet = LocalPageDuCarnet.current
    val sommaire = PageDuSommaire.sommaire(droits.locataire, ouverts)
    val choisie = pageDuCarnet?.let { PageDuSommaire.choisie(sommaire, it.value) }
    if (pageDuCarnet != null && choisie != null) {
        // Une rubrique lit la Fiche, qui dira laquelle porte le document visé.
        LaunchedEffect(cible) { if (cible != null && choisie !is PageDuSommaire.Rubrique) pageDuCarnet.value = PageDuSommaire.Rubrique(RubriqueFiche.Identite).cle }
        Sommaire(sommaire) { pageDuCarnet.value = it.cle }
        // La page choisie se tient dans la colonne de fiche ; ce qu'elle ouvre (un document, une
        // question, le syndic) s'empile au-dessus d'elle, et une affaire du carnet par la porte.
        FicheOuFeuille(NATURE_PAGE_DU_SOMMAIRE, choisie.cle, fermer = {}) {
            Box(Modifier.fillMaxSize()) {
                corps(false) {
                    when (choisie) {
                        is PageDuSommaire.Rubrique -> Chargement(
                            charger = { service.fiche() },
                            cle = relecture,
                            hauteurAnimee = false,
                            squelette = { RubriqueDeLaFiche(choisie.rubrique, ApercuResidence.fiche, null, OuvrirFiche()) },
                        ) { contenu, _ ->
                            SuivreLaCible(contenu, ouvrir) { pageDuCarnet.value = PageDuSommaire.Rubrique(it).cle }
                            RubriqueDeLaFiche(choisie.rubrique, contenu, session, ouvrir)
                        }
                        is PageDuSommaire.Onglet -> when (choisie.onglet.id) {
                            OngletsResidence.CARNET -> carnetDEntretien()
                            // « Voir le règlement dans la Fiche » : la rubrique du règlement, à sa place dans le sommaire.
                            else -> Reglement(service, droits.cs, relecture, {
                                pageDuCarnet.value = PageDuSommaire.Rubrique(RubriqueFiche.Reglement).cle
                            }, ouvrirAvis)
                        }
                    }
                }
                if (destination != null) Box(Modifier.fillMaxSize().background(LocalCouleurs.current.bg)) { DestinationOuverte(destination, fermer, signalements, annuaire, session) }
                ouverture?.let { Box(if (it.montre != null) Modifier.fillMaxSize().background(LocalCouleurs.current.bg) else Modifier) { Visionneuse(it) } }
            }
        }
        return
    }
    corps(true) {
        when (actif) {
            OngletsResidence.CARNET -> carnetDEntretien()
            OngletsResidence.REGLEMENT -> Reglement(service, droits.cs, relecture, {
                cible = CibleDeLaFiche.Rubrique(RubriqueFiche.Reglement)
                onglet = OngletsResidence.FICHE
            }, ouvrirAvis)
            else -> Chargement(
                charger = { service.fiche() },
                cle = relecture,
                hauteurAnimee = false,
                squelette = { OngletFiche(ApercuResidence.fiche, null, droits.locataire, OuvrirFiche(), remember { EtatAccordeon() }) },
            ) { contenu, _ ->
                OngletFiche(contenu, session, droits.locataire, ouvrir, plis)
            }
        }
    }
    // Les documents s'ouvrent dans l'app (#274) : à côté de la page en fenêtre large.
    ouverture?.let { Visionneuse(it) }
    // En fenêtre large, l'avis et l'annuaire du syndic s'ouvrent À CÔTÉ de la page (#69,
    // coprofirst-ios#279) ; en fenêtre étroite, dans leur feuille.
    DestinationOuverte(destination, fermer, signalements, annuaire, session)
}

/** L'avis d'une question ou l'annuaire placé sur le syndic : à côté de la page, dans sa feuille, ou au-dessus d'elle. */
@Composable
private fun DestinationOuverte(
    destination: PageOuverte?,
    fermer: () -> Unit,
    signalements: ServiceSignalementsApi?,
    annuaire: ServiceAnnuaire,
    session: SessionOuverte?,
) {
    when (destination) {
        is PageOuverte.Avis -> FicheOuFeuille(NATURE_AVIS, destination.question.id.toString(), fermer) {
            FeuilleResidence(stringResource(R.string.avis_titre), fermer) {
                val question = destination.question
                val signaler: (suspend (String) -> Unit)? = signalements?.let { envoi ->
                    { motif: String -> envoi.signalerAuConseil(CibleSignalement.questionReglement(question.id), motif) }
                }
                AvisReglement(question, signaler)
            }
        }
        PageOuverte.Syndic -> FicheOuFeuille(NATURE_SYNDIC, NATURE_SYNDIC, fermer) {
            FeuilleResidence(stringResource(R.string.annuaire_titre), fermer, defile = false) {
                EcranAnnuaire(annuaire, session, AncreAnnuaire.Syndic)
            }
        }
        null -> Unit
    }
}

@Composable
private fun Carnet(service: ServiceResidence, cs: Boolean, adresse: String, relecture: Int, porte: (Destination) -> Boolean) {
    var perimetre by rememberSaveable { mutableStateOf<String?>(null) }
    var perimetres by remember { mutableStateOf<List<Perimetre>>(emptyList()) }
    val plis = rememberSaveable(saver = EtatAccordeon.Saver) { EtatAccordeon() }
    LaunchedEffect(Unit) {
        perimetres = try {
            service.perimetres()
        } catch (_: ErreurService) {
            emptyList()
        }
    }
    Chargement(
        charger = { service.carnet(perimetre) },
        cle = relecture to perimetre,
        squelette = { OngletCarnet(ApercuResidence.carnet, emptyList(), null, false, "", { false }, remember { EtatAccordeon() }, {}) },
    ) { carnet, _ ->
        OngletCarnet(carnet, perimetres, perimetre, cs, adresse, porte, plis) {
            perimetre = it
            plis.autreListe()
        }
    }
}

@Composable
private fun Reglement(
    service: ServiceResidence,
    cs: Boolean,
    relecture: Int,
    ouvrirFiche: () -> Unit,
    ouvrir: (QuestionReglement) -> Unit,
) {
    // Une question posée ici passe en tête ; le serveur la rendra au prochain chargement.
    val nouvelles = remember { mutableStateListOf<QuestionReglement>() }
    Chargement(
        charger = { service.reglement() },
        cle = relecture,
        squelette = {
            OngletReglement(EtatReglement(true, true), listOf(ApercuResidence.question), cs, service, {}, {}, {})
        },
    ) { (etat, questions), _ ->
        val anciennes = questions.filter { q -> nouvelles.none { it.id == q.id } }
        OngletReglement(etat, nouvelles + anciennes, cs, service, ouvrirFiche, { nouvelles.add(0, it) }, ouvrir)
    }
}
