// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

private val METHODES = setOf("get", "post", "put", "patch", "delete")

/**
 * Une MÉTHODE qu'une route du plancher gagne au-dessus (#798 : `DELETE /uploads/avatar`, dont le plancher n'a que le POST) :
 * `METHODES` de contrat/plancher.env, écrit `/route:methode`. `GREFFES` prend une route entière, et la refuse au plancher.
 * Les méthodes que le plancher porte déjà ne bougent pas. Rend l'opération d'au-dessus. Éprouvé par `MethodeGreffeeTest` (client-api).
 */
fun methodeGreffee(cite: String, routes: Map<*, *>, routesHaut: Map<*, *>): Map<*, *> {
    val (chemin, methode) = coupee(cite)
    val basse = requireNotNull(routes[chemin] as? Map<*, *>) { "METHODES : $chemin absent du plancher — une route neuve va dans GREFFES" }
    require(methode !in basse) { "greffe morte : $cite est au plancher — le retirer de METHODES" }
    return requireNotNull((routesHaut[chemin] as? Map<*, *>)?.get(methode) as? Map<*, *>) { "METHODES : $cite absent de contrat/au-dessus/openapi.json" }
}

/** `/route:methode` → la route et la méthode. */
fun coupee(cite: String): Pair<String, String> {
    val methode = cite.substringAfterLast(':', "")
    require(methode in METHODES) { "METHODES : « $cite » ne s'écrit pas /route:methode" }
    return cite.substringBeforeLast(':') to methode
}
