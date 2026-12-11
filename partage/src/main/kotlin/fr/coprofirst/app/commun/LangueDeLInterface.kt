// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import java.util.Locale

/**
 * La langue de l'INTERFACE (#470) : celle des textes de l'app, que l'app pose une fois
 * connue — jamais celle de l'appareil, qui peut en différer. Le français reste la langue par
 * défaut ; l'anglais suit l'usage britannique du site (`LOCALES` de `front/src/lib/i18n` :
 * `en-GB`) et du serveur (`dates_fr`, coprofirst#3297).
 *
 * La lisent ce qui n'a pas de contexte Android pour lire une ressource : les formats
 * (`FormatsDuSite`) et les rares textes que du code de données compose (`selon`). Tout texte
 * d'un écran est une ressource (`values/`, `values-en/`), jamais une paire écrite ici.
 *
 * Un état du processus, comme `Locale.getDefault()` qu'il remplace pour ces lecteurs : un
 * seul écrivain (l'app, au lancement de chaque activité), des lecteurs partout.
 */
object LangueDeLInterface {
    const val FRANCAIS = "fr"
    const val ANGLAIS = "en"

    /** Les langues que l'app parle, la langue par défaut d'abord. */
    val LANGUES: List<String> = listOf(FRANCAIS, ANGLAIS)

    /** `fr` ou `en` ; toute autre valeur vaut le français, la langue par défaut. */
    @Volatile
    var langue: String = FRANCAIS
        set(valeur) {
            field = if (valeur == ANGLAIS) ANGLAIS else FRANCAIS
        }

    val anglais: Boolean get() = langue == ANGLAIS

    val locale: Locale get() = if (anglais) Locale.UK else Locale.FRANCE

    /** Le texte de la langue de l'interface, pour du code qui n'a pas de ressources à lire. */
    fun selon(francais: String, anglais: String): String = if (this.anglais) anglais else francais
}
