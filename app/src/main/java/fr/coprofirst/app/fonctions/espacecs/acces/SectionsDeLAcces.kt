// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.acces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.PorteProposee
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.LigneACocher
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.monlot.SectionPliee
import fr.coprofirst.app.session.ErreurService

/** L'espace entre deux pastilles touchables. */
internal val ESPACE = 8.dp

/** Ce qu'il ouvre : des portes restreintes par type, servies ; celles que ses lots justifient se PROPOSENT, et rien ne se coche seul. */
@Composable
internal fun SectionPortes(type: TypeAcces, saisie: SaisieAcces, propositions: PropositionsAcces, service: ServiceDuParc, changer: (SaisieAcces) -> Unit) {
    val parPrestataire = saisie.detenteur == Detenteur.Prestataire
    val suitLeLot = propositions.suitLeLot(type)
    val n = saisie.perimetres.size
    val resume = when {
        n > 0 -> pluralStringResource(R.plurals.acces_lieux, n, FormatsDuSite.nombre(n))
        parPrestataire -> stringResource(R.string.acces_portes_a_choisir)
        suitLeLot -> stringResource(R.string.acces_portes_deduites)
        else -> stringResource(R.string.acces_portes_fixes)
    }
    SectionPliee(stringResource(R.string.acces_portes), ReperesDuParc.PORTES, ouverte = n > 0 || saisie.exceptionCs, resume = resume) {
        Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
            FlowCapsules(espace = ESPACE) {
                propositions.portes(type, saisie.perimetres).forEach { porte ->
                    Pastille(porte.libelle, porte.code in saisie.perimetres, Modifier.testTag(ReperesDuParc.porte(porte.code))) { changer(saisie.basculer(porte.code, propositions.arbre)) }
                }
            }
            if (suitLeLot && saisie.detenteur in AVEC_LOT) PortesProposees(saisie, propositions, service, changer)
            Note(stringResource(if (parPrestataire) R.string.acces_portes_aide_prestataire else if (suitLeLot) R.string.acces_portes_aide else R.string.acces_portes_aide_fixes))
            LigneACocher(stringResource(R.string.acces_exception), saisie.exceptionCs, Modifier.testTag(ReperesDuParc.EXCEPTION)) { changer(saisie.copy(exceptionCs = it)) }
            Note(stringResource(R.string.acces_exception_aide))
        }
    }
}

private val AVEC_LOT = setOf(Detenteur.Lot, Detenteur.Personne)

@Composable
private fun PortesProposees(saisie: SaisieAcces, propositions: PropositionsAcces, service: ServiceDuParc, changer: (SaisieAcces) -> Unit) {
    var portes by remember { mutableStateOf(emptyList<PorteProposee>()) }
    LaunchedEffect(saisie.porteur, saisie.lot) {
        // Celles du lot d'avant ne se reprennent pas pour celui-ci.
        portes = emptyList()
        if (saisie.porteur == null && saisie.lot == null) return@LaunchedEffect
        portes = try {
            service.portesProposees(saisie.porteur, saisie.lot)
        } catch (_: ErreurService) {
            // Une proposition absente n'arrête aucun geste.
            emptyList()
        }
    }
    if (portes.isEmpty()) return
    val reprises = portes.all { it.code in saisie.perimetres }
    Carte(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(verticalArrangement = Arrangement.spacedBy(ESPACE)) {
            TitreDeBloc(stringResource(R.string.acces_justifiees))
            portes.forEach { Note((propositions.arbre.noeud(it.code)?.libelle ?: it.code) + Separateur.tiret + it.raison) }
            BoutonContour(if (reprises) R.string.acces_proposition_reprise else R.string.acces_reprendre, Modifier.testTag(ReperesDuParc.REPRENDRE), actif = !reprises) {
                changer(saisie.copy(perimetres = saisie.perimetres + portes.map { it.code }))
            }
        }
    }
}

/** Deux textes, deux lecteurs : la note pour l'occupant, et le commentaire que le conseil garde pour lui. */
@Composable
internal fun SectionTextes(saisie: SaisieAcces, changer: (SaisieAcces) -> Unit) {
    val rempli = saisie.commentaire.isNotBlank() || saisie.noteOccupant.isNotBlank()
    SectionPliee(
        stringResource(R.string.espacecs_badges_commentaire), ReperesDuParc.TEXTES, ouverte = rempli,
        resume = stringResource(if (rempli) R.string.acces_renseigne else R.string.acces_aucun),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
            ChampLong(saisie.noteOccupant, { changer(saisie.copy(noteOccupant = it)) }, R.string.acces_note, R.string.acces_note_exemple, R.string.acces_note_aide, ReperesDuParc.NOTE)
            ChampLong(
                saisie.commentaire, { changer(saisie.copy(commentaire = it)) }, R.string.demandes_commentaire_cs_champ,
                R.string.acces_commentaire_exemple, R.string.acces_commentaire_aide, ReperesDuParc.COMMENTAIRE,
            )
        }
    }
}

@Composable
internal fun SectionDossier(saisie: SaisieAcces, changer: (SaisieAcces) -> Unit) = SectionPliee(
    stringResource(R.string.acces_dossier), ReperesDuParc.DOSSIERS, ouverte = saisie.dossier.isNotBlank(),
    resume = saisie.dossier.trim().ifEmpty { stringResource(R.string.materiel_aucune) },
) {
    ChampDUneLigne(saisie.dossier, { changer(saisie.copy(dossier = it)) }, R.string.acces_dossier, R.string.acces_dossier_exemple, R.string.acces_dossier_aide, ReperesDuParc.DOSSIER)
}

/** Une référence, telle qu'on la lit sur l'objet ou sur le dossier : en capitales, jamais corrigée. */
@Composable
internal fun ChampDUneLigne(valeur: String, changer: (String) -> Unit, libelle: Int, exemple: Int, aide: Int, repere: String) = OutlinedTextField(
    valeur, changer, Modifier.fillMaxWidth().testTag(repere), singleLine = true,
    label = { Text(stringResource(libelle)) }, placeholder = { Text(stringResource(exemple)) }, supportingText = { Text(stringResource(aide)) },
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Next),
)

@Composable
private fun ChampLong(valeur: String, changer: (String) -> Unit, libelle: Int, exemple: Int, aide: Int, repere: String) = OutlinedTextField(
    valeur, { changer(it.take(SaisieAcces.TEXTE_MAX)) }, Modifier.fillMaxWidth().testTag(repere), minLines = 2, maxLines = 6,
    label = { Text(stringResource(libelle)) }, placeholder = { Text(stringResource(exemple)) }, supportingText = { Text(stringResource(aide)) },
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
)
