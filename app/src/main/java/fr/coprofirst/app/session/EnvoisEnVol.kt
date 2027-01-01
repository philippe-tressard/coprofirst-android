// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Les envois partis et sans réponse (#823), toutes résidences confondues. Glissé dans le client HTTP de
 * chaque hôte : toute écriture y est comptée, sans qu'aucun écran n'ait à le faire ; une lecture (GET), jamais.
 * `Envoi` y ajoute ce qu'il fait avant sa requête (préparer une photo). Tant qu'il en reste, la résidence
 * garde sa disposition (`dispositionTenue`) : la fiche ou la liste qui envoie ne change pas de place.
 */
object EnvoisEnVol : Interceptor {
    private val compte = MutableStateFlow(0)

    /** Le nombre d'envois sans réponse ; 0 : aucun. */
    val nombre: StateFlow<Int> = compte.asStateFlow()

    fun parti() = compte.update { it + 1 }

    fun rendu() = compte.update { it - 1 }

    override fun intercept(chain: Interceptor.Chain): Response {
        val requete = chain.request()
        if (requete.method == "GET") return chain.proceed(requete)
        parti()
        try {
            return chain.proceed(requete)
        } finally {
            rendu()
        }
    }
}
