// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import fr.coprofirst.api.modeles.MotifRetour
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.texte.phraseEnGras
import fr.coprofirst.app.session.ErreurService

/** La longueur d'un commentaire admise par le serveur (`Commentaire`, 500 caractères). */
private const val COMMENTAIRE_MAX = 500

/** Les motifs d'un retour, dans l'ordre du site. */
private val MOTIFS = listOf(MotifRetour.JAMAIS_REMIS to R.string.monlot_motif_jamais_remis, MotifRetour.RENDU to R.string.monlot_motif_rendu)

/** Ce que la feuille d'un geste commenté dit : son titre, son verbe, ce qu'elle annonce une fois faite. */
private class TextesDuGeste(val titre: Int, val verbe: Int, val fait: Int)

/**
 * Un geste qui laisse un mot daté (`GesteCommente.svelte`, coprofirst#4055, #716) : rendre un lot, retirer un locataire,
 * commenter un bail. Ce mot sert de preuve aux deux parties : la feuille dit, avant l'envoi, qui le lira et qu'il ne se
 * modifie pas. `question` : ce que le geste engage, en rouge au bouton ; sans elle, le commentaire est le geste, et il est
 * requis. L'avis se dit et `fait` se joue APRÈS la fermeture : relire dessous retirerait la feuille avant la fin de l'envoi.
 */
@Composable
private fun FeuilleCommentee(
    textes: TextesDuGeste,
    avis: AvisDuGeste,
    fermer: () -> Unit,
    fait: () -> Unit,
    question: AnnotatedString? = null,
    avecMotif: Boolean = false,
    envoyer: suspend (commentaire: String, motif: MotifRetour?) -> Unit,
) {
    var motif by rememberSaveable { mutableStateOf<MotifRetour?>(null) }
    var commentaire by rememberSaveable { mutableStateOf("") }
    var envoye by remember { mutableStateOf(false) }
    val succes = stringResource(textes.fait)
    val fermerPuisDire = {
        fermer()
        avis.feuilleFermee()
        if (envoye) fait()
    }
    Feuille(textes.titre, fermerPuisDire, libelle = textes.verbe, danger = question != null, envoyer = {
        val texte = commentaire.trim()
        if (avecMotif && motif == null) throw ErreurService.Refus(it.getString(R.string.monlot_choisir_un_motif), 0)
        if (question == null && texte.isEmpty()) throw ErreurService.Refus(it.getString(R.string.monlot_ecrire_un_commentaire), 0)
        envoyer(texte, motif)
        avis.direApresFermeture(succes)
        envoye = true
    }) {
        val couleurs = LocalCouleurs.current
        question?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = couleurs.text) }
        if (avecMotif) {
            Libelle(stringResource(R.string.monlot_motif))
            Column(Modifier.selectableGroup().testTag(ReperesMonLot.RETOUR_MOTIF)) {
                MOTIFS.forEach { (valeur, libelle) -> Choix(stringResource(libelle), motif == valeur) { motif = valeur } }
            }
        }
        OutlinedTextField(
            value = commentaire,
            onValueChange = { commentaire = it.take(COMMENTAIRE_MAX) },
            label = { Text(stringResource(if (question == null) R.string.monlot_commentaire else R.string.monlot_commentaire_facultatif)) },
            minLines = 3,
            maxLines = 8,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag(ReperesMonLot.COMMENTAIRE),
        )
        Text(stringResource(R.string.monlot_commentaire_aide), style = MaterialTheme.typography.bodySmall, color = couleurs.textMuted)
    }
}

/** « Rendre ce lot » (locataire) : le motif, requis, et un commentaire. */
@Composable
internal fun FeuilleRendre(lot: LotDuCompte, service: ServiceRetours, avis: AvisDuGeste, fermer: () -> Unit, rendu: () -> Unit) {
    val nom = lot.intitule()
    FeuilleCommentee(
        TextesDuGeste(R.string.monlot_rendre_ce_lot, R.string.monlot_rendre_ce_lot, R.string.monlot_lot_rendu), avis, fermer, rendu,
        question = phraseEnGras(stringResource(R.string.monlot_rendre_question, nom), nom), avecMotif = true,
    ) { commentaire, motif -> service.rendre(lot.id, requireNotNull(motif) { "la feuille l'exige" }, commentaire) }
}

/** « Retirer » (bailleur) : le locataire rattaché sans bail n'a plus ce lot. */
@Composable
internal fun FeuilleRetirer(rattache: LocataireRattache, service: ServiceRetours, avis: AvisDuGeste, fermer: () -> Unit, retire: () -> Unit) =
    FeuilleCommentee(
        TextesDuGeste(R.string.monlot_retirer, R.string.monlot_retirer, R.string.monlot_lot_retire), avis, fermer, retire,
        question = phraseEnGras(stringResource(R.string.monlot_retirer_question, rattache.nom), rattache.nom),
    ) { commentaire, _ -> service.retirer(rattache, commentaire) }

/**
 * « 💬 Ajouter un commentaire », sous l'historique de tout bail, terminé compris ; absent d'une installation qui ne le sert
 * pas. `ajoute` : l'historique s'ouvre et le montre.
 */
@Composable
internal fun CommenterLeBail(bail: Int, historique: HistoriqueDesBaux, avis: AvisDuGeste, ajoute: () -> Unit) {
    if (!historique.sertLesCommentaires) return
    var ouvert by rememberSaveable { mutableStateOf(false) }
    BoutonDeGeste(stringResource(R.string.monlot_ajouter_un_commentaire), ReperesMonLot.commenter(bail)) { ouvert = true }
    if (ouvert) {
        FeuilleCommentee(
            TextesDuGeste(R.string.monlot_commentaire_titre, R.string.monlot_ajouter_le_commentaire, R.string.monlot_commentaire_ajoute),
            avis, fermer = { ouvert = false }, fait = ajoute,
        ) { commentaire, _ -> historique.commenter(bail, commentaire) }
    }
}

/** « Rendre ce lot », ou le refus servi à sa place ; rien d'une installation qui ne le sert pas. */
@Composable
internal fun RendreCeLot(lot: LotDuCompte, retours: RetoursLus?, ouvrir: (LotDuCompte) -> Unit) {
    if (retours == null) return
    if (retours.peutRendre(lot.id)) {
        BoutonDeGeste(stringResource(R.string.monlot_rendre_ce_lot), ReperesMonLot.rendre(lot.id)) { ouvrir(lot) }
    } else {
        retours.refusDe(lot.id)?.let { Sourd(it) }
    }
}

/** Le bouton d'un geste dans une carte, grisé en consultation hors ligne. */
@Composable
internal fun BoutonDeGeste(libelle: String, repere: String, agir: () -> Unit) {
    val geste = gesteEnLigne()
    TextButton(onClick = agir, enabled = geste.actif, modifier = geste.modifier.testTag(repere)) { Text(libelle) }
}
