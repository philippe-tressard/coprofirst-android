// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.LangueDeLInterface

/**
 * « Langue », Français ou English (#470) — entre la saisie d'une affaire et le thème, comme
 * l'iOS (`SectionLangue`) et le Profil du site (`ChoixLangue.svelte`).
 *
 * Le choix vit sur le COMPTE ([ChoixDuCompte], `langue` de PATCH /auth/me) : il suit
 * l'utilisateur sur tous ses appareils, et le serveur rend ses messages dans cette langue. Ce
 * qui est coché est le choix servi, sinon la langue appliquée — celle de l'appareil tant que le
 * compte n'a rien choisi. Enregistré, le compte se relit (`relireDroits`) et la racine applique
 * la langue (`LangueDuCompte`) : l'app se redessine, un geste rare, sans animation. Les noms
 * des langues s'écrivent dans leur langue (« English » se lit de qui ne lit pas « Anglais ») :
 * ils ne se traduisent pas.
 */
@Composable
fun SectionLangue(compte: UserRead, service: ServiceProfil, relireDroits: suspend () -> Unit = {}, modifie: (UserRead) -> Unit) {
    ChoixDuCompte(
        titre = stringResource(R.string.profil_langue),
        note = stringResource(R.string.profil_langue_note),
        repere = ReperesLangue.CHOIX,
        options = listOf(
            OptionDuCompte(LangueDeLInterface.FRANCAIS, stringResource(R.string.langue_francais)),
            OptionDuCompte(LangueDeLInterface.ANGLAIS, stringResource(R.string.langue_anglais)),
        ),
        coche = compte.langue?.takeIf { it.isNotBlank() } ?: LangueDeLInterface.langue,
        choisir = { modifie(compte.copy(langue = it)) },
        annuler = { modifie(compte) },
        envoyer = service::choisirLangue,
        apres = relireDroits,
    )
}

/** Les repères des tests d'interface : ceux de l'iOS (`profil.langue`). */
object ReperesLangue {
    const val CHOIX = "profil.langue"
    fun option(code: String) = "$CHOIX.$code"
}
