// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.FicheSansCompte
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.texte.ReplisServis

/**
 * La fiche d'une personne SANS compte (`FicheSansCompte.svelte`, coprofirst#3972, #674) : ce que ses baux et le fichier des
 * lots en disent. Les sections de la fiche d'une personne, moins celles qui n'existent que par un compte (mandats et
 * délégations, dossiers, participation, compte).
 */
internal fun LazyListScope.ficheSansCompte(fiche: FicheSansCompte, liens: LiensDeFiche) {
    enteteDeFiche(fiche.nomAffiche, null, fiche.aVerifier.orEmpty().size) { PastilleSansCompte() }

    titreDeSection("identite", R.string.fiches_identite)
    blocDOnglet("identite") { Identite(fiche, liens) }

    sectionLots(fiche.lots.orEmpty().map { it.enFiche() }, liens)
    sectionBaux(fiche.baux.orEmpty().map { it.enFiche() }, liens)
    sectionAcces(fiche.acces.orEmpty().map { it.enFiche() }, liens)

    finDeFiche(fiche.aVerifier.orEmpty(), liens)
}

/**
 * Qui elle est : TOUTES ses coordonnées, celles de deux homonymes comprises, d'où on la connaît, et les comptes qui portent
 * son nom — nommés sans dire que c'est la même personne. L'avertissement se lit dans les mots du serveur.
 */
@Composable
private fun Identite(fiche: FicheSansCompte, liens: LiensDeFiche) = CarteDeFiche {
    fiche.liensLibelles.orEmpty().takeIf { it.isNotEmpty() }?.let { LigneFiche(stringResource(R.string.fiches_lien), it.joinToString(", ")) }
    fiche.courriels.orEmpty().forEach { Coordonnees(it, emptyList()) }
    Coordonnees(null, fiche.telephones.orEmpty())
    val sources = fiche.sources.orEmpty().map { sourceLue(it) }
    if (sources.isNotEmpty()) LigneFiche(stringResource(R.string.fiches_connu_par), sources.joinToString("\n"))
    fiche.comptesDuMemeNom.orEmpty().takeIf { it.isNotEmpty() }?.let {
        LigneFiche(stringResource(R.string.fiches_compte_du_meme_nom)) { PersonnesNommees(it, liens) }
    }
    fiche.avertissement?.takeIf { it.isNotBlank() }?.let { LigneFiche(stringResource(R.string.fiches_a_savoir), it) }
}

/** D'où on la connaît, lu au code ; un code inconnu se dit. */
@Composable
private fun sourceLue(source: String): String = when (source) {
    "bail" -> stringResource(R.string.fiches_source_bail)
    "fichier" -> stringResource(R.string.fiches_source_fichier)
    else -> ReplisServis.VALEUR
}
