// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R

/**
 * QUI A LA MAIN sur un dossier (#714, coprofirst#4056 : `MainGouttiere.svelte` et la dernière ligne de
 * `PastillesAffaire.svelte`) : un mot court (« CS », « Syndic », « Prestataire », ou l'état final) dans la
 * gouttière de la carte, et le nom des prestataires sur la dernière ligne, à la place de l'état.
 *
 * Le mot et les noms sont SERVIS (`a_la_main`, `prestataires_en_main`, contrat 4.17.0), jamais composés
 * ici. Une installation plus ancienne ne sert pas le mot : pas de `MainDuDossier` (`servie` rend `null`),
 * la carte garde l'état d'aujourd'hui.
 */
data class MainDuDossier(
    /** Le mot servi ; vide pour une actualité sans suivi, qui n'est chez personne : rien n'est rendu. */
    val mot: String,
    /** Le code de l'état montré : il ne choisit que la teinte. */
    val etat: String,
    /** « Otis, Schindler » quand le dossier est chez eux ; vide sinon. */
    val prestataires: String = "",
    /** Absorbé par un autre dossier : l'état reçu est celui de sa principale, il ne se dit pas. */
    val fusionnee: Boolean = false,
) {
    /** Les noms à montrer sur la dernière ligne ; `null` s'il n'y en a pas. */
    val noms: String? get() = prestataires.takeIf { it.isNotBlank() && !fusionnee }

    companion object {
        /**
         * `suivi` : l'état d'une actualité suivie (`suivi_actualite`), que le serveur ne pose sur aucun
         * autre dossier ; il prime sur `statut`, qui reste alors « publié » (`etatAffiche` du site).
         */
        fun servie(mot: String?, prestataires: String?, statut: String, suivi: String?, fusionnee: Boolean): MainDuDossier? =
            mot?.let { MainDuDossier(it, suivi ?: statut, prestataires.orEmpty(), fusionnee) }
    }
}

/** La capsule de la gouttière, au bout de sa ligne ; rien pour un dossier qui n'est chez personne. */
@Composable
fun PastilleMain(main: MainDuDossier?) {
    if (main == null || main.mot.isBlank()) return
    if (main.fusionnee) PastilleStatut("", stringResource(R.string.affaires_fusionnee), compacte = true)
    else PastilleStatut(main.etat, main.mot, compacte = true)
}

/** Le nom de qui l'a en main, dans la teinte de l'état ; rien s'il n'est chez aucun prestataire. */
@Composable
fun PastillePrestataires(main: MainDuDossier?) {
    val noms = main?.noms ?: return
    PastilleTeinte(noms, StatutsAffaire.pastilles[main.etat] ?: "badge-gray")
}

/** Ce que le lecteur d'écran en dit dans la phrase de la carte : « Statut : Prestataire », puis les noms. */
@Composable
fun mainEnClair(main: MainDuDossier): List<String> {
    if (main.mot.isBlank()) return emptyList()
    val mot = if (main.fusionnee) stringResource(R.string.affaires_fusionnee) else main.mot
    return listOfNotNull(stringResource(R.string.affaires_statut_vocal, mot), main.noms)
}
