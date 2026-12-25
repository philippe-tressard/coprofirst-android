// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.FicheLot
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.fonctions.monlot.CaracteristiquesDuLot
import fr.coprofirst.app.fonctions.monlot.Sourd
import fr.coprofirst.app.fonctions.monlot.lu

/**
 * La fiche d'un lot (`FicheLot.svelte`) : le bien selon le règlement, puis ce qui s'y rattache — les personnes, les
 * baux, les mandats, les badges, les dossiers, les documents — et ce qui est « À vérifier ».
 *
 * Sous le bien, où il est (#660) : « Voir sur le plan des lots », puis son étage dessiné.
 */
internal fun LazyListScope.ficheLot(fiche: FicheLot, liens: LiensDeFiche) {
    val lot = fiche.lot
    enteteDeFiche(FormatsDuSite.nomServi(lot.nomDuLot), jointsParPoint(lot.batimentNom, lot.etageLibelleComplet), fiche.aVerifier.orEmpty().size) {
        lot.libelleNature?.takeIf { it.isNotBlank() }?.let { PastilleTeinte(it, "badge-blue") }
    }

    titreDeSection("bien", R.string.fiches_le_bien)
    blocDOnglet("bien") {
        CarteDeFiche {
            CaracteristiquesDuLot(lot.lu(), listOfNotNull(lot.batimentNom?.let { stringResource(R.string.admin_fiche_batiment) to it }))
            // Les tantièmes en clair, clé par clé : le tableau des charges de « Mes lots » n'est pas sur cet écran.
            lot.quotesParts.orEmpty().takeIf { it.isNotEmpty() }?.let { parts ->
                LigneFiche(
                    stringResource(R.string.fiches_tantiemes),
                    parts.joinToString("\n") { "${it.libelle} : ${FormatsDuSite.nombre(it.numerateur)} / ${FormatsDuSite.nombre(it.denominateur)}" },
                )
            }
            lot.explication?.takeIf { it.isNotBlank() }?.let { Sourd(it) }
        }
    }

    liens.plans?.voir?.let { voir ->
        blocDOnglet("vers-plan") {
            TexteQuiOuvre(
                stringResource(R.string.plan_voir_sur_le_plan), { voir(lot.id) }, stringResource(R.string.plan_voir_sur_le_plan), ReperesPlan.voir(lot.id),
            )
        }
    }
    plansDesLots(listOf(LotSitue(lot.id, FormatsDuSite.nomServi(lot.nomDuLot))), liens)

    val personnes = fiche.personnes.orEmpty()
    titreDeSection("personnes", R.string.fiches_personnes_liees, personnes.size)
    cartesDeSection("personnes", personnes, R.string.fiches_aucune_personne_liee) { personne ->
        CarteDeFiche {
            Column {
                PersonneNommee(personne, liens, coordonnees = true)
                personne.lienLibelle?.takeIf { it.isNotBlank() }?.let { Sourd(it) }
            }
            personne.autresLots.orEmpty().takeIf { it.isNotEmpty() }?.let {
                LigneFiche(stringResource(R.string.fiches_autres_lots), it.joinToString(", "))
            }
        }
    }

    sectionBaux(fiche.baux.orEmpty().map { it.enFiche() }, liens)
    titreDeSection("mandats", R.string.fiches_mandats_de_gestion, fiche.mandats.orEmpty().size)
    cartesDesMandats(fiche.mandats.orEmpty().map { it.enFiche() }, liens)
    sectionAcces(fiche.acces.orEmpty().map { it.enFiche() }, liens)
    sectionDossiers(fiche.affaires.orEmpty().map { it.enFiche() }, liens, avecLot = false)

    val documents = fiche.documents.orEmpty()
    titreDeSection("documents", R.string.fiches_documents, documents.size)
    cartesDeSection("documents", documents, R.string.fiches_aucun_document) { document ->
        CarteDeFiche {
            Text(document.titre, style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text)
            LigneFiche(stringResource(R.string.fiches_publie_le), FormatsDuSite.date(document.publieLe.toInstant()))
        }
    }

    finDeFiche(fiche.aVerifier.orEmpty(), liens)
}
