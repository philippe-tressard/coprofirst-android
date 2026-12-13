// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest

/*
 * Les réponses du serveur simulé, écrites une fois pour les tests JVM du téléphone et de la
 * montre et pour les tests d'interface du téléphone (#532) : `tests-reseau-communs`, inscrit
 * aux sources de test par le build racine. `scripts/test_reponses_simulees.py` refuse une
 * réponse JSON construite ailleurs.
 */

/** Une réponse JSON : son code, son corps (`""` : aucun, pour un 204), puis ses en-têtes. */
fun reponseJson(code: Int, corps: String = "{}", vararg entetes: Pair<String, String>): MockResponse {
    val reponse = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(corps)
    entetes.forEach { (nom, valeur) -> reponse.addHeader(nom, valeur) }
    return reponse.build()
}

/** Met en file la prochaine réponse du serveur. */
fun MockWebServer.repondre(code: Int, corps: String = "{}", vararg entetes: Pair<String, String>) =
    enqueue(reponseJson(code, corps, *entetes))

/**
 * Le serveur simulé d'un menu, par route : `repondre(méthode, chemin, corps envoyé)` rend le
 * code et le corps JSON. `requete` : le chemin porte aussi sa requête (`?page=2`).
 */
fun repartiteur(requete: Boolean = false, repondre: (String, String, String) -> Pair<Int, String>) = object : Dispatcher() {
    override fun dispatch(request: RecordedRequest): MockResponse {
        val chemin = request.url.encodedPath + if (requete) request.url.encodedQuery?.let { "?$it" }.orEmpty() else ""
        val (code, corps) = repondre(request.method, chemin, request.body?.utf8().orEmpty())
        return reponseJson(code, corps)
    }
}
