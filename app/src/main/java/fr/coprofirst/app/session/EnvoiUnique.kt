// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink

/**
 * Une requête qui ne part qu'UNE fois (#698) : son corps est dit à usage unique, ce qu'OkHttp respecte
 * partout où il renverrait seul — connexion coupée, 408, 421, 503 « tout de suite ». Le code du navigateur
 * présenté deux fois se lirait comme un rejeu, et le serveur fermerait la session neuve.
 */
internal object EnvoiUnique : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val requete = chain.request()
        val corps = requete.body ?: return chain.proceed(requete)
        return chain.proceed(requete.newBuilder().method(requete.method, UneFois(corps)).build())
    }

    private class UneFois(private val corps: RequestBody) : RequestBody() {
        override fun contentType(): MediaType? = corps.contentType()
        override fun contentLength(): Long = corps.contentLength()
        override fun isOneShot(): Boolean = true
        override fun writeTo(sink: BufferedSink) = corps.writeTo(sink)
    }
}
