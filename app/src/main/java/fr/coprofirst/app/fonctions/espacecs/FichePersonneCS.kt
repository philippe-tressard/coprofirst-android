// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.CommandeFiche
import fr.coprofirst.api.modeles.CompteFiche
import fr.coprofirst.api.modeles.ElementParticipation
import fr.coprofirst.api.modeles.FichePersonne
import fr.coprofirst.api.modeles.MaFiche
import fr.coprofirst.api.modeles.Participation
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonDeCarte
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Roles
import fr.coprofirst.app.commun.TexteCourant
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.acces.etapeDite
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.onglets.OngletsSurLeSite
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.monlot.Sourd
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.RegistreDesMenus

/**
 * La fiche d'une personne (`FichePersonne.svelte`), du plus stable (qui elle est, ses lots) à ce qui demande un geste
 * (« À vérifier ») ; `arrivee`, ce qu'elle a déclaré de son arrivée ou de son achat (#737) ; `duNom`, les lots que son nom ne suffit pas à lui attribuer (#771). Le serveur ne sert ni le sens d'un vote, ni une session, ni une préférence : la fiche n'en dit rien.
 */
internal fun LazyListScope.fichePersonne(fiche: FichePersonne, liens: LiensDeFiche, arrivee: ArriveeSurFiche?, duNom: LotsDuNomSurFiche?) {
    val aVerifier = fiche.aVerifier.orEmpty()
    corpsDeFiche(fiche.enFiche(), liens, aVerifier.size, apresLesLots = { duNom?.let { sectionLotsDuNom(it) } }) {
        arrivee?.let { sectionArrivee(it, fiche.compte.actif) }
    }
    finDeFiche(aVerifier, liens)
}

/**
 * « Ma fiche » (`OngletMaFiche.svelte`, coprofirst#4026, #696) : la même, lue par la personne elle-même. Sans « À vérifier »,
 * un travail du conseil, et ouverte par `exporter`, son PDF, en tête comme sur le site.
 */
internal fun LazyListScope.maFiche(fiche: MaFiche, liens: LiensDeFiche, exporter: @Composable () -> Unit) {
    blocDOnglet("exporter", exporter)
    corpsDeFiche(fiche.enFiche(), liens)
    piedDeFiche(R.string.fiches_personnelle)
}

/** Ce que les deux lectures ont en commun : l'en-tête et toutes les sections, écrites une fois. */
private fun LazyListScope.corpsDeFiche(
    fiche: FicheDUnePersonne,
    liens: LiensDeFiche,
    aVerifier: Int = 0,
    apresLesLots: LazyListScope.() -> Unit = {},
    apresLesBaux: LazyListScope.() -> Unit = {},
) {
    val compte = fiche.compte
    enteteDeFiche(compte.nomAffiche, null, aVerifier) {
        PastilleTeinte(Roles.statut(compte.statut).copy(libelle = Roles.statutAbrege(compte.statut)))
        PastilleTeinte(
            stringResource(if (compte.actif) R.string.fiches_compte_actif else R.string.fiches_compte_inactif),
            if (compte.actif) "badge-green" else "badge-gray",
        )
        compte.rolesLibelles.orEmpty().forEach { PastilleTeinte(it, "badge-blue") }
    }

    titreDeSection("identite", R.string.fiches_identite)
    blocDOnglet("identite") { Identite(compte) }

    sectionLots(fiche.lots, liens)
    apresLesLots()
    sectionBaux(fiche.baux, liens)
    apresLesBaux()

    titreDeSection("mandats", R.string.fiches_mandats_et_delegations, fiche.mandats.size + fiche.delegations.size)
    cartesDesMandats(fiche.mandats, liens)
    cartesDeSection("delegations", fiche.delegations, R.string.delegations_aucune) { CarteDeDelegation(it, liens) }

    sectionAcces(fiche.acces, liens)
    sectionDossiers(fiche.dossiers, liens, avecLot = true)
    sectionParticipation(compte, fiche.participation, liens)

    titreDeSection("compte", R.string.admin_fiche_compte)
    blocDOnglet("compte") { Compte(fiche, liens) }
}

@Composable
private fun Identite(compte: CompteFiche) = CarteDeFiche {
    LigneFiche(stringResource(R.string.fiches_profil), compte.statutLibelle?.takeIf { it.isNotBlank() } ?: Roles.statut(compte.statut).libelle)
    Coordonnees(compte.email, listOfNotNull(compte.telephone))
    listOf(compte.societe, compte.fonction).filterNot { it.isNullOrBlank() }.joinToString(Separateur.tiret).takeIf { it.isNotEmpty() }?.let {
        LigneFiche(stringResource(R.string.profil_societe), it)
    }
    jointsParPoint(compte.batimentNom, compte.etageLibelle)?.let { LigneFiche(stringResource(R.string.fiches_habite), it) }
    compte.nomProprietaire?.takeIf { it.isNotBlank() }?.let { LigneFiche(stringResource(R.string.fiches_proprietaire_declare), it) }
}

/** « Lots et liens » d'une personne, inscrite ou sans compte (`TableLotsFiche.svelte`), puis où ils sont. */
internal fun LazyListScope.sectionLots(lots: List<LotDeFiche>, liens: LiensDeFiche) {
    titreDeSection("lots", R.string.fiches_lots_et_liens, lots.size)
    cartesDeSection("lots", lots, R.string.fiches_aucun_lot_rattache) { LotDUnePersonne(it, liens) }
    plansDesLots(lots.map { LotSitue(it.lot, FormatsDuSite.nomServi(it.nom)) }, liens)
}

/**
 * Un lot de la personne : son lien, ses occupants — tous — et à qui il est, quand il n'est pas à elle seule : elle et
 * les autres copropriétaires inscrits, chacun vers sa fiche sauf elle (coprofirst#3954, #666).
 */
@Composable
private fun LotDUnePersonne(lot: LotDeFiche, liens: LiensDeFiche) = CarteDeFiche {
    LienDeFiche(FormatsDuSite.nomServi(lot.nom), liens.lot(lot.id), liens, MaterialTheme.typography.titleMedium)
    lot.situation?.let { Sourd(it) }
    lot.lien?.let { LigneFiche(stringResource(R.string.fiches_lien), it) }
    lot.occupants.takeIf { it.isNotEmpty() }?.let { LigneFiche(stringResource(R.string.fiches_occupant)) { PersonnesNommees(it, liens) } }
    lot.coproprietaires.takeIf { it.isNotEmpty() }?.let {
        LigneFiche(stringResource(R.string.fiches_coproprietaire)) { PersonnesNommees(it, liens) }
    }
}

@Composable
private fun CarteDeDelegation(delegation: DelegationDeFiche, liens: LiensDeFiche) = CarteDeFiche {
    delegation.statut?.let { PastilleTeinte(it, "badge-gray", compacte = true) }
    LigneFiche(stringResource(R.string.delegations_personne_aidee)) { PersonneNommee(delegation.mandant, liens) }
    LigneFiche(stringResource(R.string.delegations_aidant)) { PersonneNommee(delegation.aidant, liens) }
    LigneFiche(stringResource(R.string.fiches_periode), periode(delegation.debut, delegation.fin))
}

/** La participation (`TableParticipationFiche.svelte`) : l'accès à la Communauté, puis les trois natures, toujours, dans cet ordre. */
private fun LazyListScope.sectionParticipation(compte: CompteFiche, p: Participation, liens: LiensDeFiche) {
    val sondages = p.sondagesVotes ?: 0
    val idees = p.idees ?: 0
    val annonces = p.annonces ?: 0
    titreDeSection("participation", R.string.fiches_participation, sondages + idees + annonces)
    blocDOnglet("communaute") { CarteDeFiche { LigneFiche(stringResource(R.string.admin_fiche_communaute), accesALaCommunaute(compte)) } }
    blocDOnglet("sondages") {
        Nature(R.string.fiches_sondages_votes, sondages, p.sondages, R.string.fiches_aucun_sondage, liens, FICHE_SONDAGE) {
            Sourd(stringResource(R.string.fiches_sens_des_votes))
        }
    }
    blocDOnglet("idees") { Nature(R.string.fiches_idees_proposees, idees, p.listeIdees, R.string.fiches_aucune_idee, liens) }
    blocDOnglet("annonces") { Nature(R.string.fiches_petites_annonces, annonces, p.listeAnnonces, R.string.fiches_aucune_annonce, liens) }
}

/**
 * Une nature de participation : son compte, puis chaque objet, qui s'ouvre — la fiche de l'app quand un menu la
 * déclare (`fiche`), sinon la page du site, par le lien que le serveur sert.
 */
@Composable
private fun Nature(
    @StringRes intitule: Int,
    compte: Int,
    liste: List<ElementParticipation>?,
    @StringRes vide: Int,
    liens: LiensDeFiche,
    fiche: String? = null,
    precision: @Composable () -> Unit = {},
) = CarteDeFiche {
    val site = LocalUriHandler.current
    TitreDeBloc(stringResource(intitule, FormatsDuSite.nombre(compte)))
    if (liste.isNullOrEmpty()) Sourd(stringResource(vide))
    liste.orEmpty().forEach { element ->
        val dansLApp = fiche?.takeIf { it in RegistreDesMenus.fiches }?.let { { liens.ouvrir(Destination.Element(it, element.id.toString())); Unit } }
        val auSite = OngletsSurLeSite.lien(element.lien, liens.adresse)?.let { { site.openUri(it) } }
        val action = stringResource(if (dansLApp != null) R.string.fil_voir_sondage else R.string.onglets_ouvrir_le_site)
        TexteQuiOuvre(element.titre, dansLApp ?: auSite, action, ReperesFiches.participation(element.lien))
        Sourd(FormatsDuSite.date(element.date.toInstant()))
    }
    precision()
}

/** L'exclusion de la Communauté (`communaute_exclusion`), lue au code ; un code inconnu se dit, jamais « Accès ouvert ». */
@Composable
private fun accesALaCommunaute(compte: CompteFiche): String = when (compte.communauteExclusion) {
    null, "" -> stringResource(R.string.fiches_acces_ouvert)
    "definitif" -> stringResource(R.string.fiches_exclusion_definitive)
    "probatoire" -> stringResource(R.string.fiches_suspension_jusqu_au, FormatsDuSite.date(compte.communauteExcluJusquAu?.toInstant()))
    else -> ReplisServis.ETAT
}

@Composable
private fun Compte(fiche: FicheDUnePersonne, liens: LiensDeFiche) = CarteDeFiche {
    val compte = fiche.compte
    LigneFiche(stringResource(R.string.fiches_cree_le), FormatsDuSite.date(compte.creeLe.toInstant()))
    LigneFiche(
        stringResource(R.string.admin_fiche_derniere_connexion),
        compte.derniereConnexion?.let { FormatsDuSite.dateHeure(it.toInstant()) } ?: stringResource(R.string.fiches_jamais),
    )
    LigneFiche(stringResource(R.string.fiches_adresse_verifiee), stringResource(if (compte.emailVerifie == true) R.string.avis_oui else R.string.avis_non))
    compte.compteFermeLe?.let { LigneFiche(stringResource(R.string.fiches_compte_ferme_le), FormatsDuSite.date(it.toInstant())) }
    fiche.commandes.takeIf { it.isNotEmpty() }?.let { commandes ->
        LigneFiche(stringResource(R.string.demandes_de_badge)) { Column { commandes.forEach { DemandeEnAttente(it, liens) } } }
    }
    if (fiche.demandeProfilEnAttente) LigneFiche(stringResource(R.string.fiches_changement_de_profil), stringResource(R.string.fiches_demande_en_attente))
}

/** Sa demande de badge : quoi, pour quel lot, depuis quand, où elle en est et de quoi la traiter — le serveur dit l'étape depuis 4.49.0 (#812). */
@Composable
private fun DemandeEnAttente(demande: CommandeFiche, liens: LiensDeFiche) = FlowCapsules(espace = 8.dp) {
    val etape = demande.etape?.let { etapeDite(demande.rang ?: return@let null, demande.total ?: return@let null) }
    val objet = listOf(quantite(demande.quantite, demande.typeLibelle), demande.lotNom).filterNot { it.isNullOrBlank() }.joinToString(Separateur.tiret)
    TexteCourant(
        objet + " (${FormatsDuSite.date(demande.creeLe.toInstant())})" + etape?.let { Separateur.point + it }.orEmpty(),
    )
    val traiter = liens.traiter.takeIf { etape != null } ?: return@FlowCapsules
    // Deux demandes, deux boutons : lu seul, chacun dit la sienne.
    val dit = stringResource(R.string.demandes_traiter) + Separateur.tiret + objet
    BoutonDeCarte(R.string.demandes_traiter, Modifier.semantics { contentDescription = dit }.testTag(ReperesFiches.traiter(demande.id))) { traiter(demande.id) }
}

/** La nature de la fiche d'un sondage, déclarée par la couche commune (`RegistreDesMenus.fiches`). */
private const val FICHE_SONDAGE = "sondage"
