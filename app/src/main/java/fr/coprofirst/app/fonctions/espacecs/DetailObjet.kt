// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.DetentionRead
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.TexteCourant
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.pieces.FormatPieces
import fr.coprofirst.app.commun.pieces.PiecesJointes
import fr.coprofirst.app.commun.pieces.PiecesJointesVue
import fr.coprofirst.app.commun.texte.Separateur

/**
 * La carte ouverte (`CorpsObjet.svelte`) : chaque exemplaire en main et ses gestes, puis sa place, sa note, ses photos, qui l'a eu,
 * et la fiche. Un seul geste plein : celui qu'on attend.
 */
@Composable
internal fun DetailObjet(objet: ObjetRead, sur: SurCarte) {
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
        objet.enMain.forEach { detention ->
            ExemplaireEnMain(objet, detention, sur)
            HorizontalDivider(color = LocalCouleurs.current.border)
        }
        Place(objet, sur)
        objet.note?.takeIf { it.isNotBlank() }?.let { TexteCourant(it) }
        PiecesJointesVue(PiecesJointes(objet.photosUrls.orEmpty()), sur.session, format = FormatPieces.Compact, ouverture = sur.ouverture)
        if (objet.sePrete) Historique(objet, sur.service)
        LaFiche(objet, sur)
    }
}

/** Un exemplaire EN MAIN (`LigneDetention.svelte`) : qui l'a, comment le joindre, depuis quand et jusqu'à quand. */
@Composable
private fun ExemplaireEnMain(objet: ObjetRead, d: DetentionRead, sur: SurCarte) {
    val mien = d.moi == true
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowCapsules {
            TexteCourant((if (mien) stringResource(R.string.affaire_vous) else d.nom) + d.fonction?.let { Separateur.tiret + it }.orEmpty())
            if (d.enRetard == true) PastilleTeinte(stringResource(R.string.materiel_en_retard), "badge-red", compacte = true)
        }
        Coordonnees(d.courriel, listOfNotNull(d.telephone))
        val precisions = listOfNotNull(
            stringResource(R.string.masquage_depuis, FormatsDuSite.dateCourte(d.prisLe.toInstant())),
            d.retourPrevu?.let { stringResource(R.string.materiel_retour_attendu, it.dite()) } ?: stringResource(R.string.materiel_permanent),
            d.saisiParNom?.takeIf { it != d.nom }?.let { stringResource(R.string.materiel_note_par, it) },
        )
        Note(precisions.joinToString(Separateur.point))
    }
    if (objet.archivee || !objet.sePrete) return
    FlowCapsules(espace = 8.dp) {
        sur.Geste(if (mien) R.string.materiel_je_rends else R.string.materiel_rendu, "rendre", objet, d, principal = objet.enTete?.id == d.id) {
            sur.gestes.rendre(objet, d, it)
        }
        if (!mien) sur.Geste(R.string.materiel_je_le_prends, "prendre", objet, d) { sur.gestes.prendre(objet, d, it) }
        sur.Geste(R.string.materiel_confier_a, "confier", objet, d) { sur.ouvrir(FeuilleMateriel.Confier(objet.id, d.id)) }
        sur.Geste(R.string.materiel_autre_date, "date", objet, d) { sur.ouvrir(FeuilleMateriel.ChangerDate(objet.id, d.id)) }
        sur.Geste(R.string.materiel_perdu_geste, "perdre", objet, d) { sur.demander(QuestionMateriel.Perdre(objet, d)) }
    }
}

/** Sa place, ce qu'on en sait, et les gestes sur ce qui s'y trouve. */
@Composable
private fun Place(objet: ObjetRead, sur: SurCarte) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LieuDeRangement(objet.ouSeRange)
        if (objet.stock) Precision(stringResource(R.string.materiel_en_stock, FormatsDuSite.nombre(objet.quantite)))
        if (objet.plusieurs) Precision(stringResource(R.string.materiel_place, FormatsDuSite.nombre(objet.disponibles), FormatsDuSite.nombre(objet.quantite)))
        val vu = objet.vuLe?.let { FormatsDuSite.dateCourte(it.toInstant()) }
        val connu = listOfNotNull(
            when {
                vu == null -> stringResource(R.string.materiel_ajoute_le, FormatsDuSite.dateCourte(objet.creeLe.toInstant()))
                objet.vuParNom == null -> stringResource(R.string.materiel_vu_le, vu)
                else -> stringResource(R.string.materiel_vu_par, vu, objet.vuParNom.orEmpty())
            },
            objet.derniere?.let { stringResource(R.string.materiel_derniere, it.nom, FormatsDuSite.dateCourte(it.renduLe?.toInstant())) },
        )
        Note(connu.joinToString(Separateur.point))
        if (objet.perdus > 0) Note(pluralStringResource(R.plurals.materiel_perdus, objet.perdus, FormatsDuSite.nombre(objet.perdus)), couleur = LocalCouleurs.current.danger)
    }
    if (objet.archivee) return
    FlowCapsules(espace = 8.dp) {
        val aSaPlace = objet.disponibles > 0
        if (objet.stock) {
            if (objet.aPrendre) sur.Geste(R.string.materiel_jen_prends, "consommer", objet, principal = true) { sur.gestes.consommer(objet, it) }
            sur.Geste(R.string.materiel_reapprovisionner, "reapprovisionner", objet, principal = !objet.aPrendre) { sur.ouvrir(FeuilleMateriel.Reapprovisionner(objet.id)) }
        }
        if (aSaPlace && objet.sePrete) {
            sur.Geste(R.string.materiel_je_prends, "prendre", objet, principal = objet.enTete == null) { sur.gestes.prendre(objet, null, it) }
            sur.Geste(R.string.materiel_confier_a, "confier", objet) { sur.ouvrir(FeuilleMateriel.Confier(objet.id, null)) }
        }
        if (aSaPlace) sur.Geste(R.string.materiel_vu, "vu", objet) { sur.gestes.vu(objet, it) }
        if (aSaPlace && objet.sePrete) {
            sur.Geste(R.string.materiel_introuvable, "perdre", objet) { sur.demander(QuestionMateriel.Perdre(objet, null)) }
        }
        if (objet.perdus > 0) sur.Geste(R.string.materiel_retrouve, "retrouver", objet) { sur.gestes.retrouver(objet, it) }
        // Une clé ne tombe pas en panne : c'est la serrure, et c'est un dossier.
        if (objet.nature == ObjetRead.Nature.MATERIEL || objet.enPanne) {
            sur.Geste(if (objet.enPanne) R.string.materiel_repare else R.string.materiel_en_panne, "panne", objet) { sur.gestes.panne(objet, it) }
        }
        if (objet.enPanne) sur.Geste(R.string.materiel_ouvrir_dossier, "dossier", objet) { sur.dossier() }
    }
}

/** « Qui l'a eu », lu quand on déplie : ce que la conservation a effacé, l'API ne le rend plus. */
@Composable
private fun Historique(objet: ObjetRead, service: ServiceMateriel) {
    var ouvert by rememberSaveable(objet.id) { mutableStateOf(false) }
    Column {
        EnTeteDepliable(
            ouvert, stringResource(if (ouvert) R.string.avis_replier else R.string.avis_deplier), { ouvert = !ouvert },
            Modifier.testTag(ReperesMateriel.geste("historique", objet.id)),
        ) { Libelle(stringResource(R.string.materiel_historique), Modifier.weight(1f)) }
        if (!ouvert) return@Column
        Chargement(
            charger = { service.historique(objet.id) }, cle = objet, enRetrait = false,
            squelette = { Note(stringResource(R.string.materiel_squelette_lieu)) },
        ) { lignes, _ ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lignes.isEmpty()) Precision(stringResource(R.string.materiel_historique_vide))
                lignes.forEach { d ->
                    Column {
                        TexteCourant(d.nom + d.fonction?.let { Separateur.tiret + it }.orEmpty())
                        val perdu = d.perdu == true
                        Note(
                            listOfNotNull(
                                stringResource(R.string.locataires_du_au, FormatsDuSite.dateHeure(d.prisLe.toInstant()), FormatsDuSite.dateHeure(d.renduLe?.toInstant())),
                                if (perdu) stringResource(R.string.materiel_perdu) else null,
                                d.renduParUnAutre?.let { stringResource(if (perdu) R.string.materiel_note_par else R.string.materiel_retour_par, it) },
                            ).joinToString(Separateur.point),
                        )
                    }
                }
            }
        }
    }
}

/** L'étiquette, puis les gestes sur la fiche elle-même ; aux Archives, la ressortir ou la supprimer. */
@Composable
private fun LaFiche(objet: ObjetRead, sur: SurCarte) {
    val ressources = LocalResources.current
    if (!objet.archivee) {
        val geste = gesteEnLigne(sur.ouverture.enCours == null)
        BoutonContour(R.string.materiel_etiquette, geste.modifier.testTag(ReperesMateriel.geste("etiquette", objet.id)), actif = geste.actif) {
            sur.service.etiquettes(sur.ouverture, ressources.getString(R.string.materiel_etiquette), objet = objet.id)
        }
    }
    FlowCapsules(espace = 8.dp) {
        if (objet.archivee) {
            sur.Geste(R.string.espacecs_annonces_restaurer, "restaurer", objet) { sur.gestes.restaurer(objet, it) }
            if (sur.administrateur) sur.Geste(R.string.materiel_supprimer, "supprimer", objet) { sur.demander(QuestionMateriel.Supprimer(objet)) }
        } else {
            sur.Geste(R.string.materiel_corriger, "corriger", objet) { sur.ouvrir(FeuilleMateriel.Corriger(objet.id)) }
            sur.Geste(R.string.geste_archiver, "archiver", objet) { sur.demander(QuestionMateriel.Archiver(objet)) }
        }
    }
}
