// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.AccesFiche
import fr.coprofirst.api.modeles.AffaireFiche
import fr.coprofirst.api.modeles.BailFiche
import fr.coprofirst.api.modeles.MandatFiche
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.monlot.LibellesMonLot
import fr.coprofirst.app.fonctions.monlot.entreeLue

// Les sections que la fiche d'une personne et celle d'un lot ont en commun (`TableBauxFiche.svelte` et ses voisines).
// Un tableau du site devient une suite de cartes ; sur la fiche d'un lot, le lot ne s'y répète pas.

/** Les baux : le locataire et ses coordonnées, le bailleur, la période, l'état, les objets remis et les notes. */
internal fun LazyListScope.sectionBaux(baux: List<BailFiche>, liens: LiensDeFiche) {
    titreDeSection("baux", R.string.fiches_baux, baux.size)
    cartesDeSection("baux", baux, R.string.fiches_aucun_bail) { bail ->
        CarteDeFiche {
            LotDeLaCarte(bail.lotNom, bail.lotId, liens)
            PastilleTeinte(LibellesMonLot.statutBail(bail.statut.value), compacte = true)
            LigneFiche(stringResource(R.string.fiches_locataire)) { PersonneNommee(bail.locataire, liens, coordonnees = true) }
            LigneFiche(stringResource(R.string.fiches_bailleur)) { PersonneNommee(bail.bailleur, liens) }
            LigneFiche(stringResource(R.string.fiches_periode), periode(entreeLue(bail.dateEntree.toString(), bail.dateEntreeConnue != false, FormatsDuSite::date), bail.dateSortieReelle ?: bail.dateSortiePrevue))
            val remis = bail.objets.orEmpty().map { quantite(it.quantite, it.libelle) } + listOfNotNull(bail.notes?.takeIf { it.isNotBlank() })
            if (remis.isNotEmpty()) LigneFiche(stringResource(R.string.fiches_objets_remis), remis.joinToString("\n"))
        }
    }
}

/** Les mandats de gestion : qui gère quel lot, pour qui. */
internal fun LazyListScope.cartesDesMandats(mandats: List<MandatFiche>, liens: LiensDeFiche) =
    cartesDeSection("mandats", mandats, R.string.fiches_aucun_mandat) { mandat ->
        CarteDeFiche {
            LotDeLaCarte(mandat.lotNom, mandat.lotId, liens)
            PastilleTeinte(
                stringResource(if (mandat.actif) R.string.fiches_en_cours else R.string.fiches_termine),
                if (mandat.actif) "badge-green" else "badge-gray",
                compacte = true,
            )
            LigneFiche(stringResource(R.string.fiches_mandataire)) { PersonneNommee(mandat.mandataire, liens, coordonnees = true) }
            LigneFiche(stringResource(R.string.fiches_pour)) { PersonneNommee(mandat.bailleur, liens) }
            LigneFiche(stringResource(R.string.fiches_periode), periode(mandat.dateDebut, mandat.dateFin))
        }
    }

/**
 * Les badges et télécommandes : la carte du parc, chaque porteur et le lot menant à leur fiche. Sans porteur nommé un par
 * un (un stock, un prestataire, ou une installation d'avant le contrat 3.38.0), `porteur_nom` et son seul lien (#666).
 */
internal fun LazyListScope.sectionAcces(acces: List<AccesFiche>, liens: LiensDeFiche) {
    titreDeSection("acces", R.string.fiches_acces, acces.size)
    cartesDeSection("acces", acces, R.string.fiches_aucun_acces) {
        val porteurs = it.porteurs.orEmpty().map { p -> p.nom to liens.vers(liens.personne(p)) }
        CarteAccesDuParc(
            it.lu(liens.lotsParLaPorte),
            porteurs.ifEmpty { listOf(it.porteurNom to liens.vers(liens.personne(it.porteurId))) },
            liens.vers(liens.lot(it.lotId)),
        )
    }
}

/** Les dossiers que le lecteur peut lire ; toucher la carte ouvre le dossier. */
internal fun LazyListScope.sectionDossiers(affaires: List<AffaireFiche>, liens: LiensDeFiche, avecLot: Boolean) {
    titreDeSection("dossiers", R.string.fiches_dossiers, affaires.size)
    cartesDeSection("dossiers", affaires, R.string.fiches_aucun_dossier) { affaire ->
        val couleurs = LocalCouleurs.current
        CarteDeFiche {
            TexteQuiOuvre(
                affaire.numero + Separateur.tiret + affaire.titre,
                liens.affaire(affaire.id),
                stringResource(R.string.espacecs_ouvrir_affaire),
                ReperesFiches.dossier(affaire.id),
                MaterialTheme.typography.titleMedium,
            )
            FlowCapsules(espace = 8.dp) {
                affaire.etatLibelle?.takeIf { it.isNotBlank() }?.let {
                    PastilleTeinte(it, if (affaire.close == true) "badge-gray" else "badge-blue", compacte = true)
                }
                affaire.lotNom?.takeIf { avecLot && it.isNotBlank() }?.let {
                    Text(liens.nomDuLot(it), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
                }
            }
            LigneFiche(stringResource(R.string.fiches_ouvert_le), FormatsDuSite.date(affaire.creeLe.toInstant()))
            affaire.fermeLe?.let { LigneFiche(stringResource(R.string.fiches_clos_le), FormatsDuSite.date(it.toInstant())) }
            val auteur = affaire.auteur?.takeIf { it.nom.isNotBlank() }
            if (auteur != null) {
                LigneFiche(stringResource(R.string.fiches_auteur)) { PersonneNommee(auteur, liens) }
            } else {
                affaire.auteurNom?.takeIf { it.isNotBlank() }?.let { LigneFiche(stringResource(R.string.fiches_auteur), it) }
            }
        }
    }
}

/** La carte d'une ligne d'une section : ses lignes, espacées de même partout. */
@Composable
internal fun CarteDeFiche(contenu: @Composable () -> Unit) = Carte { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { contenu() } }

/** Le lot d'une carte, en titre, vers sa fiche ; rien sur la fiche de ce lot, qui le dit déjà. */
@Composable
private fun LotDeLaCarte(nom: String?, id: Int, liens: LiensDeFiche) {
    val visee = liens.lot(id)
    if (visee != liens.courante) LienDeFiche(liens.nomDuLot(nom), visee, liens, MaterialTheme.typography.titleMedium)
}

/** « 2 × Clé » : une quantité et ce qu'elle compte. */
internal fun quantite(nombre: Int, quoi: String): String = "${FormatsDuSite.nombre(nombre)} × $quoi"
