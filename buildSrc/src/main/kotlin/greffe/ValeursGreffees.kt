// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

/**
 * Les VALEURS qu'une énumération du plancher gagne au-dessus (#779 : `StatutTicket.a_confirmer`) : `VALEURS` de
 * contrat/plancher.env, écrit `Schéma.valeur`. Sans elles, le client généré LIT la valeur neuve (`UNKNOWN_DEFAULT_OPEN_API`)
 * mais ne sait pas l'ENVOYER ; `CHAMPS` n'ajoute que des champs. Tout autre écart est refusé, une autre valeur neuve
 * comprise : elle se nomme ou elle arrête le build. Rend le schéma du plancher, ses valeurs neuves à la suite.
 * L'énumération écrite DANS un champ (#803 : `ObjetCree.nature.consommable`) se greffe de même, [cible] valant `Schéma.champ` ;
 * le reste du schéma se juge ensuite, avec ses `CHAMPS`. Éprouvé par `ValeursGreffeesTest` (client-api).
 */
fun valeursGreffees(cible: String, neuves: List<String>, schemas: Map<*, *>, schemasHaut: Map<*, *>): Map<*, *> {
    val nom = cible.substringBefore('.')
    val champ = cible.substringAfter('.', "").ifEmpty { null }
    val bas = requireNotNull(schemas[nom] as? Map<*, *>) { "VALEURS : schéma $nom absent du plancher" }
    val haute = requireNotNull(schemasHaut[nom] as? Map<*, *>) { "VALEURS : schéma $nom absent de contrat/au-dessus/openapi.json" }
    if (champ == null) return enumerationGreffee(cible, neuves, bas, haute)
    val basse = requireNotNull(proprietes(bas)[champ] as? Map<*, *>) { "VALEURS : $cible absent du plancher" }
    val servie = requireNotNull(proprietes(haute)[champ] as? Map<*, *>) { "VALEURS : $cible absent de contrat/au-dessus/openapi.json" }
    return bas + ("properties" to proprietes(bas) + (champ to enumerationGreffee(cible, neuves, basse, servie)))
}

/**
 * La même greffe, pour l'énumération d'un paramètre de requête (#803 : `/materiel/etiquettes.pdf?nature.consommable`), [cible]
 * valant `/route?parametre` ; il peut être nul : l'énumération est alors dans son `anyOf`. Rend la méthode et tous ses paramètres.
 */
fun valeursDuParametre(cible: String, neuves: List<String>, routes: Map<*, *>, routesHaut: Map<*, *>): Pair<String, List<Map<*, *>>> {
    val (chemin, nom) = cible.split('?')
    val basse = requireNotNull(routes[chemin] as? Map<*, *>) { "VALEURS : $chemin absent du plancher" }
    val haute = requireNotNull(routesHaut[chemin] as? Map<*, *>) { "VALEURS : $chemin absent de contrat/au-dessus/openapi.json" }
    val methode = requireNotNull(basse.keys.filter { m -> parametres(basse, m).any { it["name"] == nom } }.singleOrNull() as? String) {
        "VALEURS : $cible absent du plancher, ou pris par plusieurs méthodes"
    }
    val servis = parametres(haute, methode)
    val servi = requireNotNull(servis.singleOrNull { it["name"] == nom }) { "VALEURS : $cible absent de contrat/au-dessus/openapi.json" }
    val greffes = parametres(basse, methode).map { parametre ->
        if (parametre["name"] != nom) return@map parametre
        val bas = parametre["schema"] as Map<*, *>
        val enumeration = enumerationGreffee(cible, neuves, enumeree(bas), enumeree(servi["schema"] as Map<*, *>))
        parametre + ("schema" to if ("enum" in bas) enumeration else bas + ("anyOf" to choix(bas).map { if ("enum" in it) enumeration else it }))
    }
    require(memeSchema(greffes, servis)) { "VALEURS : $chemin change d'autres paramètres" }
    return methode to greffes
}

private fun choix(schema: Map<*, *>): List<Map<*, *>> = (schema["anyOf"] as? List<*>).orEmpty().map { it as Map<*, *> }

private fun enumeree(schema: Map<*, *>): Map<*, *> = choix(schema).singleOrNull { "enum" in it } ?: schema

private fun enumerationGreffee(cible: String, neuves: List<String>, bas: Map<*, *>, haute: Map<*, *>): Map<*, *> {
    val valeurs = requireNotNull(bas["enum"] as? List<*>) { "VALEURS : $cible n'est pas une énumération" }
    val hautes = (haute["enum"] as? List<*>).orEmpty()
    neuves.forEach { valeur ->
        require(valeur !in valeurs) { "greffe morte : $cible.$valeur est au plancher — le retirer de VALEURS" }
        require(valeur in hautes) { "VALEURS : $cible.$valeur absent de contrat/au-dessus/openapi.json" }
    }
    require(memeSchema(bas - "enum", haute - "enum") && hautes.toSet() == (valeurs + neuves).toSet()) {
        "énumération $cible changée au-dessus du plancher hors de VALEURS : la greffe ne réécrit pas le plancher"
    }
    return bas + ("enum" to valeurs + neuves)
}
