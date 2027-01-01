// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.BadgeConnu
import fr.coprofirst.api.modeles.DemandeDetail
import fr.coprofirst.api.modeles.StatutCommande
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AuxDeuxBords
import fr.coprofirst.app.commun.BoutonDeCarte
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.SqueletteEstompe
import fr.coprofirst.app.commun.TexteCourant
import fr.coprofirst.app.commun.acces.DemandesDeBadge
import fr.coprofirst.app.commun.acces.LibellesAcces
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.texte.Separateur

/**
 * Une demande dépliée (`CorpsDemande.svelte`, #812) : ce que le demandeur a écrit, le commentaire du conseil, ce qu'il a déjà, puis les
 * étapes. Une autre demande ouverte ailleurs entre-temps n'y paraît jamais : seule celle de la carte se montre.
 */
@Composable
internal fun CorpsDemande(demande: Int, gestes: GestesDemandes, sur: SurDemande) {
    when (val lue = gestes.lues.detail.etat) {
        is EtatChargement.Echec -> MessageErreur(lue.erreur, reessayer = gestes.lues.detail::reessayer)
        is EtatChargement.Pret -> lue.valeur?.takeIf { it.id == demande }?.let { Corps(it, gestes, sur) }
        EtatChargement.EnCours -> SqueletteEstompe { TexteCourant(stringResource(R.string.squelette_elle_se_charge)) }
    }
}

@Composable
private fun Corps(demande: DemandeDetail, gestes: GestesDemandes, sur: SurDemande) {
    demande.saisieLe?.let {
        val quand = FormatsDuSite.date(it.toInstant())
        Note(demande.saisiePar?.takeIf { nom -> nom.isNotBlank() }?.let { nom -> stringResource(R.string.demandes_saisie_par, nom, quand) } ?: stringResource(R.string.demandes_saisie_conseil, quand))
    }
    demande.commentaire?.takeIf { it.isNotBlank() }?.let {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Note(stringResource(R.string.demandes_commentaire_demandeur))
            TexteCourant(it)
        }
    }
    CommentaireDuConseil(demande, gestes)
    BadgesDuDemandeur(demande, gestes)
    // Le motif d'un refus qu'on écrit ; `null` : pas en train de refuser.
    var motif by rememberSaveable(demande.id) { mutableStateOf<String?>(null) }
    Issue(demande, gestes, sur, motif) { motif = it }
    if (sur.administrateur && demande.peutEffacer == true && motif == null) Suppression(demande, gestes)
}

/** Refusée, ou ses étapes et ce qui suit. */
@Composable
private fun Issue(demande: DemandeDetail, gestes: GestesDemandes, sur: SurDemande, motif: String?, ecrire: (String?) -> Unit) {
    if (demande.statut == StatutCommande.REFUSEE) {
        EncartAvertissement {
            val couleur = LocalCouleurs.current.warningTexte
            Note(stringResource(R.string.demandes_refusee_le, demande.traiteLe?.let { FormatsDuSite.date(it.toInstant()) }.orEmpty()), couleur = couleur, fort = true)
            demande.motifRefus?.takeIf { it.isNotBlank() }?.let { Note(it, couleur = couleur) }
        }
        return
    }
    EtapesDemande(demande, gestes, sur)
    when {
        demande.statut == StatutCommande.ACCEPTEE -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TexteCourant(stringResource(R.string.demandes_est_terminee))
            demande.montantCentimes?.let { Note(stringResource(R.string.demandes_facture, FormatsDuSite.montant(it / 100.0))) }
        }
        demande.peutRefuser -> Refus(demande, gestes, motif, ecrire)
    }
}

/** Sans compte à supprimer, sa demande est tout ce qui nomme la personne ici : l'administrateur l'efface si le serveur la dit effaçable (#826). */
@Composable
private fun Suppression(demande: DemandeDetail, gestes: GestesDemandes) {
    var question by rememberSaveable(demande.id) { mutableStateOf(false) }
    val enLigne = gesteEnLigne()
    val repere = ReperesDemandes.geste("supprimer")
    BoutonDeCarte(
        R.string.demandes_supprimer, enLigne.modifier.testTag(repere), actif = enLigne.actif && gestes.enCours == null, enCours = gestes.enCours == repere,
    ) { question = true }
    if (question) {
        ConfirmationDeGeste(
            stringResource(R.string.demandes_supprimer_titre), stringResource(R.string.demandes_supprimer_texte, demande.demandeurNom),
            stringResource(R.string.espacecs_supprimer), ReperesDemandes.geste("supprimer.confirmer"), { question = false },
        ) { gestes.supprimer(repere, demande.id) }
    }
}

/** Ce que le demandeur apprend : `siCompte`, ou rien — le site n'écrit pas à qui n'a pas de compte, au conseil de le prévenir. */
@Composable
internal fun ceQuIlApprend(sansCompte: Boolean?, @StringRes siCompte: Int): String =
    stringResource(if (sansCompte == true) R.string.demandes_sans_compte_aide else siCompte)

/** Lu par le conseil seul, modifiable à tout moment, demande close comprise ; il ne part dans aucun courriel. */
@Composable
private fun CommentaireDuConseil(demande: DemandeDetail, gestes: GestesDemandes) {
    var saisie by rememberSaveable(demande.id) { mutableStateOf<String?>(null) }
    val texte = saisie
    val servi = demande.commentaireCs?.takeIf { it.isNotBlank() }
    val enLigne = gesteEnLigne()
    if (texte != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ChampLong(
                texte, { saisie = it }, R.string.demandes_commentaire_cs_champ, stringResource(R.string.demandes_commentaire_cs_aide), "commentaire.texte",
                stringResource(R.string.demandes_commentaire_cs_indication),
            )
            PiedDeGeste(gestes, "commentaire.enregistrer", stringResource(R.string.feuille_enregistrer), plusTard = { saisie = null }) { repere ->
                gestes.jouer(repere, demande.id, { getString(R.string.demandes_commentaire_enregistre) }, fait = { saisie = null }) {
                    commenter(demande.id, texte.trim().ifEmpty { null })
                }
            }
        }
        return
    }
    if (servi != null) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Note(stringResource(R.string.demandes_commentaire_cs))
            TexteCourant(servi)
        }
    }
    BoutonDeCarte(
        if (servi == null) R.string.demandes_ajouter_commentaire_cs else R.string.demandes_modifier_commentaire_cs,
        enLigne.modifier.testTag(ReperesDemandes.geste("commentaire")), actif = enLigne.actif,
    ) { saisie = servi.orEmpty() }
}

/** Ses badges et ceux de son lot, avant d'en donner un de plus ; la liste à relire part d'ici, et rien ne l'attend. */
@Composable
private fun BadgesDuDemandeur(demande: DemandeDetail, gestes: GestesDemandes) {
    // Ouverte tant que rien n'est fait : c'est la première chose à regarder.
    var ouverts by rememberSaveable(demande.id) { mutableStateOf(demande.rang <= 1 && demande.etape != null) }
    EnTeteDepliable(
        ouverts, stringResource(if (ouverts) R.string.avis_replier else R.string.avis_deplier), { ouverts = !ouverts },
        Modifier.testTag(ReperesDemandes.geste("badges")),
    ) {
        Column(Modifier.weight(1f)) {
            Libelle(stringResource(R.string.demandes_deja_enregistres) + Separateur.point + demande.badges.size)
            etatDeLaListe(demande)?.let { Note(it) }
        }
    }
    if (!ouverts) return
    if (demande.badges.isEmpty()) Precision(stringResource(R.string.demandes_aucun_enregistre))
    demande.badges.forEach { BadgeDejaDonne(it) }
    // Sa liste part dans son compte : sans compte, elle n'irait nulle part.
    if (demande.etape == null || demande.sansCompte == true) return
    val enLigne = gesteEnLigne()
    val repere = ReperesDemandes.geste("liste")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoutonDeCarte(
            if (demande.listeEnvoyeeLe == null) R.string.demandes_envoyer_liste else R.string.demandes_renvoyer_liste,
            enLigne.modifier.testTag(repere), actif = enLigne.actif && gestes.enCours == null, enCours = gestes.enCours == repere,
        ) { gestes.jouer(repere, demande.id, { getString(R.string.demandes_liste_envoyee) }) { envoyerSaListe(demande.id) } }
        Precision(stringResource(R.string.demandes_liste_facultative))
    }
}

@Composable
private fun etatDeLaListe(demande: DemandeDetail): String? =
    demande.listeVerifieeLe?.let { stringResource(R.string.demandes_liste_relue_le, FormatsDuSite.date(it.toInstant())) }
        ?: demande.listeEnvoyeeLe?.let { stringResource(R.string.demandes_liste_envoyee_le, FormatsDuSite.date(it.toInstant())) }

@Composable
private fun BadgeDejaDonne(badge: BadgeConnu) = AuxDeuxBords(ecart = 4.dp) {
    Column {
        TexteCourant(badge.typeLibelle + Separateur.point + badge.code)
        badge.lot?.takeIf { it.isNotBlank() }?.let { Note(it) }
    }
    PastilleTeinte(LibellesAcces.statutAcces(badge.statut), compacte = true)
}

/** Refuser : possible tant que le serveur le dit, avec un motif facultatif que le demandeur lira. */
@Composable
private fun Refus(demande: DemandeDetail, gestes: GestesDemandes, texte: String?, ecrire: (String?) -> Unit) {
    if (texte == null) {
        val enLigne = gesteEnLigne()
        BoutonDeCarte(R.string.demandes_refuser, enLigne.modifier.testTag(ReperesDemandes.geste("refuser")), actif = enLigne.actif) { ecrire("") }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TexteCourant(stringResource(R.string.demandes_refuser_de, demande.demandeurNom))
        ChampLong(texte, ecrire, R.string.monlot_motif, ceQuIlApprend(demande.sansCompte, R.string.demandes_envoye_au_demandeur), "refuser.motif")
        PiedDeGeste(gestes, "refuser.confirmer", stringResource(R.string.demandes_refuser), plusTard = { ecrire(null) }, danger = true) { repere ->
            gestes.jouer(repere, demande.id, { getString(R.string.demandes_fait_refusee) }, fait = { ecrire(null) }) {
                refuser(demande.id, texte.trim().ifEmpty { null })
            }
        }
    }
}

/** Un texte libre d'une demande, à la longueur du serveur. */
@Composable
private fun ChampLong(texte: String, ecrire: (String) -> Unit, @StringRes libelle: Int, aide: String, repere: String, indication: String? = null) =
    OutlinedTextField(
        value = texte,
        onValueChange = { ecrire(it.take(DemandesDeBadge.COMMENTAIRE_MAX)) },
        label = { Text(stringResource(libelle)) },
        placeholder = indication?.let { { Text(it) } },
        supportingText = { Text(aide) },
        minLines = 2,
        maxLines = 6,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().testTag(ReperesDemandes.geste(repere)),
    )
