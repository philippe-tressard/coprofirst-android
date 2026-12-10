// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.R

/**
 * « Saisie d'une affaire », Essentielle ou Complète (#47), entre la sécurité et la langue,
 * comme l'iOS (`SectionSaisieAffaire`) et le Profil du site (`ChoixSaisieAffaire.svelte`).
 *
 * Le choix vit sur le COMPTE ([ChoixDuCompte]), au contraire du thème. Ce qui est coché est ce
 * que le serveur sert (`saisie_affaire_effective`), jamais un défaut déduit ici ; les options
 * sont générées (`TablesProfil.optionsSaisie`).
 */
@Composable
fun SectionSaisieAffaire(compte: UserRead, service: ServiceProfil, relireDroits: suspend () -> Unit = {}, modifie: (UserRead) -> Unit) {
    val servi = compte.saisieAffaireEffective ?: return
    val options = TablesProfil.optionsSaisie
    val detail = options.firstOrNull { it.code == servi }?.detail
    ChoixDuCompte(
        titre = stringResource(R.string.profil_saisie),
        note = detail?.let { stringResource(R.string.profil_saisie_note, it) },
        repere = ReperesSaisie.CHOIX,
        options = options.map { OptionDuCompte(it.code, it.libelle, "${it.libelle} : ${it.detail}") },
        coche = servi,
        choisir = { modifie(compte.copy(saisieAffaire = it, saisieAffaireEffective = it)) },
        annuler = { modifie(compte) },
        envoyer = service::choisirSaisie,
        // « Nouvelle affaire » et « Modifier » suivent la saisie du compte (#178).
        apres = relireDroits,
    )
}

/** Les repères des tests d'interface : ceux de l'iOS (`profil.saisie`). */
object ReperesSaisie {
    const val CHOIX = "profil.saisie"
    fun option(code: String) = "profil.saisie.$code"
}
