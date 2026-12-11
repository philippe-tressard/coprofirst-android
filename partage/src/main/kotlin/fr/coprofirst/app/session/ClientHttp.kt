// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.app.commun.LangueDeLInterface
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Le client HTTP de l'app, en un seul endroit : c'est ici que se règle ce qui protège
 * chaque échange, et aucun écran n'en fabrique un autre.
 *
 * - Aucune redirection suivie : une installation sert son API à son adresse ; suivre
 *   une redirection mènerait le client vers un hôte que l'utilisateur n'a pas donné
 *   (et, pour `followSslRedirects`, de HTTPS vers HTTP).
 * - Le clair est refusé par le manifeste (`usesCleartextTraffic`).
 * - Chaque requête dit la langue de l'interface (`Accept-Language`, #479) : le serveur rend
 *   ses refus dans la langue du compte, sinon dans celle de l'appareil (coprofirst#3301), et
 *   OkHttp n'en envoie aucune (l'URLSession de l'iOS, si). C'est la langue APPLIQUÉE
 *   ([LangueDeLInterface], lue à chaque requête), pas la liste des langues du système, qu'un
 *   module sans Android (`:partage`) ne lit pas : les deux coïncident pour qui n'a rien
 *   choisi, et avant la connexion les refus suivent l'écran.
 */
object ClientHttp {
    val partage: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chaine ->
                val langue = LangueDeLInterface.locale.toLanguageTag()
                chaine.proceed(chaine.request().newBuilder().header("Accept-Language", langue).build())
            }
            .build()
    }
}
