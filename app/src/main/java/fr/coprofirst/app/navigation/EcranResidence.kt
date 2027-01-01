// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mouvement
import fr.coprofirst.app.charte.Pictogrammes
import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.BandeauInstallationSuspendue
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.LangueDeLInterface.selon
import fr.coprofirst.app.commun.LocalHorsLigne
import fr.coprofirst.app.commun.LocalSaisieAffaire
import fr.coprofirst.app.commun.audience.CheminsDeLApp
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.audience.FenetreMesure
import fr.coprofirst.app.commun.audience.LocalMesureAudience
import fr.coprofirst.app.commun.audience.PageVue
import fr.coprofirst.app.commun.audience.QuestionMesure
import fr.coprofirst.app.commun.miseenpage.ColonneDeFiche
import fr.coprofirst.app.commun.miseenpage.ListeDeLaFiche
import fr.coprofirst.app.commun.miseenpage.LocalColonneDeFiche
import fr.coprofirst.app.commun.miseenpage.LocalFicheParDessus
import fr.coprofirst.app.commun.miseenpage.LocalJourDuCarnet
import fr.coprofirst.app.commun.miseenpage.LocalPageDuCarnet
import fr.coprofirst.app.commun.miseenpage.PageEtColonneDeFiche
import fr.coprofirst.app.commun.miseenpage.ficheLocale
import fr.coprofirst.app.entree.PorteMotDePasseTemporaire
import fr.coprofirst.app.entree.PorteMoyensDEntree
import fr.coprofirst.app.entree.PortePasskeyAEnregistrer
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.audience.CheminDuSite
import fr.coprofirst.app.session.audience.ResidenceMesuree

/**
 * La résidence ouverte, comme `OngletsView` de l'iOS : la barre du bas (les 4 premières
 * pages de l'ordre servi, puis « Plus »), et la page choisie, ouverte par le registre ; en
 * haut, le titre et le sous-titre que l'écran déclare (`EnTeteDeBarre`), la cloche, qui ouvre
 * les notifications en feuille (`Cloche`), avec son point « non lues » (`CompteurNonLues`).
 * La porte (`ContexteDeMenu.ouvrir`, #85) y mène d'un écran à une page, à la fiche d'un
 * élément — poussée par-dessus la page ouverte — ou à la cloche, par `Aiguillage`.
 */
@Composable
fun EcranResidence(
    session: SessionOuverte,
    sortie: GestesDeSortie,
    apparence: Apparence,
    /**
     * L'écran qu'un lien d'application vise (#147, `LienDuSite`), à l'ouverture de la
     * résidence ou dans la résidence ouverte ; `lienSuivi` le rend à l'entrée une fois posé.
     */
    lien: Destination? = null,
    /** Son ouverture (#407) : une résidence neuve à chacune, et le compte s'il est déjà lu (#391) ; `null` : un écran seul, en test. */
    ouverture: OuvertureResidence? = null,
    /** Ce qui vient par-dessus la résidence, jamais par-dessus la porte d'un mot de passe temporaire : « Garder la session ? » (#391). */
    parDessus: (@Composable () -> Unit)? = null,
    lienSuivi: () -> Unit = {},
) {
    val parcours: ParcoursResidence = viewModel(
        key = session.installation.url + ouverture?.id.orEmpty(),
        factory = viewModelFactory { initializer { ParcoursResidence(session, ServiceCompteApi(session), lu = ouverture?.compte) } },
    )
    val etat by parcours.etat.collectAsStateWithLifecycle()
    val enConsultation = LocalHorsLigne.current.consultation != null
    LaunchedEffect(parcours, enConsultation) { parcours.consulter(enConsultation) }
    LangueDuCompte(etat.langueLue, etat.langueDuCompte)
    // #371 : un mot de passe temporaire tient la résidence derrière sa porte ; choisi, elle
    // s'ouvre en fondu, celui de l'entrée dans une résidence (comme l'iOS). Puis la passkey à
    // enregistrer (#638) : le serveur admet d'abord le changement du mot de passe, comme le site.
    // Puis ce qui ouvre encore le compte après une réinitialisation (#758), qui se remet à plus tard.
    val porte = when {
        etat.motDePasseAChanger -> Porte.MOT_DE_PASSE
        etat.passkeyAEnregistrer -> Porte.PASSKEY
        etat.moyensARevoir -> Porte.MOYENS
        else -> Porte.AUCUNE
    }
    val avis = remember(parcours) { AvisDuGeste() }
    AnimatedContent(
        porte,
        transitionSpec = { fadeIn(tween(DUREE_PORTE_MS, easing = Mouvement.sortie)).togetherWith(fadeOut(tween(DUREE_PORTE_MS / 2))) },
        label = "porte",
    ) { fermee ->
        val relire: suspend () -> Boolean = { parcours.relireDroits() != null }
        when (fermee) {
            Porte.MOT_DE_PASSE -> PorteMotDePasseTemporaire(session, sortie, relire)
            Porte.PASSKEY -> PortePasskeyAEnregistrer(session, sortie, relire)
            Porte.MOYENS -> PorteMoyensDEntree(session, sortie, parcours, avis)
            Porte.AUCUNE -> {
                val question = questionMesure(parcours, etat)
                ResidenceOuverte(session, sortie, apparence, lien, lienSuivi, parcours, etat, question, avis)
                // Une feuille à la fois : la question de la mesure (#757) attend « Garder la session ? », le réseau, et l'écran d'un lien.
                val libre = parDessus == null && lien == null && !enConsultation
                FenetreMesure(question, libre && etat.questionAPoser, session.installation, avis, parcours::fermerLaQuestion)
                parDessus?.invoke()
            }
        }
    }
}

/** La question de la mesure d'audience (#757), pour la fenêtre de l'ouverture et le Profil. */
@Composable
private fun questionMesure(parcours: ParcoursResidence, etat: EtatResidence): QuestionMesure {
    val mesure = LocalMesureAudience.current
    return QuestionMesure(etat.reponseMesure, etat.questionReposee, parcours::reporterLaQuestion) { accepte -> parcours.repondreMesure(accepte, mesure) }
}

/** Ce qui tient la résidence fermée, d'après GET /auth/me. */
private enum class Porte { AUCUNE, MOT_DE_PASSE, PASSKEY, MOYENS }

/** La durée du fondu de la porte : celle de l'entrée (`NavigationEntree`). */
private const val DUREE_PORTE_MS = 220

/** La résidence ouverte, derrière la porte d'un mot de passe temporaire (#371) ou d'une passkey à enregistrer (#638). */
@Composable
private fun ResidenceOuverte(
    session: SessionOuverte,
    sortie: GestesDeSortie,
    apparence: Apparence,
    lien: Destination?,
    lienSuivi: () -> Unit,
    parcours: ParcoursResidence,
    etat: EtatResidence,
    question: QuestionMesure,
    /** Ce qui se dit par-dessus la page, au-dessus de la barre du bas : la réponse à la question (#757). */
    avis: AvisDuGeste,
) {
    val pages = parcours.pagesOuvertes(etat.droits)
    val barre = pages.take(ParcoursResidence.VISIBLES)
    val plus = pages.drop(ParcoursResidence.VISIBLES)
    // Une page que les droits retirent (relus) ne reste pas ouverte : l'accueil la remplace — le
    // fil, sinon la première page servie, sinon « Plus », sur le Profil (#333, comme l'iOS).
    val accueil = OrdrePages.accueil(barre)
    val onglet = etat.onglet.takeIf { it == EtatResidence.PLUS || barre.any { p -> p.id == it } } ?: accueil ?: EtatResidence.PLUS
    var pageDePlus by rememberSaveable { mutableStateOf<String?>(null) }
    // L'onglet de la page ouverte que la porte vise (#657) : oublié dès qu'on la quitte.
    var ongletVise by rememberSaveable { mutableStateOf<OngletVise?>(null) }
    var demandesDOnglet by rememberSaveable { mutableIntStateOf(0) }
    // La fiche ouverte par la porte : sa nature et son identifiant (`Destination.Element`).
    var ficheNature by rememberSaveable { mutableStateOf<String?>(null) }
    var ficheId by rememberSaveable { mutableStateOf<String?>(null) }
    // La fiche s'est ouverte depuis une liste : en paysage, elle se tient à côté d'elle — même
    // poussée en portrait puis la tablette tournée (#69, l'écran reconstruit en garde la trace).
    var ficheDUneListe by rememberSaveable { mutableStateOf(false) }
    // Sa liste est-elle encore là ? Quittée pour un onglet sans liste, la fiche se tait (#817).
    var listeDeLaFiche by rememberSaveable { mutableStateOf(ListeDeLaFiche.Attendue) }
    // Le jour du Fil ouvert dans le carnet (#242) : gardé avec la page et dans le marque-page.
    val jourDuCarnet = rememberSaveable { mutableStateOf<String?>(null) }
    // La page de « Ma résidence » en face de son sommaire, dans le carnet (#287) : gardée de même.
    val pageDuCarnet = rememberSaveable { mutableStateOf<String?>(null) }
    val barreDuHaut = remember { BarreDuHaut() }
    // La fiche ouverte dans la colonne d'une fenêtre large pose SA barre dans sa colonne (#69).
    val barreDeFiche = remember { BarreDuHaut() }
    // La colonne se sauve avec l'écran, pour sa reconstruction (#69, la mémoire des sélections).
    val colonne = rememberSaveable(session.installation.url, saver = ColonneDeFiche.Sauvegarde) { ColonneDeFiche() }
    var clocheOuverte by rememberSaveable { mutableStateOf(false) }
    var residencesOuvertes by rememberSaveable { mutableStateOf(false) }
    // Ce que le compte est ici, relu : retenu pour la feuille « Résidences » de l'appareil (#180).
    LaunchedEffect(etat.roles) { etat.roles?.let { sortie.noterRoles(session.installation, it.statut, it.roles) } }
    val notifications = Cloche.page
    val residence = session.installation.url
    // Le nombre de non lues de la cloche se relit à l'ouverture de la résidence.
    LaunchedEffect(parcours) { parcours.relireNonLues() }
    // Et à l'arrivée d'une notification push pour elle, app ouverte (#280, `presentation` de l'iOS).
    LaunchedEffect(parcours) { CompteurNonLues.partage.relectures.collect { if (it == residence) parcours.relireNonLues() } }
    // La mesure d'audience (#144) suit la résidence ouverte et le choix relu du compte.
    val mesure = LocalMesureAudience.current
    DisposableEffect(mesure, parcours) {
        mesure?.courante = { ResidenceMesuree(session, parcours.etat.value.refusMesure) }
        onDispose { mesure?.courante = { null } }
    }

    // Une barre vide (aucun public servi) ouvre le Profil, pour qu'on puisse au moins s'en déconnecter (#333).
    val enPlus = if (onglet == EtatResidence.PLUS) pageDePlus ?: PagesDePlus.profil.id.takeIf { barre.isEmpty() } else null
    val ouverte: PageDeNavigation? = when {
        onglet != EtatResidence.PLUS -> barre.firstOrNull { it.id == onglet }
        else -> enPlus?.let { id -> plus.firstOrNull { it.id == id } ?: PagesDePlus.fixe(id) }
    }
    val fiche = ficheNature?.let { RegistreDesMenus.fiches[it] }
    val titreFiche = fiche?.let { stringResource(it.titre) }

    fun fermerFiche() {
        ficheNature = null
        ficheId = null
        ficheDUneListe = false
    }

    fun aller(id: String) {
        parcours.choisir(id)
        pageDePlus = null
        ongletVise = null
        fermerFiche()
    }
    fun viser(vise: OngletVise?) {
        demandesDOnglet += 1
        ongletVise = vise?.copy(demande = demandesDOnglet)
    }
    val ouvrir: (Destination) -> Boolean = { destination ->
        val aiguillage = Aiguillage.aiguiller(destination, barre.map { it.id }, plus.map { it.id }, RegistreDesMenus.fiches.keys, notifications != null)
        // La cloche est une feuille : tout autre écran demandé la referme d'abord (l'iOS).
        if (aiguillage != Aiguillage.Aucun) clocheOuverte = aiguillage == Aiguillage.Cloche
        when (aiguillage) {
            is Aiguillage.Onglet -> {
                aller(aiguillage.id)
                viser(aiguillage.vise)
            }
            is Aiguillage.PageDePlus -> {
                aller(EtatResidence.PLUS)
                pageDePlus = aiguillage.id
                viser(aiguillage.vise)
            }
            is Aiguillage.Fiche -> {
                ficheDUneListe = colonne.occupee
                listeDeLaFiche = ListeDeLaFiche.Attendue
                ficheNature = aiguillage.element.nature
                ficheId = aiguillage.element.id
            }
            Aiguillage.Cloche, Aiguillage.Aucun -> Unit
        }
        aiguillage != Aiguillage.Aucun
    }
    // Ce qu'un écran de menu reçoit : la page, sa barre, et le compte tel que la résidence l'a lu (#538).
    fun contexteDe(page: PageDeNavigation, barreDeLEcran: BarreDuHaut) = ContexteDeMenu(
        page, session, etat.droits, sortie, apparence, barreDeLEcran, ouvrir, parcours::relireDroits, etat.logement, etat.idDuCompte,
        questionMesure = question,
    )
    // Le marque-page d'un pliable (#242) : rouvrir où l'on avait refermé ; un lien, posé après, l'emporte.
    val ici = MarquePage(onglet, pageDePlus, ficheNature, ficheId, jourDuCarnet.value, colonne.occupee && ficheId != null, pageDuCarnet.value)
    MarquePageDeLaResidence(residence, ici) { marque ->
        if (marque.onglet == EtatResidence.PLUS || barre.any { it.id == marque.onglet }) parcours.choisir(marque.onglet)
        pageDePlus = marque.pageDePlus
        ficheNature = marque.ficheNature
        ficheId = marque.ficheId
        jourDuCarnet.value = marque.jour
        pageDuCarnet.value = marque.page
        ficheDUneListe = marque.enColonne // sinon, plié puis déplié, elle reviendrait sans sa liste (#817)
        if (marque.enColonne) colonne.retenir()
    }
    PoserLeLien(lien, etat.droitsConnus, parcours, avis, ouvrir, lienSuivi) { aller(accueil ?: EtatResidence.PLUS) }
    PageVue(
        when {
            fiche != null -> CheminsDeLApp.fiche(ficheNature, ficheId)
            ouverte?.id == PagesDePlus.profil.id -> CheminDuSite.PROFIL
            else -> ouverte?.let { CheminDuSite.page(it.id) }
        },
    )
    // La barre latérale ouvre toute page comme « Plus » l'ouvre : le même état (onglet, page de
    // « Plus », fiche) sert les deux présentations, et passer de l'une à l'autre garde la page.
    val choisirDansLaLaterale: (String) -> Unit = { id ->
        if (barre.any { it.id == id }) {
            aller(id)
        } else {
            aller(EtatResidence.PLUS)
            pageDePlus = id
        }
    }
    // La présentation suit la LARGEUR disponible et le PLI, jamais l'appareil (#69, #242, comme l'iOS).
    val posture = LocalPosture.current
    BoxWithConstraints {
        val presentation = PresentationNavigation.pour(maxWidth, posture)
        val laterale = presentation == PresentationNavigation.Laterale
        val intercalaires = presentation == PresentationNavigation.Carnet
        // En paysage (et dans le carnet), la fiche d'une liste se tient à côté d'elle ; en portrait, elle se pousse par-dessus,
        // la barre latérale gardée (#69, coprofirst-ios#308). Un envoi parti retient la disposition où il est né (#823).
        val voulue = Disposition(laterale || intercalaires, presentation.ficheACote(maxWidth, maxHeight), intercalaires)
        val pageMontree = remember { booleanArrayOf(true) }
        val (large, aCote, carnet) = dispositionTenue(voulue, perdante = pageMontree[0])
        // Une liste occupe la colonne de fiche : sa page et la fiche qu'elle ouvre côte à côte (#69) ;
        // dans le carnet, la page de gauche et celle de droite, de part et d'autre du pli (#242).
        val enColonne = aCote && colonne.occupee && ouverte != null
        // La page reste à gauche de la fiche qu'une liste a ouverte, en paysage ou dans le carnet ; sinon la fiche a tout l'écran,
        // et la barre du haut est la sienne. Chacune garde sa place dans l'arbre d'une présentation à l'autre (#817).
        val pageAffichee = fiche == null || listeDeLaFiche == ListeDeLaFiche.Partie ||
            ouverte != null && aCote && (enColonne || colonne.retenueALaReconstruction || ficheDUneListe)
        val listeSuivie = listeDeLaFiche.suivante(fiche != null, pageAffichee, enColonne)
        SideEffect {
            listeDeLaFiche = listeSuivie
            pageMontree[0] = pageAffichee
        }
        val ficheVisible = fiche != null && listeSuivie != ListeDeLaFiche.Partie
        SideEffect { colonne.ouverte = if (enColonne && fiche != null) ficheNature.orEmpty() to ficheId.orEmpty() else null }
        // Une seule fiche dans la colonne : celle du registre (la porte) ou celle qu'une liste tient (#69).
        LaunchedEffect(ficheNature, ficheId) { if (ficheNature != null) colonne.locale?.fermer?.invoke() }
        LaunchedEffect(colonne.locale) { if (colonne.locale != null && ficheNature != null) fermerFiche() }
        val retour: (() -> Unit)? = when {
            // Dans la colonne, la fiche se remplace par une autre ; le geste « retour » du système la referme.
            fiche != null && enColonne -> null
            ficheVisible -> ::fermerFiche
            // Dans la barre latérale, une page de « Plus » est une page comme une autre : pas de retour.
            enPlus != null && presentation == PresentationNavigation.Barre -> ({ aller(EtatResidence.PLUS) })
            else -> null
        }
        BackHandler(enabled = retour != null || (enColonne && fiche != null)) { retour?.invoke() ?: fermerFiche() }
        // Le mode de saisie d'une affaire du compte, pour « Nouvelle affaire » et « Modifier » (#178).
        CompositionLocalProvider(LocalSaisieAffaire provides etat.saisieAffaire) {
            CadreResidence(
                titre = barreDuHaut.titre ?: titreFiche?.takeIf { ficheVisible && !enColonne } ?: ouverte?.titre ?: stringResource(R.string.plus),
                sousTitre = barreDuHaut.sousTitre,
                retour = retour,
                barreDuHaut = barreDuHaut,
                cloche = {
                    PastilleResidence(session.installation) { residencesOuvertes = true }
                    if (notifications != null) BoutonCloche(notifications, CompteurNonLues.partage.nombre(residence)) { clocheOuverte = true }
                },
                bandeau = {
                    BandeauInstallationSuspendue(session.installation)
                    BandeauMiseAJour(session)
                },
                laterale = if (laterale) ({ BarreLaterale(pages, ouverte?.id, choisirDansLaLaterale) }) else null,
                tranche = if (intercalaires) ({ Intercalaires(pages, ouverte?.id, choisirDansLaLaterale) }) else null,
                barre = {
                    if (presentation == PresentationNavigation.Barre) NavigationBar {
                        barre.forEach { page ->
                            NavigationBarItem(
                                selected = onglet == page.id,
                                onClick = { aller(page.id) },
                                icon = { Icon(Pictogrammes.icone(page.icone), contentDescription = null) },
                                label = { Text(page.libelle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                        NavigationBarItem(
                            selected = onglet == EtatResidence.PLUS,
                            onClick = { aller(EtatResidence.PLUS) },
                            icon = { Icon(Icons.Filled.MoreHoriz, contentDescription = null) },
                            label = { Text(stringResource(R.string.plus)) },
                        )
                    }
                },
            ) {
                val id = ficheId
                fun contexteDePage(page: PageDeNavigation) = contexteDe(page, barreDuHaut).copy(ongletVise = ongletVise, viseeFaite = { ongletVise = null })
                val contexteDeFiche: (BarreDuHaut) -> ContexteDeMenu? = { barreFiche ->
                    // La fiche reçoit une page à son titre : elle n'est pas une page de la barre.
                    titreFiche?.let {
                        val page = PageDeNavigation(ficheNature.orEmpty(), "", it, it, "")
                        contexteDe(page, barreFiche)
                    }
                }
                val contexteFiche = contexteDeFiche(if (pageAffichee) barreDeFiche else barreDuHaut)
                CompositionLocalProvider(
                    LocalColonneDeFiche provides colonne.takeIf { large },
                    LocalFicheParDessus provides !aCote,
                    LocalJourDuCarnet provides jourDuCarnet.takeIf { carnet },
                    LocalPageDuCarnet provides pageDuCarnet.takeIf { carnet },
                ) {
                    PageEtColonneDeFiche(
                        enColonne && pageAffichee,
                        page = if (pageAffichee) ({
                            if (ouverte != null) RegistreDesMenus.Ecran(contexteDePage(ouverte)) else ListeDePlus(plus, ouvrir = { pageDePlus = it })
                        }) else null,
                        fiche = if (fiche != null && id != null && contexteFiche != null) ({
                            FicheEnColonne(titreFiche.orEmpty(), barreDeFiche, aCote = pageAffichee) { fiche.ecran(contexteFiche, id) }
                        }) else colonne.ficheLocale(),
                        coupe = if (carnet) posture.coupe() else null,
                        poussee = ficheVisible,
                    )
                }
                AvisEphemere(avis, Modifier.fillMaxSize()) {}
            }
            if (residencesOuvertes) {
                FeuilleResidences(session.installation, etat.roles, sortie, parcours::relireDroits) { residencesOuvertes = false }
            }
            if (clocheOuverte && notifications != null) {
                FeuilleNotifications(
                    notifications,
                    contexte = { barre -> contexteDe(notifications, barre) },
                    fermer = { clocheOuverte = false },
                )
            }
        }
    }
}

/**
 * Les entrées fixes de « Plus », comme l'iOS : Profil et À propos (leurs écrans : #21, #27),
 * nommées à la langue de l'interface (#470).
 */
object PagesDePlus {
    val profil: PageDeNavigation
        get() = selon("Profil", "Profile").let { PageDeNavigation("profil", "/profil", it, it, "user") }
    val aPropos: PageDeNavigation
        get() = selon("À propos", "About").let { PageDeNavigation("a-propos", "/a-propos", it, it, "info") }
    private val fixes: List<PageDeNavigation> get() = listOf(profil, aPropos)

    fun fixe(id: String): PageDeNavigation? = fixes.firstOrNull { it.id == id }

    /** Des pages, puis Profil et À propos : « Plus », et la barre latérale (toutes les pages, #69). */
    fun suivies(pages: List<PageDeNavigation>): List<PageDeNavigation> = pages + fixes

    /** L'icône d'une entrée : celle de la page, ou celle de Profil et d'À propos. */
    fun icone(page: PageDeNavigation): ImageVector = when (page.id) {
        profil.id -> Icons.Filled.AccountCircle
        aPropos.id -> Icons.Filled.Info
        else -> Pictogrammes.icone(page.icone)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CadreResidence(
    titre: String,
    sousTitre: String?,
    retour: (() -> Unit)?,
    barreDuHaut: BarreDuHaut,
    cloche: @Composable () -> Unit,
    /** Les bandeaux sous la barre, sur chaque page : l'installation suspendue (#233), l'app à mettre à jour (#791). */
    bandeau: @Composable () -> Unit,
    /** La barre latérale d'une fenêtre large, à gauche de la page (#69) ; `null` : la barre du bas. */
    laterale: (@Composable () -> Unit)?,
    /** Les intercalaires du carnet, sur la tranche droite d'un pliable déplié (#242). */
    tranche: (@Composable () -> Unit)?,
    barre: @Composable () -> Unit,
    contenu: @Composable () -> Unit,
) {
    Row {
        laterale?.invoke()
        Scaffold(
            modifier = Modifier.weight(1f),
            topBar = {
                TopAppBar(
                    title = { EnTeteDeBarre(titre, sousTitre) },
                    navigationIcon = {
                        if (retour != null) {
                            IconButton(onClick = retour) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.retour))
                            }
                        }
                    },
                    actions = {
                        ActionsDeclarees(barreDuHaut)
                        cloche()
                    },
                )
            },
            bottomBar = barre,
        ) { marges ->
            Column(Modifier.fillMaxSize().padding(marges)) {
                bandeau()
                Box(Modifier.weight(1f).fillMaxWidth()) { contenu() }
            }
        }
        tranche?.invoke()
    }
}
