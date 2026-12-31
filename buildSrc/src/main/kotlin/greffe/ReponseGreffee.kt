// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

/** Les réponses d'au-dessus d'une méthode, et le schéma neuf qu'elles citent. */
class ReponseGreffee(val reponses: Map<*, *>, val schema: String)

/**
 * La RÉPONSE d'une route du plancher, que l'installation plus récente rend sous un schéma NEUF (#812 : `GET /acces/mes-commandes`
 * rend `CommandeSuivie`, la `CommandeAccesRead` du plancher plus le suivi de la demande) : `REPONSES` de contrat/plancher.env,
 * écrit `/route:methode`. Le schéma neuf garde chaque champ du plancher, inchangé ; ses champs neufs peuvent être requis, et
 * l'app n'appelle donc la route que derrière une porte. Tout autre écart arrête le build. Éprouvé par `ReponseGreffeeTest`.
 */
fun reponseGreffee(cite: String, routes: Map<*, *>, routesHaut: Map<*, *>, schemas: Map<*, *>, schemasHaut: Map<*, *>): ReponseGreffee {
    val (chemin, methode) = coupee(cite)
    val basse = requireNotNull(reponses(routes, chemin, methode)) { "REPONSES : $cite absent du plancher — une route neuve va dans GREFFES" }
    val haute = requireNotNull(reponses(routesHaut, chemin, methode)) { "REPONSES : $cite absent de contrat/au-dessus/openapi.json" }
    require(!memeSchema(basse, haute)) { "greffe morte : la réponse de $cite est celle du plancher — le retirer de REPONSES" }
    val (cites, neufs) = schemasCites(basse).toSet() to schemasCites(haute).toSet()
    val avant = (cites - neufs).singleOrNull()
    val apres = (neufs - cites).singleOrNull()
    require(avant != null && apres != null && memeSchema(remplace(basse, avant, apres), haute)) { "REPONSES : la réponse de $cite change d'autre chose que de schéma" }
    require(apres !in schemas) { "REPONSES : $apres est au plancher, que la greffe ne réécrit pas" }
    val bas = (schemas[avant] as Map<*, *>) - "title"
    val haut = requireNotNull(schemasHaut[apres] as? Map<*, *>) { "schéma $apres absent de contrat/au-dessus/openapi.json" } - "title"
    val ajoutes = (proprietes(haut).keys - proprietes(bas).keys).map { it as String }
    require(memeSchemaHorsGreffes(bas, haut, ajoutes)) { "REPONSES : $apres n'est pas $avant plus des champs" }
    return ReponseGreffee(haute, apres)
}

private fun reponses(routes: Map<*, *>, chemin: String, methode: String) =
    ((routes[chemin] as? Map<*, *>)?.get(methode) as? Map<*, *>)?.get("responses") as? Map<*, *>

/** Les schémas qu'un nœud du contrat cite, à toute profondeur. */
fun schemasCites(noeud: Any?): List<String> = when (noeud) {
    is Map<*, *> -> noeud.entries.flatMap { (cle, valeur) -> if (cle == REF && valeur is String) listOf(valeur.removePrefix(SCHEMAS)) else schemasCites(valeur) }
    is List<*> -> noeud.flatMap { schemasCites(it) }
    else -> emptyList()
}
