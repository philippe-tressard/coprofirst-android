// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/**
 * Les envois partis et sans réponse (#823), toutes résidences confondues. Glissé dans le client HTTP de
 * chaque hôte : toute écriture y est comptée, sans qu'aucun écran n'ait à le faire ; une lecture (GET), jamais,
 * ni ce que l'app envoie d'elle-même (`EnvoisAutomatiques`, la seule liste).
 * `Envoi` y ajoute ce qu'il fait avant sa requête (préparer une photo). Tant qu'il en reste, la résidence
 * garde sa disposition (`dispositionTenue`) : la fiche ou la liste qui envoie ne change pas de place.
 */
object EnvoisEnVol : Interceptor {
    private val partis = MutableStateFlow(0)

    /** Le nombre d'envois sans réponse ; 0 : aucun. */
    val nombre: StateFlow<Int> = partis.asStateFlow()

    fun parti() = partis.update { it + 1 }

    fun rendu() = partis.update { it - 1 }

    /** Cette requête est le geste de quelqu'un, dont l'issue se lit. */
    fun compte(requete: Request): Boolean = requete.method != "GET" && requete !in EnvoisAutomatiques

    /** `faire`, compté d'un bout à l'autre si c'est l'affaire d'un envoi. */
    suspend fun <R> pendant(envoi: Boolean, faire: suspend () -> R): R {
        if (!envoi) return faire()
        parti()
        try {
            return faire()
        } finally {
            rendu()
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val requete = chain.request()
        if (!compte(requete)) return chain.proceed(requete)
        parti()
        try {
            return chain.proceed(requete)
        } finally {
            rendu()
        }
    }
}
