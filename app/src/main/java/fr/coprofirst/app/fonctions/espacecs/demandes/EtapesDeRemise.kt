// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.DemandeDetail
import fr.coprofirst.api.modeles.RemiseIn
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonDeCarte
import fr.coprofirst.app.commun.ChampDate
import fr.coprofirst.app.commun.ChoixDansUneListe
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.LigneDeChoix
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.MotsDeListe
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.OptionDeListe
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.TexteCourant
import fr.coprofirst.app.commun.acces.DemandesDeBadge
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.espacecs.aujourdhui
import kotlinx.coroutines.launch

/** Ce que le badge va devenir, avant de l'écrire : rien ne s'y saisit, le lot vient de la demande (`EtapeAffectation.svelte`). */
@Composable
internal fun EtapeAffectation(geste: GesteDEtape, nomIci: String) {
    val demande = geste.demande
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val objet = DemandesDeBadge.objet(demande.quantite, demande.typeLibelle) + Separateur.tiret + demande.codes.joinToString(", ")
        LigneFiche(stringResource(R.string.demandes_ligne_badge), objet)
        LigneFiche(stringResource(R.string.monlot_lot), demande.lot)
        LigneFiche(stringResource(R.string.materiel_en_main), demande.demandeurNom)
        if (demande.ouvre.isNotBlank()) LigneFiche(stringResource(R.string.demandes_ligne_ouvre), demande.ouvre)
    }
    Precision(stringResource(R.string.demandes_affectation_aide))
    // Le code n'est pas encore posé : il se change.
    BoutonDeCarte(R.string.demandes_autre_code, Modifier.testTag(ReperesDemandes.geste("codes.reprendre"))) { geste.gestes.vue.reprise = Etape.Stock.code }
    geste.Pied("affectation.valider", stringResource(R.string.demandes_affecter_au_lot)) { repere ->
        geste.jouer(repere, { getString(R.string.demandes_fait_affectation, nomIci) }) { affecter(demande.id) }
    }
}

/** La même chose là où le badge se programme : l'app n'y a pas accès, elle donne de quoi le recopier (`EtapeSite.svelte`). */
@Composable
internal fun EtapeSite(geste: GesteDEtape) {
    val demande = geste.demande
    val un = demande.codes.size <= 1
    TexteCourant(
        when {
            demande.deVigik -> stringResource(if (un) R.string.demandes_programmer_un else R.string.demandes_programmer_des)
            demande.site.isNotBlank() -> stringResource(if (un) R.string.demandes_passer_une else R.string.demandes_passer_des, demande.site)
            else -> stringResource(if (un) R.string.demandes_passer_une_sans_nom else R.string.demandes_passer_des_sans_nom)
        },
    )
    Column {
        ACopier(geste.gestes, stringResource(R.string.demandes_ligne_nom), demande.demandeurNom, "nom")
        ACopier(geste.gestes, stringResource(R.string.monlot_lot), demande.lot, "lot")
        ACopier(geste.gestes, stringResource(R.string.demandes_ligne_code), demande.codes.joinToString(", "), "code")
        ACopier(geste.gestes, stringResource(R.string.demandes_ligne_ouvre), demande.ouvre, "ouvre")
    }
    val verbe = when {
        demande.site.isNotBlank() -> stringResource(R.string.demandes_fait_dans, demande.site)
        demande.deVigik -> stringResource(R.string.demandes_vigik_programme)
        else -> stringResource(R.string.demandes_est_fait)
    }
    geste.Pied("site.valider", verbe) { repere -> geste.jouer(repere, { getString(R.string.demandes_note) }) { programmer(demande.id) } }
}

/** Une valeur à saisir une seconde fois ailleurs, et de quoi la recopier. */
@Composable
private fun ACopier(gestes: GestesDemandes, libelle: String, valeur: String, nom: String) {
    if (valeur.isBlank()) return
    val presse = LocalClipboard.current
    val portee = rememberCoroutineScope()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { LigneFiche(libelle, valeur) }
        IconButton(
            onClick = {
                portee.launch { presse.setClipEntry(ClipEntry(ClipData.newPlainText(libelle, valeur))) }
                gestes.direCopie(libelle)
            },
            modifier = Modifier.testTag(ReperesDemandes.geste("copier.$nom")),
        ) { Icon(Icons.Outlined.ContentCopy, stringResource(R.string.demandes_copier, libelle), tint = LocalCouleurs.current.primary) }
    }
}

/** Une autre personne que celles que le serveur propose, dont on écrit le nom. */
private const val AUTRE_PERSONNE = 0

/** Remettre au demandeur : par qui, quand, où. Il en est prévenu dans l'application (`EtapeRemise.svelte`). */
@Composable
internal fun EtapeRemise(geste: GesteDEtape, moi: Int?) {
    val demande = geste.demande
    var par by rememberSaveable { mutableStateOf(demande.remisParId ?: AUTRE_PERSONNE.takeIf { demande.dejaRemisParUnNom } ?: moi?.takeIf { id -> demande.remettants.any { it.id == id } }) }
    var nom by rememberSaveable { mutableStateOf(demande.remisParNom.takeIf { demande.dejaRemisParUnNom }.orEmpty()) }
    var le by rememberSaveable { mutableStateOf(demande.remisLe ?: aujourdhui()) }
    var lieu by rememberSaveable { mutableStateOf(demande.remisLieu?.value ?: RemiseIn.Lieu.BAL_DEMANDEUR.value) }

    ChoixDansUneListe(
        stringResource(R.string.demandes_remis_par),
        demande.remettants.map { OptionDeListe(it.id, it.nom) } + OptionDeListe(AUTRE_PERSONNE, stringResource(R.string.materiel_une_personne)),
        par, ReperesDemandes.geste("remise.par"),
        MotsDeListe(
            stringResource(R.string.materiel_choisir_personne), stringResource(R.string.raccourci_rechercher), stringResource(R.string.fiches_aucune_personne),
            ReperesDemandes.RECHERCHE, ReperesDemandes::remettant,
        ),
    ) { par = it }
    if (par == AUTRE_PERSONNE) {
        OutlinedTextField(
            value = nom,
            onValueChange = { nom = it.take(NOM_MAX) },
            label = { Text(stringResource(R.string.demandes_son_nom)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag(ReperesDemandes.geste("remise.nom")),
        )
    }
    ChampDate(stringResource(R.string.demandes_le), le, ReperesDemandes.geste("remise.le"), maximum = aujourdhui()) { le = it }
    Libelle(stringResource(R.string.fiches_ou))
    // Une ligne par lieu : le nom de la personne y va à la ligne, une pastille le couperait.
    Column(Modifier.selectableGroup()) {
        lieuxDeRemise(demande).forEach { (valeur, libelle) ->
            val choisi = lieu == valeur.value
            LigneDeChoix(libelle, Modifier.testTag(ReperesDemandes.lieu(valeur.value)).selectable(choisi, role = Role.RadioButton) { lieu = valeur.value }) {
                RadioButton(selected = choisi, onClick = null)
            }
        }
    }
    Precision(ceQuIlApprend(demande.sansCompte, R.string.demandes_prevenu))
    val ou = RemiseIn.Lieu.entries.firstOrNull { it.value == lieu && it != RemiseIn.Lieu.UNKNOWN_DEFAULT_OPEN_API }
    val remisPar = par
    geste.Pied(
        "remise.valider", stringResource(R.string.demandes_valider_remise),
        actif = ou != null && remisPar != null && (remisPar != AUTRE_PERSONNE || nom.isNotBlank()),
    ) { repere ->
        if (ou == null || remisPar == null) return@Pied
        val autre = remisPar == AUTRE_PERSONNE
        val remise = RemiseIn(le = le, lieu = ou, remisParId = remisPar.takeUnless { autre }, remisParNom = nom.trim().takeIf { autre })
        geste.jouer(repere, { getString(R.string.demandes_fait_remise) }) { remettre(demande.id, remise) }
    }
}

private val DemandeDetail.dejaRemisParUnNom: Boolean get() = remisParId == null && !remisParNom.isNullOrBlank() && remisLe != null

/** La longueur du nom d'une autre personne, celle du serveur. */
private const val NOM_MAX = 120

/** Où le badge est déposé (`lieuxDeRemise`) : la boîte du bailleur ne vaut que pour un locataire. */
@Composable
private fun lieuxDeRemise(demande: DemandeDetail): List<Pair<RemiseIn.Lieu, String>> = listOfNotNull(
    RemiseIn.Lieu.BAL_DEMANDEUR to stringResource(R.string.demandes_boite_de, demande.demandeurNom),
    if (demande.locataire) {
        val bailleur = demande.proprietaireNom.takeIf { it.isNotBlank() }?.let { stringResource(R.string.demandes_boite_bailleur_de, it) }
        RemiseIn.Lieu.BAL_BAILLEUR to (bailleur ?: stringResource(R.string.demandes_boite_bailleur))
    } else {
        null
    },
    RemiseIn.Lieu.MAIN_PROPRE to stringResource(R.string.demandes_main_propre),
)

/**
 * La facturation : le courriel au syndic, et le récapitulatif au demandeur et à son bailleur (`EtapeFacturation.svelte`). Rien ne part
 * d'ici : le bouton ouvre l'aperçu, qui seul envoie.
 */
@Composable
internal fun EtapeFacturation(geste: GesteDEtape) {
    val demande = geste.demande
    var euros by rememberSaveable { mutableStateOf(eurosSaisis(demande.montantCentimes ?: demande.montantProposeCentimes)) }
    val centimes = centimesLus(euros)
    val impossible = demande.envoiImpossible?.takeIf { it.isNotBlank() }
    impossible?.let {
        EncartAvertissement {
            val couleur = LocalCouleurs.current.warningTexte
            Note(stringResource(R.string.demandes_courriel_impossible), couleur = couleur, fort = true)
            Note(it, couleur = couleur)
            Note(stringResource(R.string.demandes_transmettez), couleur = couleur)
        }
    }
    OutlinedTextField(
        value = euros,
        onValueChange = { euros = it },
        label = { Text(stringResource(R.string.demandes_montant)) },
        isError = euros.isNotBlank() && centimes == null,
        supportingText = if (demande.montantProposeCentimes == null) ({ Text(stringResource(R.string.demandes_prix_regle)) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag(ReperesDemandes.geste("montant")),
    )
    val facture = demande.proprietaireNom.takeIf { demande.locataire && it.isNotBlank() }
    Precision(facture?.let { stringResource(R.string.demandes_facture_nom, it) } ?: stringResource(R.string.demandes_facture_proprietaire))
    if (demande.recapA.isNotEmpty()) Precision(stringResource(R.string.demandes_recap_a, demande.recapA.joinToString(", ")))
    if (demande.sansCompte == true) Precision(stringResource(R.string.demandes_sans_compte_aide))
    // La date ou le lieu se corrigent tant que rien n'est parti.
    BoutonDeCarte(R.string.demandes_corriger_remise, Modifier.testTag(ReperesDemandes.geste("remise.reprendre"))) { geste.gestes.vue.reprise = Etape.Remise.code }
    geste.Pied(
        "facturation.relire", stringResource(if (impossible == null) R.string.demandes_relire_envoyer else R.string.demandes_relire_terminer),
        actif = impossible != null || centimes != null,
    ) { geste.gestes.depart = Depart.Facturation(demande.id, centimes, sansEnvoi = impossible != null) }
}
