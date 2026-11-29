// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.montre.audience

import fr.coprofirst.api.modeles.LotAudience
import fr.coprofirst.api.routes.TelemetryApi
import fr.coprofirst.app.session.ClientHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient

/**
 * Le lot de pages vues de la montre : `POST /telemetry/collect`, par le client GÉNÉRÉ et le
 * client HTTP commun (`ClientHttp.partage`), avec le jeton de montre en porteur
 * (coprofirst#3195 : la portée `montre` y rattache le lot au compte).
 *
 * Le contrat ne déclare pas encore de sécurité sur cette route (le cookie du site est
 * facultatif) : le client généré n'y pose pas `accessTokenProvider`. Le porteur se pose donc
 * par un intercepteur, sur un client DÉRIVÉ propre à cette instance — jamais sur le client
 * commun, ni `ApiClient.accessToken`, global (#264) — et vers l'hôte de la résidence seul.
 * Le jour où le contrat déclare `JetonAppareil` ici, `accessTokenProvider` le remplace.
 */
class TelemetrieParJeton(private val baseApi: String, jeton: String, commun: OkHttpClient = ClientHttp.partage) {
    private val client = commun.newBuilder().addInterceptor(porteur(baseApi.toHttpUrl().host, jeton)).build()

    suspend fun envoyer(lot: LotAudience): Unit = withContext(Dispatchers.IO) {
        TelemetryApi(baseApi, client).postTelemetryCollect(lot)
    }

    private companion object {
        /** `Authorization: Bearer <jeton>`, vers `hote` seulement. */
        fun porteur(hote: String, jeton: String) = Interceptor { chaine ->
            val requete = chaine.request()
            chaine.proceed(
                if (requete.url.host == hote) requete.newBuilder().header("Authorization", "Bearer $jeton").build() else requete,
            )
        }
    }
}
