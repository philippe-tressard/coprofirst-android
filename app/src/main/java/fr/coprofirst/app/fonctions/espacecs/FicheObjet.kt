// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.ConfirmationDAbandon
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.perimetres.ArbreDesPerimetres
import fr.coprofirst.app.commun.perimetres.ChoixDePerimetres
import fr.coprofirst.app.commun.perimetres.ChoixPerimetres
import fr.coprofirst.app.commun.perimetres.LieuDeLaSaisie
import fr.coprofirst.app.commun.perimetres.ServicePerimetres
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.commun.texte.Recherche

/**
 * La fiche d'une clé, d'un matériel ou d'un consommable (`FormulaireObjet.svelte`), à l'ajout comme à la correction : un nom et un rangement suffisent.
 * Les photos viennent avant ce qui est facultatif : au téléphone, c'est le geste principal. « Enregistrer » attend celle qui part, et
 * demande avant de se passer de celle qui n'est pas partie ; quitter une fiche entamée se confirme. Sur une fiche qui existe, chaque
 * photo s'ajoute et se retire aussitôt. `faite` : la saisie envoyée et la fiche gardée par le serveur.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleObjet(
    depart: SaisieObjet,
    objets: List<ObjetRead>,
    outils: FeuillesDuMateriel,
    fermer: () -> Unit,
    faite: (SaisieObjet, ObjetRead) -> Unit,
) {
    var saisie by rememberSaveable { mutableStateOf(depart) }
    var aRetirer by rememberSaveable { mutableStateOf<String?>(null) }
    var abandon by rememberSaveable { mutableStateOf(false) }
    var sansPhoto by rememberSaveable { mutableStateOf(false) }
    val envoi = rememberEnvoi()

    fun retouchee(maj: ObjetRead) {
        outils.gestes.remplacer(maj)
        saisie = saisie.copy(photos = maj.photosUrls.orEmpty())
    }

    val depot = rememberDepotDePhoto(outils.service::deposer) { url ->
        val corrige = saisie.corrige
        if (corrige == null) saisie = saisie.copy(photos = saisie.photos + url) else retouchee(outils.service.retoucherPhotos(corrige, ajouter = listOf(url)))
    }
    val quitter = {
        // Une photo partie peut être arrivée : la liste dira ce que le serveur a gardé.
        if (depot.photo != null && saisie.corrige != null) outils.gestes.relire()
        depot.oublier()
        fermer()
    }
    val entamee = saisie != depart || depot.photo != null
    val annuler = { if (entamee) abandon = true else quitter() }
    val enregistrer = {
        envoi.lancer(effacer = true) {
            faite(saisie, outils.gestes.enregistrer(saisie))
            depot.oublier()
            fermer()
        }
    }
    val titre = stringResource(if (saisie.corrige == null) R.string.materiel_ajouter else R.string.materiel_corriger)
    FeuilleDeSaisie(envoi, rememberEtatDeFeuille(envoi.enCours, retenue = entamee), titre, annuler) {
        ChampsObligatoires(saisie, objets, outils) { saisie = it }
        PhotosObjet(saisie.photos, depot, outils.session, actif = !envoi.enCours) { url ->
            if (saisie.corrige == null) saisie = saisie.copy(photos = saisie.photos - url) else aRetirer = url
        }
        if (saisie.cle) Perimetres(R.string.materiel_ouvre, ReperesMateriel.FICHE_OUVRE, saisie.ouvre, outils.perimetres) { saisie = saisie.copy(ouvre = it) }
        NoteLibre(saisie.note) { saisie = saisie.copy(note = it) }
        BoutonsFeuille(envoi.enCours, ReperesMateriel.FICHE_ENREGISTRER, annuler, actif = saisie.complete && !depot.enCours) {
            if (depot.photo != null) sansPhoto = true else enregistrer()
        }
    }
    if (abandon) ConfirmationDAbandon(stringResource(R.string.materiel_abandonner_titre), ReperesMateriel.FICHE_ABANDONNER, { abandon = false }, quitter)
    if (sansPhoto) {
        ConfirmationDeGeste(
            stringResource(R.string.materiel_photo_restee), depot.echec, stringResource(R.string.materiel_sans_photo), ReperesMateriel.FICHE_SANS_PHOTO,
            fermer = { sansPhoto = false }, confirmer = enregistrer,
        )
    }
    aRetirer?.let { url ->
        val corrige = saisie.corrige ?: return@let
        ConfirmationDeGeste(
            stringResource(R.string.espacecs_annonces_supprimer), stringResource(R.string.materiel_photo_retirer_question),
            stringResource(R.string.espacecs_supprimer), ReperesMateriel.CONFIRMER, fermer = { aRetirer = null },
        ) { envoi.lancer(effacer = true) { retouchee(outils.service.retoucherPhotos(corrige, retirer = listOf(url))) } }
    }
}

/** Le nom, le type — il ne change plus ensuite —, où ça se range, combien, et le repère de l'étiquette. */
@Composable
private fun ChampsObligatoires(saisie: SaisieObjet, objets: List<ObjetRead>, outils: FeuillesDuMateriel, changer: (SaisieObjet) -> Unit) {
    val creation = saisie.corrige == null
    val mots = saisie.type ?: TypeDObjet.Materiel
    if (creation) {
        Libelle(stringResource(R.string.espacecs_badges_type))
        FlowCapsules(espace = 8.dp) {
            TypeDObjet.offerts(outils.session.installation, objets).forEach { type ->
                Pastille(stringResource(type.libelle), saisie.type == type, Modifier.testTag(ReperesMateriel.ficheNature(type.nature.value))) { changer(saisie.de(type)) }
            }
        }
    }
    ChampDeFiche(
        saisie.libelle, { changer(saisie.copy(libelle = it.take(SaisieObjet.LIBELLE_MAX))) }, R.string.monlot_nom, ReperesMateriel.FICHE_NOM,
        exemple = stringResource(mots.exemple),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (objets.perimetreDuRangement(outils.session.installation)) {
            Libelle(stringResource(R.string.materiel_rangement))
            Perimetres(R.string.espacecs_annonces_perimetre, ReperesMateriel.FICHE_PERIMETRE, saisie.lieux, outils.perimetres) { changer(saisie.copy(lieux = it)) }
        }
        ChampDeFiche(
            saisie.rangement, { changer(saisie.copy(rangement = it.take(SaisieObjet.RANGEMENT_MAX))) }, R.string.materiel_lieu, ReperesMateriel.FICHE_LIEU,
            exemple = stringResource(R.string.materiel_lieu_exemple),
        )
        val connus = objets.rangements().filter { it != saisie.rangement && Recherche.contientTousLesMots(listOf(it), saisie.rangement) }.take(LIEUX_PROPOSES)
        if (connus.isNotEmpty()) FlowCapsules(espace = 8.dp) { connus.forEach { lieu -> Pastille(lieu, retenue = false) { changer(saisie.copy(rangement = lieu)) } } }
    }
    ChampDeFiche(
        saisie.quantite, { changer(saisie.copy(quantite = it.filter(Char::isDigit).take(saisie.bornes.last.toString().length))) }, mots.quantite, ReperesMateriel.FICHE_QUANTITE,
        aide = if (creation) mots.quantiteAide else mots.quantiteAideCorrection, clavier = KeyboardType.Number,
    )
    ChampDeFiche(
        saisie.repere, { changer(saisie.copy(repere = it.take(SaisieObjet.REPERE_MAX))) }, R.string.materiel_repere, ReperesMateriel.FICHE_REPERE,
        exemple = stringResource(mots.repere),
        aide = if (creation) R.string.materiel_repere_creation else R.string.materiel_repere_correction,
        majuscules = KeyboardCapitalization.Characters,
    )
}

private const val LIEUX_PROPOSES = 4

@Composable
internal fun ChampDeFiche(
    valeur: String,
    changer: (String) -> Unit,
    @StringRes libelle: Int,
    repere: String,
    exemple: String? = null,
    @StringRes aide: Int? = null,
    clavier: KeyboardType = KeyboardType.Text,
    majuscules: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    erreur: String? = null,
) = OutlinedTextField(
    value = valeur,
    onValueChange = changer,
    label = { Text(stringResource(libelle)) },
    placeholder = exemple?.let { { Text(it) } },
    supportingText = when {
        // Annoncée quand elle paraît : ce que la saisie a de trop, et le bouton gris (#846).
        erreur != null -> { { Text(erreur, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }
        aide != null -> { { Text(stringResource(aide)) } }
        else -> null
    },
    isError = erreur != null,
    singleLine = true,
    keyboardOptions = KeyboardOptions(capitalization = majuscules, keyboardType = clavier, imeAction = ImeAction.Next),
    modifier = Modifier.fillMaxWidth().testTag(repere),
)

/**
 * Des lieux de la copropriété, facultatifs et repliés, sans défaut imposé : où ça se range, et « Ce qu'elle ouvre » pour une clé.
 * Comme sur le site, retirer le dernier lieu rend « Toute la copropriété » (`ChoixDePerimetres.basculer`), pas « Non précisé ».
 */
@Composable
private fun Perimetres(@StringRes titre: Int, repere: String, codes: Set<String>, service: ServicePerimetres, changer: (Set<String>) -> Unit) {
    var choix by remember { mutableStateOf(ChoixDePerimetres(codes)) }
    Repliee(
        titre, repere,
        resume = { if (codes.isEmpty()) Note(stringResource(R.string.arrivee_non_precise)) else LieuDeLaSaisie(codes, service, "$repere.lieu") },
    ) {
        val lu = rememberChargement({ ArbreDesPerimetres(service.perimetres()) })
        when (val etat = lu.etat) {
            is EtatChargement.Pret -> ChoixPerimetres(
                etat.valeur, choix, { choix = it; changer(it.codes) }, "$repere.choix",
            )
            is EtatChargement.Echec -> MessageErreur(etat.erreur, reessayer = lu::reessayer)
            EtatChargement.EnCours -> Note(stringResource(R.string.chargement))
        }
    }
}

@Composable
private fun NoteLibre(note: String, changer: (String) -> Unit) = Repliee(
    R.string.materiel_note, ReperesMateriel.FICHE_NOTE,
    resume = { Note(stringResource(if (note.isBlank()) R.string.materiel_aucune else R.string.materiel_renseignee)) },
) {
    OutlinedTextField(
        value = note,
        onValueChange = { changer(it.take(SaisieObjet.NOTE_MAX)) },
        label = { Text(stringResource(R.string.materiel_note)) },
        minLines = 3,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().testTag(ReperesMateriel.FICHE_NOTE + ".texte"),
    )
}

/** Une section facultative : son titre, et ce qu'elle contient tant qu'elle est repliée. */
@Composable
private fun Repliee(@StringRes titre: Int, repere: String, resume: @Composable () -> Unit, contenu: @Composable () -> Unit) {
    var ouverte by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EnTeteDepliable(ouverte, stringResource(if (ouverte) R.string.avis_replier else R.string.avis_deplier), { ouverte = !ouverte }, Modifier.testTag(repere)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Libelle(stringResource(titre))
                if (!ouverte) resume()
            }
        }
        if (ouverte) contenu()
    }
}
