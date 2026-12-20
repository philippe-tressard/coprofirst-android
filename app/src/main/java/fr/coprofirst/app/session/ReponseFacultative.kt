// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.infrastructure.ApiResponse
import fr.coprofirst.api.infrastructure.ClientError
import fr.coprofirst.api.infrastructure.ClientException
import fr.coprofirst.api.infrastructure.ServerError
import fr.coprofirst.api.infrastructure.ServerException
import fr.coprofirst.api.infrastructure.Success

/**
 * Une réponse dont le contrat dit « l'objet, ou `null` » (`anyOf [Schéma, null]`) : la forme typée
 * du client généré la refuse (elle force le non-nul), la forme brute (`…WithHttpInfo`) se lit donc
 * ici, comme l'iOS. Un 200 qui porte `null`, ou un 404 : `null` — ce n'est pas une erreur. Toute
 * autre issue reprend le chemin du client (`ClientException`, `ServerException`), que
 * `SessionOuverte.appeler` traduit en `ErreurService` — un 401 y renouvelle la session.
 */
fun <T> ApiResponse<T?>.facultative(): T? = when (this) {
    is Success<*> -> @Suppress("UNCHECKED_CAST") (data as T?)
    is ClientError<*> -> if (statusCode == HTTP_INTROUVABLE) {
        null
    } else {
        throw ClientException("Client error : $statusCode", statusCode, this)
    }
    is ServerError<*> -> throw ServerException("Server error : $statusCode", statusCode, this)
    else -> throw UnsupportedOperationException("réponse $statusCode")
}

private const val HTTP_INTROUVABLE = 404
