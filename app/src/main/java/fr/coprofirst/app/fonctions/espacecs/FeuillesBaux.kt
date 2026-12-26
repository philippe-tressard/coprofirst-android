// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.ChampDate
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.commun.texte.phraseEnGras
import fr.coprofirst.app.fonctions.monlot.Bail
import fr.coprofirst.app.fonctions.monlot.ChampPersonne
import fr.coprofirst.app.fonctions.monlot.Feuille
import fr.coprofirst.app.fonctions.monlot.LigneDeChoix
import fr.coprofirst.app.fonctions.monlot.LotDuCompte
import fr.coprofirst.app.fonctions.monlot.designation
import fr.coprofirst.app.session.ErreurService
import java.time.LocalDate

/** Le jour qu'il est à Paris : l'entrée et la sortie d'un bail se datent comme le site. */
internal fun aujourdhui(): LocalDate = LocalDate.now(FormatsDuSite.PARIS)

/** Combien de lots la liste montre d'un coup : au-delà, la recherche les ramène. */
private const val LOTS_MONTRES = 40

/**
 * « Nouveau locataire » (#636) : le conseil enregistre le locataire qui emménage sur un ou plusieurs lots
 * (l'appartement, sa cave, son parking — un bail par lot) ; le serveur termine le bail en cours de chaque lot.
 */
@Composable
fun FeuilleArrivant(service: ServiceBauxCS, fermer: () -> Unit, fait: () -> Unit) {
    var saisie by remember { mutableStateOf(SaisieArrivant()) }
    var lots by remember { mutableStateOf<List<LotDuCompte>?>(null) }
    var lotsEnErreur by remember { mutableStateOf<ErreurService?>(null) }
    var recherche by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(service) {
        try {
            lots = service.tousLesLots()
        } catch (erreur: ErreurService) {
            lotsEnErreur = erreur
        }
    }
    Feuille(R.string.monlot_nouvel_arrivant, fermer, actif = saisie.complete, envoyer = {
        service.enregistrerArrivant(saisie)
        fait()
    }) {
        Libelle(stringResource(R.string.monlot_arrivant_lots))
        OutlinedTextField(
            value = recherche,
            onValueChange = { recherche = it },
            label = { Text(stringResource(R.string.monlot_arrivant_chercher_lot)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag(ReperesEspaceCS.ARRIVANT_RECHERCHE),
        )
        val visibles = lots.orEmpty().filter { Recherche.contientTousLesMots(listOf(it.designation()), recherche) || it.id in saisie.lotIds }
        Column(Modifier.testTag(ReperesEspaceCS.ARRIVANT_LOTS)) {
            visibles.take(LOTS_MONTRES).forEach { lot ->
                CaseLot(lot.designation(), lot.id in saisie.lotIds) { saisie = saisie.avecLot(lot.id, it) }
            }
        }
        when {
            lotsEnErreur != null -> Text(stringResource(R.string.monlot_arrivant_lots_indisponibles), color = LocalCouleurs.current.danger)
            lots == null -> Text(stringResource(R.string.monlot_arrivant_lots_chargement), color = LocalCouleurs.current.textMuted)
            visibles.size > LOTS_MONTRES -> Text(
                pluralStringResource(R.plurals.monlot_arrivant_lots_suite, visibles.size - LOTS_MONTRES, visibles.size - LOTS_MONTRES),
                style = MaterialTheme.typography.bodySmall,
                color = LocalCouleurs.current.textMuted,
            )
        }
        ChampsLocataire(saisie.locataire) { saisie = saisie.copy(locataire = it) }
        ChampEntree(saisie.dateEntree) { saisie = saisie.copy(dateEntree = it) }
        ChampDate(stringResource(R.string.monlot_sortie_prevue), saisie.dateSortiePrevue, ReperesEspaceCS.ARRIVANT_SORTIE, minimum = saisie.dateEntree) {
            saisie = saisie.copy(dateSortiePrevue = it)
        }
        ChampNotes(saisie.notes) { saisie = saisie.copy(notes = it) }
    }
}

/**
 * « Corriger » le locataire d'un bail (`PATCH /bailleur/arrivants/{id}`) : son identité, son entrée, sa sortie prévue, ses notes.
 * L'identité est celle de la PERSONNE : ses `autres` baux la reçoivent aussi (#664), et la feuille le dit. `ecrit` se dit
 * dès le premier bail corrigé : si un autre échoue, la liste se relit quand même.
 */
@Composable
fun FeuilleCorrigerBail(bail: Bail, autres: List<Bail>, service: ServiceBauxCS, fermer: () -> Unit, ecrit: () -> Unit, fait: () -> Unit) {
    var correction by remember { mutableStateOf(CorrectionBail.de(bail)) }
    Feuille(R.string.monlot_corriger_bail, fermer, actif = correction.locataire.nom.isNotBlank(), envoyer = {
        service.corrigerBail(bail.id, correction)
        ecrit()
        autres.forEach { service.corrigerPersonne(it.id, correction.locataire, correction.entreePour(it)) }
        fait()
    }) {
        if (autres.isNotEmpty()) {
            Text(stringResource(R.string.bauxcs_corriger_autres), style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted)
        }
        ChampsLocataire(correction.locataire) { correction = correction.copy(locataire = it) }
        ChampEntree(correction.dateEntree) { correction = correction.avecEntree(it) }
        ChampDate(
            stringResource(R.string.monlot_sortie_prevue), correction.dateSortiePrevue, ReperesEspaceCS.ARRIVANT_SORTIE,
            minimum = correction.dateEntree,
        ) { correction = correction.copy(dateSortiePrevue = it) }
        ChampNotes(correction.notes) { correction = correction.copy(notes = it) }
    }
}

/**
 * « Terminer le bail » : la date de sortie réelle, aujourd'hui d'abord ; à venir, la feuille dit ce que le locataire garde
 * (#734). `fait` reçoit le bail rendu : lui seul dit s'il est terminé.
 */
@Composable
fun FeuilleTerminerBail(bail: Bail, service: ServiceBauxCS, fermer: () -> Unit, fait: (Bail) -> Unit) {
    var sortie by remember { mutableStateOf<LocalDate?>(aujourdhui()) }
    Feuille(R.string.monlot_terminer_bail, fermer, actif = sortie != null, envoyer = {
        fait(service.terminerBail(bail.id, sortie))
    }) {
        Text(bail.nomLocataire, style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text)
        ChampDate(
            stringResource(R.string.monlot_sortie_reelle), sortie, ReperesEspaceCS.ARRIVANT_SORTIE,
            minimum = bail.entree,
        ) { sortie = it }
        sortie?.takeIf { service.sortiesDAvance && it > aujourdhui() }?.let {
            Text(
                stringResource(R.string.monlot_sortie_a_venir_aide, FormatsDuSite.dateCourte(it.toString())),
                style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted,
            )
        }
    }
}

/**
 * « Message de bienvenue » (`BienvenueLocataire.svelte`, coprofirst#3935, #670) : au fil d'actualité, et au groupe WhatsApp
 * si la case est cochée — jamais d'office, toute la résidence le lit. La feuille dit ce qu'il annonce et qu'il ne se publie
 * qu'une fois ; `fait` reçoit l'avis, qui dit quand la diffusion au groupe est éteinte.
 */
@Composable
fun FeuilleBienvenue(bail: Bail, service: ServiceBauxCS, fermer: () -> Unit, fait: (Int, TonAvis) -> Unit) {
    var auGroupe by remember { mutableStateOf(false) }
    Feuille(R.string.bauxcs_bienvenue_titre, fermer, libelle = R.string.bauxcs_publier, envoyer = {
        val parti = service.publierBienvenue(bail.id, auGroupe)
        if (auGroupe && !parti) fait(R.string.bauxcs_bienvenue_sans_groupe, TonAvis.Info) else fait(R.string.bauxcs_bienvenue_publiee, TonAvis.Succes)
    }) {
        val couleurs = LocalCouleurs.current
        Text(
            phraseEnGras(stringResource(R.string.bauxcs_bienvenue_question, bail.nomLocataire), bail.nomLocataire),
            style = MaterialTheme.typography.bodyLarge, color = couleurs.text,
        )
        Text(stringResource(R.string.bauxcs_bienvenue_annonce), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
        LigneDeChoix(
            stringResource(R.string.bauxcs_partager_au_groupe),
            Modifier.toggleable(auGroupe, role = Role.Checkbox) { auGroupe = it }.testTag(ReperesEspaceCS.BIENVENUE_AU_GROUPE),
        ) { Checkbox(checked = auGroupe, onCheckedChange = null) }
        Text(stringResource(R.string.bauxcs_partager_au_groupe_aide), style = MaterialTheme.typography.bodySmall, color = couleurs.textMuted)
    }
}

@Composable
private fun CaseLot(libelle: String, retenu: Boolean, choisir: (Boolean) -> Unit) =
    LigneDeChoix(libelle, Modifier.toggleable(retenu, role = Role.Checkbox, onValueChange = choisir)) { Checkbox(checked = retenu, onCheckedChange = null) }

/** La date d'entrée, facultative : elle se laisse « non renseignée » et s'efface (coprofirst#3956, #667). */
@Composable
private fun ChampEntree(date: LocalDate?, changer: (LocalDate?) -> Unit) = ChampDate(
    stringResource(R.string.monlot_arrivant_entree), date, ReperesEspaceCS.ARRIVANT_ENTREE,
    vide = R.string.monlot_entree_non_renseignee, effacer = { changer(null) }, choisir = changer,
)

/** Le locataire, sur quatre lignes : prénom, nom (requis), courriel, téléphone. */
@Composable
private fun ChampsLocataire(locataire: IdentiteLocataire, change: (IdentiteLocataire) -> Unit) {
    ChampPersonne(locataire.prenom, { change(locataire.copy(prenom = it)) }, R.string.monlot_prenom, ReperesEspaceCS.ARRIVANT_PRENOM, KeyboardCapitalization.Words)
    ChampPersonne(locataire.nom, { change(locataire.copy(nom = it)) }, R.string.monlot_nom, ReperesEspaceCS.ARRIVANT_NOM, KeyboardCapitalization.Words)
    ChampPersonne(locataire.courriel, { change(locataire.copy(courriel = it)) }, R.string.monlot_courriel, clavier = KeyboardType.Email)
    ChampPersonne(locataire.telephone, { change(locataire.copy(telephone = it)) }, R.string.monlot_telephone, clavier = KeyboardType.Phone)
}

@Composable
private fun ChampNotes(valeur: String, changer: (String) -> Unit) {
    OutlinedTextField(
        value = valeur,
        onValueChange = changer,
        label = { Text(stringResource(R.string.monlot_notes)) },
        minLines = 2,
        maxLines = 6,
        modifier = Modifier.fillMaxWidth(),
    )
}
