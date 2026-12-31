// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

/** La méthode qui prend le paramètre, et le paramètre d'au-dessus. */
class ParametreGreffe(val methode: String, val parametre: Map<*, *>)

/**
 * Un PARAMÈTRE de requête facultatif qu'une route du plancher prend au-dessus (#772 : `GET /auth/demande-suppression` et
 * `effacement_immediat`) : `PARAMETRES` de contrat/plancher.env, écrit `/route?parametre`. Ni `GREFFES` (la route est au
 * plancher), ni `CHAMPS` (ce n'est pas un schéma), ni `CORPS` ne le disent. Le reste de la route se juge : la greffe n'y
 * AJOUTE que ce paramètre, et ceux que `declares` nomme pour la même route (#831 : `prenom`, puis `user_id`). Éprouvé par `ParametreGreffeTest` (client-api).
 */
fun parametreGreffe(cite: String, routes: Map<*, *>, routesHaut: Map<*, *>, declares: List<String> = listOf(cite)): ParametreGreffe {
    require(cite.count { it == '?' } == 1) { "PARAMETRES : « $cite » ne s'écrit pas /route?parametre" }
    val (chemin, nom) = cite.split('?')
    val basse = requireNotNull(routes[chemin] as? Map<*, *>) { "PARAMETRES : $chemin absent du plancher — une route neuve va dans GREFFES" }
    val haute = requireNotNull(routesHaut[chemin] as? Map<*, *>) { "PARAMETRES : $chemin absent de contrat/au-dessus/openapi.json" }
    val methode = requireNotNull(haute.keys.filter { nom in noms(haute, it) }.singleOrNull() as? String) {
        "PARAMETRES : $cite absent de contrat/au-dessus/openapi.json, ou pris par plusieurs méthodes"
    }
    require(methode in basse) { "PARAMETRES : $methode $chemin absent du plancher" }
    require(nom !in noms(basse, methode)) { "greffe morte : $cite est au plancher — le retirer de PARAMETRES" }
    val neuf = parametres(haute, methode).first { it["name"] == nom }
    require(neuf["in"] == "query" && neuf["required"] != true) { "PARAMETRES : $cite n'est pas un paramètre de requête facultatif" }
    val ajoutes = declares.filter { it.substringBefore('?') == chemin }.map { it.substringAfter('?') }
    require(memeSchema(parametres(basse, methode), parametres(haute, methode).filterNot { it["name"] in ajoutes })) { "PARAMETRES : $chemin change d'autres paramètres" }
    return ParametreGreffe(methode, neuf)
}

/** Les paramètres d'une méthode de la route. */
fun parametres(route: Map<*, *>, methode: Any?): List<Map<*, *>> =
    ((route[methode] as? Map<*, *>)?.get("parameters") as? List<*>).orEmpty().map { it as Map<*, *> }

private fun noms(route: Map<*, *>, methode: Any?) = parametres(route, methode).map { it["name"] }
