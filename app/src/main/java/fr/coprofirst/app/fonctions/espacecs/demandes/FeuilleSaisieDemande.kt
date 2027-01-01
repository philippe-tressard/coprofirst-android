// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.CommandeAccesCreate.Raison
import fr.coprofirst.api.modeles.DemandeSaisieIn
import fr.coprofirst.api.modeles.LigneRecherche
import fr.coprofirst.api.modeles.LotDemandeur
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.ChoixDansUneListe
import fr.coprofirst.app.commun.ConfirmationDAbandon
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.MotsDeListe
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.OptionDeListe
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.acces.AnnonceDeFacturation
import fr.coprofirst.app.commun.acces.CommentaireDeDemande
import fr.coprofirst.app.commun.acces.Facturation
import fr.coprofirst.app.commun.acces.MotifEtCommentaire
import fr.coprofirst.app.commun.acces.ObjetDeLaDemande
import fr.coprofirst.app.commun.acces.PhrasesDeFacturation
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.commun.texte.Separateur

/** Le commentaire d'une demande saisie est celui du conseil : le demandeur ne le lit pas. */
private val COMMENTAIRE = CommentaireDeDemande(R.string.demandes_commentaire_cs_champ, R.string.demandes_commentaire_cs_seul)

private val PHRASES = PhrasesDeFacturation(
    R.string.demandes_le_facturera, R.string.demandes_son_bailleur, R.string.demandes_son_bailleur_montant, R.string.demandes_son_bailleur_suite,
)

/**
 * « Saisir une demande pour un résident » (`SaisirDemande.svelte`, coprofirst#4370, #826) : reçue de vive voix ou par courriel, elle suit
 * ensuite le même parcours que les autres. Quelqu'un sans compte, connu par son bail ou le fichier des lots, se choisit aussi : le site
 * ne lui écrit rien, et l'écran le dit au conseil.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleSaisieDemande(gestes: GestesDemandes) {
    var cle by rememberSaveable { mutableStateOf<String?>(null) }
    var type by rememberSaveable { mutableStateOf(TypeAcces.Vigik) }
    var lotId by rememberSaveable { mutableStateOf<Int?>(null) }
    var quantite by rememberSaveable { mutableIntStateOf(1) }
    var raison by rememberSaveable { mutableStateOf<Raison?>(null) }
    var commentaire by rememberSaveable { mutableStateOf("") }
    var abandon by rememberSaveable { mutableStateOf(false) }

    val connus = rememberChargement({ gestes.service.demandeurs() })
    val qui = connus.lu()?.firstOrNull { it.cle == cle }
    val lu = rememberChargement({ qui?.let { gestes.service.demandeur(it) } }, qui?.cle)
    val lots = lu.lu()?.lots
    val lot = lots?.firstOrNull { it.id == lotId }
    // Un seul lot : le choisir n'apprend rien à personne.
    LaunchedEffect(lots) { if (lotId == null) lotId = lots?.singleOrNull()?.id }

    val envoi = gestes.envoiDeSaisie
    val entamee = cle != null || commentaire.isNotBlank()
    val annuler = { if (entamee) abandon = true else gestes.fermerSaisie() }
    FeuilleDeSaisie(envoi, rememberEtatDeFeuille(envoi.enCours, retenue = entamee), stringResource(R.string.demandes_saisir_titre), annuler) {
        when (val lus = connus.etat) {
            EtatChargement.EnCours -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            is EtatChargement.Echec -> MessageErreur(lus.erreur, reessayer = connus::reessayer)
            is EtatChargement.Pret -> ChoixDuDemandeur(lus.valeur, cle) {
                // Rechoisir la même personne garde son lot : seule une autre le rend.
                if (it?.cle != cle) lotId = null
                cle = it?.cle
            }
        }
        (lu.etat as? EtatChargement.Echec)?.let { MessageErreur(it.erreur, reessayer = lu::reessayer) }
        Precision(
            when {
                qui == null -> stringResource(R.string.demandes_demandeur_aide)
                lots?.isEmpty() == true -> stringResource(R.string.demandes_demandeur_sans_lot)
                else -> ceQuIlApprend(qui.sansCompte, R.string.demandes_demandeur_prevenu)
            },
        )
        if (!lots.isNullOrEmpty()) {
            ObjetDeLaDemande(type, { type = it }, lots.map { it.id to it.situe() }, lotId, { lotId = it }, quantite, { quantite = it })
            MotifEtCommentaire(raison, { raison = it }, COMMENTAIRE, commentaire) { commentaire = it }
            AnnonceDeFacturation(lot?.let { Facturation.annoncee(lu.lu()?.prix.orEmpty(), it.factureAuBailleur, type, quantite) }, PHRASES)
        }
        BoutonsFeuille(envoi.enCours, ReperesDemandes.SAISIR_ENREGISTRER, annuler, actif = qui != null && lot != null && raison != null) {
            val demande = demandeSaisie(qui ?: return@BoutonsFeuille, lot ?: return@BoutonsFeuille, type, quantite, raison ?: return@BoutonsFeuille, commentaire)
            envoi.lancer(effacer = true) { gestes.saisir(demande) }
        }
    }
    if (abandon) {
        ConfirmationDAbandon(stringResource(R.string.materiel_abandonner_titre), ReperesDemandes.SAISIR_ABANDONNER, { abandon = false }, gestes::fermerSaisie)
    }
}

/** Par rang dans la liste : l'`id` d'une personne sans compte est celui d'un lot, il peut valoir un compte (`ChoixCompte.svelte`). */
@Composable
private fun ChoixDuDemandeur(connus: List<LigneRecherche>, cle: String?, choisir: (LigneRecherche?) -> Unit) {
    val rang = connus.indexOfFirst { it.cle == cle }.takeIf { it >= 0 }
    ChoixDansUneListe(
        stringResource(R.string.demandes_demandeur), connus.mapIndexed { n, qui -> OptionDeListe(n, qui.titre, qui.precision()) }, rang, ReperesDemandes.SAISIR_DEMANDEUR,
        MotsDeListe(
            stringResource(R.string.materiel_choisir_personne), stringResource(R.string.demandes_demandeur_chercher), stringResource(R.string.demandes_demandeur_personne),
            ReperesDemandes.RECHERCHE, ReperesDemandes::saisirPour,
        ),
    ) { n -> choisir(n?.let { connus[it] }) }
    // Deux homonymes ont déjà la leur sous leur nom ; les autres la lisent ici, une fois choisis.
    rang?.let { connus[it] }?.takeIf { qui -> connus.count { it.titre == qui.titre } == 1 }?.let { Note(it.precision()) }
}

/** Ce qui la désigne, tel que servi : sa fiche sans compte, ou son compte. */
private val LigneRecherche.cle: String get() = ficheSansCompte ?: "compte-$id"

/** Son sous-titre servi, et ses lots pour qui n'a pas de compte : son nom seul ne dit pas de qui l'on parle. */
private fun LigneRecherche.precision(): String = (listOf(sousTitre.orEmpty()) + liens.orEmpty().takeIf { sansCompte == true }.orEmpty()).filter { it.isNotBlank() }.joinToString(Separateur.point)

/** « Bâtiment A / Appartement 101 » (`lotSitue`). */
private fun LotDemandeur.situe(): String = listOfNotNull(batimentSituation?.takeIf { it.isNotBlank() }, nomDuLot).joinToString(" / ")

/** Son compte OU sa fiche, jamais les deux ; un commentaire vide ne part pas. */
internal fun demandeSaisie(qui: LigneRecherche, lot: LotDemandeur, type: TypeAcces, quantite: Int, raison: Raison, commentaire: String) = DemandeSaisieIn(
    lotId = lot.id, type = type.code, quantite = quantite, raison = DemandeSaisieIn.Raison.entries.first { it.value == raison.value },
    userId = qui.id.takeIf { qui.ficheSansCompte == null }, ficheSansCompte = qui.ficheSansCompte, commentaireCs = commentaire.trim().ifEmpty { null },
)
