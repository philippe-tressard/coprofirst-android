// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface

/**
 * « Langue » (#470, #479) — 🌐 Automatique, 🇫🇷 Français ou 🇬🇧 English, entre la saisie d'une
 * affaire et le thème, comme l'iOS (`SectionLangue`) et le Profil du site (`ChoixLangue.svelte`).
 *
 * Le choix vit sur le COMPTE ([ChoixDuCompte], `langue` de PATCH /auth/me) : il suit
 * l'utilisateur sur tous ses appareils, et le serveur rend ses messages dans cette langue.
 * « Automatique » n'enregistre AUCUNE langue (`langue: ""`, coprofirst#3301) : l'appareil
 * décide (`LangueAppliquee`), et c'est l'état de qui n'a jamais rien choisi — ce qui est
 * coché est le choix servi s'il est une langue parlée, sinon « Automatique ». Enregistré, le
 * compte se relit (`relireDroits`) et la racine applique la langue (`LangueDuCompte`) : l'app se
 * redessine, un geste rare, sans animation. Les noms des langues s'écrivent dans leur langue
 * (« English » se lit de qui ne lit pas « Anglais ») : ils ne se traduisent pas ; « Automatique »
 * se dit dans la langue de l'écran. Le drapeau et le globe décorent (Philippe, 10/12/2026) : le
 * lecteur d'écran ne lit que le nom. Une langue par ligne (`enLignes`) : trois libellés et leurs
 * drapeaux ne tiennent pas côte à côte sur un téléphone. Divergence déclarée, définitive : les
 * pastilles de l'iOS réduisent leur texte pour tenir, celles de Material le coupent.
 */
@Composable
fun SectionLangue(compte: UserRead, service: ServiceProfil, relireDroits: suspend () -> Unit = {}, modifie: (UserRead) -> Unit) {
    val coche = LangueAppliquee.choixParle(compte.langue) ?: AUTOMATIQUE
    val note = stringResource(R.string.profil_langue_note)
    val actuelle = stringResource(if (LangueDeLInterface.anglais) R.string.langue_anglais else R.string.langue_francais)
    ChoixDuCompte(
        titre = stringResource(R.string.profil_langue),
        note = if (coche == AUTOMATIQUE) note + "\n" + stringResource(R.string.profil_langue_automatique_note, actuelle) else note,
        repere = ReperesLangue.CHOIX,
        options = listOf(
            OptionDuCompte(AUTOMATIQUE, stringResource(R.string.profil_langue_automatique), signe = "🌐"),
            OptionDuCompte(LangueDeLInterface.FRANCAIS, stringResource(R.string.langue_francais), signe = "🇫🇷"),
            OptionDuCompte(LangueDeLInterface.ANGLAIS, stringResource(R.string.langue_anglais), signe = "🇬🇧"),
        ),
        coche = coche,
        choisir = { code -> modifie(compte.copy(langue = code.takeUnless { it == AUTOMATIQUE })) },
        annuler = { modifie(compte) },
        envoyer = { service.choisirLangue(if (it == AUTOMATIQUE) "" else it) },
        apres = relireDroits,
        enLignes = true,
    )
}

/** Le code de la pastille « Automatique », comme le site (`AUTOMATIQUE`) : le compte n'enregistre rien. */
private const val AUTOMATIQUE = "auto"

/** Les repères des tests d'interface : ceux de l'iOS (`profil.langue`), « auto » pour Automatique. */
object ReperesLangue {
    const val CHOIX = "profil.langue"
    fun option(code: String) = "$CHOIX.$code"
}
