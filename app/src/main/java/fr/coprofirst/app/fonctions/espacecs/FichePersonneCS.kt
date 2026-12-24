// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.CompteFiche
import fr.coprofirst.api.modeles.DelegationFiche
import fr.coprofirst.api.modeles.ElementParticipation
import fr.coprofirst.api.modeles.FichePersonne
import fr.coprofirst.api.modeles.LotDeLaPersonne
import fr.coprofirst.api.modeles.Participation
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Roles
import fr.coprofirst.app.commun.TitreDeBloc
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
 * (« À vérifier »). Le serveur ne sert ni le sens d'un vote, ni une session, ni une préférence : la fiche n'en dit rien.
 */
internal fun LazyListScope.fichePersonne(fiche: FichePersonne, liens: LiensDeFiche) {
    val compte = fiche.compte
    enteteDeFiche({ compte.nomAffiche }, null, fiche.aVerifier.orEmpty().size) {
        PastilleTeinte(Roles.statut(compte.statut).copy(libelle = Roles.statutAbrege(compte.statut)))
        PastilleTeinte(
            stringResource(if (compte.actif) R.string.fiches_compte_actif else R.string.fiches_compte_inactif),
            if (compte.actif) "badge-green" else "badge-gray",
        )
        compte.rolesLibelles.orEmpty().forEach { PastilleTeinte(it, "badge-blue") }
    }

    titreDeSection("identite", R.string.fiches_identite)
    blocDOnglet("identite") { Identite(compte) }

    sectionLots(fiche.lots.orEmpty(), liens)
    sectionBaux(fiche.baux.orEmpty(), liens)

    val delegations = fiche.delegations.orEmpty()
    titreDeSection("mandats", R.string.fiches_mandats_et_delegations, fiche.mandats.orEmpty().size + delegations.size)
    cartesDesMandats(fiche.mandats.orEmpty(), liens)
    cartesDeSection("delegations", delegations, R.string.delegations_aucune) { CarteDeDelegation(it, liens) }

    sectionAcces(fiche.acces.orEmpty(), liens)
    sectionDossiers(fiche.affaires.orEmpty(), liens, avecLot = true)
    sectionParticipation(compte, fiche.participation, liens)

    titreDeSection("compte", R.string.admin_fiche_compte)
    blocDOnglet("compte") { Compte(fiche, liens) }

    finDeFiche(fiche.aVerifier.orEmpty(), liens)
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

/** « Lots et liens » d'une personne, inscrite ou sans compte (`TableLotsFiche.svelte`). */
internal fun LazyListScope.sectionLots(lots: List<LotDeLaPersonne>, liens: LiensDeFiche) {
    titreDeSection("lots", R.string.fiches_lots_et_liens, lots.size)
    cartesDeSection("lots", lots, R.string.fiches_aucun_lot_rattache) { LotDUnePersonne(it, liens) }
}

/**
 * Un lot de la personne : son lien, ses occupants — tous — et à qui il est, quand il n'est pas à elle seule : elle et
 * les autres copropriétaires inscrits, chacun vers sa fiche sauf elle (coprofirst#3954, #666).
 */
@Composable
private fun LotDUnePersonne(lot: LotDeLaPersonne, liens: LiensDeFiche) = CarteDeFiche {
    LienDeFiche(liens.nomDuLot(lot.nomDuLot), liens.lot(lot.id), liens, MaterialTheme.typography.titleMedium)
    jointsParPoint(lot.libelleTypeComplet, lot.batimentNom, lot.etageLibelleComplet)?.let { Sourd(it) }
    lot.typeLienLibelle?.takeIf { it.isNotBlank() }?.let { LigneFiche(stringResource(R.string.fiches_lien), it) }
    lot.occupants.orEmpty().takeIf { it.isNotEmpty() }?.let { LigneFiche(stringResource(R.string.fiches_occupant)) { PersonnesNommees(it, liens) } }
    lot.coproprietaires.orEmpty().takeIf { it.isNotEmpty() }?.let {
        LigneFiche(stringResource(R.string.fiches_coproprietaire)) { PersonnesNommees(it, liens) }
    }
}

@Composable
private fun CarteDeDelegation(delegation: DelegationFiche, liens: LiensDeFiche) = CarteDeFiche {
    delegation.statutLibelle?.takeIf { it.isNotBlank() }?.let { PastilleTeinte(it, "badge-gray", compacte = true) }
    LigneFiche(stringResource(R.string.delegations_personne_aidee)) { LienDeFiche(delegation.mandantNom, liens.personne(delegation.mandantId), liens) }
    LigneFiche(stringResource(R.string.delegations_aidant)) { LienDeFiche(delegation.aidantNom, liens.personne(delegation.aidantId), liens) }
    LigneFiche(stringResource(R.string.fiches_periode), periode(delegation.dateDebut, delegation.dateFin))
}

/** La participation (`TableParticipationFiche.svelte`) : l'accès à la Communauté, puis les trois natures, toujours, dans cet ordre. */
private fun LazyListScope.sectionParticipation(compte: CompteFiche, servie: Participation?, liens: LiensDeFiche) {
    val p = servie ?: Participation()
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
private fun Compte(fiche: FichePersonne, liens: LiensDeFiche) = CarteDeFiche {
    val compte = fiche.compte
    LigneFiche(stringResource(R.string.fiches_cree_le), FormatsDuSite.date(compte.creeLe.toInstant()))
    LigneFiche(
        stringResource(R.string.admin_fiche_derniere_connexion),
        compte.derniereConnexion?.let { FormatsDuSite.dateHeure(it.toInstant()) } ?: stringResource(R.string.fiches_jamais),
    )
    LigneFiche(stringResource(R.string.fiches_adresse_verifiee), stringResource(if (compte.emailVerifie == true) R.string.avis_oui else R.string.avis_non))
    compte.compteFermeLe?.let { LigneFiche(stringResource(R.string.fiches_compte_ferme_le), FormatsDuSite.date(it.toInstant())) }
    fiche.commandes.orEmpty().takeIf { it.isNotEmpty() }?.let { commandes ->
        LigneFiche(
            stringResource(R.string.fiches_commandes_en_attente),
            commandes.map {
                val lot = it.lotNom?.takeIf { nom -> nom.isNotBlank() }?.let { nom -> liens.nomDuLot(nom) }
                listOfNotNull(quantite(it.quantite, it.typeLibelle), lot).joinToString(Separateur.tiret) + " (${FormatsDuSite.date(it.creeLe.toInstant())})"
            }.joinToString("\n"),
        )
    }
    if (fiche.demandeProfilEnAttente == true) LigneFiche(stringResource(R.string.fiches_changement_de_profil), stringResource(R.string.fiches_demande_en_attente))
}

/** La nature de la fiche d'un sondage, déclarée par la couche commune (`RegistreDesMenus.fiches`). */
private const val FICHE_SONDAGE = "sondage"
