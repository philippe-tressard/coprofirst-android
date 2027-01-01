// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.acces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.ChoixDansUneListe
import fr.coprofirst.app.commun.ConfirmationDAbandon
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.MotsDeListe
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.OptionDeListe
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.acces.ChampsPersonneExterieure
import fr.coprofirst.app.commun.acces.TablesAcces
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.espacecs.AccesDuParc

/**
 * « Corriger l'accès » (`FormulaireAcces.svelte`, #821) : le badge ou la télécommande tels que le serveur les sert, tous leurs champs —
 * le type, lui, identifie l'objet et ne se change pas. Sans accès, « Enregistrer un accès » (#855) : la même feuille, vierge, où le type se dit. Rien ne se corrige avant d'avoir lu les baux : sans eux, un badge remis au
 * locataire se lirait « personne de connu », et l'enregistrer le lui reprendrait.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleDAcces(acces: AccesDuParc?, gestes: GestesDuParc) {
    if (acces != null && acces.servi == null) return
    val titre = stringResource(if (acces == null) R.string.acces_enregistrer_un else R.string.acces_corriger)
    val lues = rememberChargement({ gestes.service.propositions() })
    var entamee by rememberSaveable { mutableStateOf(false) }
    var abandon by rememberSaveable { mutableStateOf(false) }
    val annuler = { if (entamee) abandon = true else gestes.fermer() }
    FeuilleDeSaisie(gestes.envoi, rememberEtatDeFeuille(gestes.envoi.enCours, retenue = entamee), titre, annuler) {
        acces?.let { Note(it.typeLu) }
        when (val etat = lues.etat) {
            EtatChargement.EnCours -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            is EtatChargement.Echec -> MessageErreur(etat.erreur, reessayer = lues::reessayer)
            is EtatChargement.Pret -> Formulaire(acces, etat.valeur, gestes, { entamee = it }, annuler)
        }
    }
    if (abandon) {
        ConfirmationDAbandon(stringResource(R.string.materiel_abandonner_titre), ReperesDuParc.ABANDONNER, { abandon = false }, gestes::fermer)
    }
}

@Composable
private fun Formulaire(
    acces: AccesDuParc?,
    propositions: PropositionsAcces,
    gestes: GestesDuParc,
    entamer: (Boolean) -> Unit,
    annuler: () -> Unit,
) {
    val depart = remember { acces?.servi?.let { SaisieAcces.de(it, propositions.baux) } ?: SaisieAcces.nouvelle() }
    val typeDeDepart = acces?.type ?: TypeAcces.Vigik
    var saisie by rememberSaveable { mutableStateOf(depart) }
    var type by rememberSaveable { mutableStateOf(typeDeDepart) }
    val changer = { suite: SaisieAcces ->
        saisie = suite
        entamer(suite != depart || type != typeDeDepart)
    }
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
        ChampDUneLigne(saisie.code, { changer(saisie.copy(code = it)) }, R.string.demandes_ligne_code, R.string.acces_code_exemple, R.string.acces_code_aide, ReperesDuParc.CODE)
        if (acces == null) {
            TypeDAcces(type) {
                type = it
                changer(saisie)
            }
        }
        Etat(saisie, changer)
        SectionPortes(type, saisie, propositions, gestes.service, changer)
        SectionTextes(saisie, changer)
        SectionDossier(saisie, changer)
        LotEtPorteur(type, saisie, propositions, changer)
        BoutonsFeuille(gestes.envoi.enCours, ReperesDuParc.ENREGISTRER, annuler, actif = !saisie.incomplete) { gestes.enregistrer(acces, type, saisie) }
    }
}

/** Ce qu'on remet : il décide des portes proposées et des lots qui viennent en tête, et ne se change plus une fois enregistré. */
@Composable
private fun TypeDAcces(choisi: TypeAcces, choisir: (TypeAcces) -> Unit) {
    TitreDeBloc(stringResource(R.string.espacecs_badges_type))
    FlowCapsules(espace = ESPACE) {
        TypeAcces.entries.forEach { type -> Pastille(type.libelle, choisi == type, Modifier.testTag(ReperesDuParc.type(type.code))) { choisir(type) } }
    }
}

@Composable
private fun Etat(saisie: SaisieAcces, changer: (SaisieAcces) -> Unit) {
    TitreDeBloc(stringResource(R.string.acces_etat))
    FlowCapsules(espace = ESPACE) {
        TablesAcces.statutsAcces.forEach { (code, etat) ->
            Pastille(etat.libelle, saisie.statut == code, Modifier.testTag(ReperesDuParc.etat(code))) { changer(saisie.copy(statut = code)) }
        }
    }
    Note(stringResource(R.string.acces_etat_aide))
}

private val Detenteur.libelle: Int
    get() = when (this) {
        Detenteur.Lot -> R.string.acces_detenteur_lot
        Detenteur.Personne -> R.string.acces_detenteur_personne
        Detenteur.Prestataire -> R.string.materiel_un_prestataire
        Detenteur.Stock -> R.string.acces_detenteur_stock
    }

@Composable
private fun LotEtPorteur(type: TypeAcces, saisie: SaisieAcces, propositions: PropositionsAcces, changer: (SaisieAcces) -> Unit) {
    TitreDeBloc(stringResource(R.string.acces_lot_et_porteur))
    Libelle(stringResource(R.string.acces_detenu_par))
    FlowCapsules(espace = ESPACE) {
        saisie.detenteurs.forEach { qui ->
            Pastille(stringResource(qui.libelle), saisie.detenteur == qui, Modifier.testTag(ReperesDuParc.detenteur(qui.name))) { changer(saisie.copy(detenteur = qui)) }
        }
    }
    when (saisie.detenteur) {
        Detenteur.Stock -> Note(stringResource(R.string.acces_stock_aide))
        Detenteur.Prestataire -> {
            Liste(
                R.string.espacecs_badges_prestataire, propositions.prestataires, saisie.prestataire, ReperesDuParc.PRESTATAIRE,
                R.string.materiel_choisir_prestataire, R.string.raccourci_rechercher, R.string.prestataires_aucun,
            ) { changer(saisie.copy(prestataire = it)) }
            Note(stringResource(R.string.acces_prestataire_aide))
        }
        Detenteur.Lot, Detenteur.Personne -> {
            val lots = remember(propositions, type) { propositions.lotsPour(type).map { OptionDeListe(it.id, it.libelle) } }
            Liste(
                R.string.monlot_lot, lots, saisie.lot, ReperesDuParc.LOT, R.string.acces_aucun_lot, R.string.monlot_arrivant_chercher_lot, R.string.fiches_aucun_lot,
            ) { changer(saisie.changerDeLot(it, propositions.baux)) }
            Note(stringResource(R.string.acces_lot_aide))
            if (saisie.detenteur == Detenteur.Lot) {
                EnMain(saisie, propositions, changer)
            } else {
                ChampsPersonneExterieure(saisie.personne, R.string.monlot_personne_aide) { changer(saisie.copy(personne = it)) }
            }
        }
    }
}

/**
 * Qui l'a en main (`ChampEnMain.svelte`) : les locataires des baux d'abord, inscrits ou non, puis les comptes. Par rang dans la liste :
 * un bail et un compte peuvent porter le même numéro.
 *
 * Divergence déclarée : le site range les deux sous un titre, que la liste commune n'a pas ; un locataire s'y reconnaît à son lot.
 */
@Composable
private fun EnMain(saisie: SaisieAcces, propositions: PropositionsAcces, changer: (SaisieAcces) -> Unit) {
    val locataires = saisie.locatairesProposes(propositions.baux)
    val comptes = propositions.comptes.filterNot { compte -> locataires.any { it.locataireId == compte.id } }
    val options = locataires.mapIndexed { n, bail ->
        OptionDeListe(n, listOfNotNull(bail.nomLocataire, propositions.nomDuLot(bail.lotId)).joinToString(Separateur.tiret))
    } + comptes.mapIndexed { n, compte -> compte.copy(id = locataires.size + n) }
    val rang = locataires.indexOfFirst { it.id == saisie.bail }.takeIf { it >= 0 }
        ?: comptes.indexOfFirst { it.id == saisie.porteur }.takeIf { it >= 0 }?.plus(locataires.size)
    Liste(R.string.acces_en_main, options, rang, ReperesDuParc.EN_MAIN, R.string.acces_personne_de_connu, R.string.demandes_demandeur_chercher, R.string.fiches_aucune_personne) { n ->
        val locataire = n?.let(locataires::getOrNull)
        changer(if (locataire != null) saisie.confierAuLocataire(locataire) else saisie.confierAuCompte(n?.let { comptes[it - locataires.size].id }))
    }
    Note(stringResource(R.string.acces_en_main_aide))
}

@Composable
private fun Liste(libelle: Int, options: List<OptionDeListe>, choisi: Int?, repere: String, vide: Int, chercher: Int, aucun: Int, choisir: (Int?) -> Unit) = ChoixDansUneListe(
    stringResource(libelle), options, choisi, repere,
    MotsDeListe(stringResource(vide), stringResource(chercher), stringResource(aucun), ReperesDuParc.RECHERCHE, ReperesDuParc::choix),
    choisir,
)
