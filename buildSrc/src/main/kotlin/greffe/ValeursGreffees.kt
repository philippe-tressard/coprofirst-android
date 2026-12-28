// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

/**
 * Les VALEURS qu'une énumération du plancher gagne au-dessus (#779 : `StatutTicket.a_confirmer`) : `VALEURS` de
 * contrat/plancher.env, écrit `Schéma.valeur`. Sans elles, le client généré LIT la valeur neuve (`UNKNOWN_DEFAULT_OPEN_API`)
 * mais ne sait pas l'ENVOYER ; `CHAMPS` n'ajoute que des champs. Tout autre écart est refusé, une autre valeur neuve
 * comprise : elle se nomme ou elle arrête le build. Rend le schéma du plancher, ses valeurs neuves à la suite.
 * Éprouvé par `ValeursGreffeesTest` (client-api).
 */
fun valeursGreffees(nom: String, neuves: List<String>, schemas: Map<*, *>, schemasHaut: Map<*, *>): Map<*, *> {
    val bas = requireNotNull(schemas[nom] as? Map<*, *>) { "VALEURS : schéma $nom absent du plancher" }
    val haute = requireNotNull(schemasHaut[nom] as? Map<*, *>) { "VALEURS : schéma $nom absent de contrat/au-dessus/openapi.json" }
    val valeurs = requireNotNull(bas["enum"] as? List<*>) { "VALEURS : $nom n'est pas une énumération" }
    val hautes = (haute["enum"] as? List<*>).orEmpty()
    neuves.forEach { valeur ->
        require(valeur !in valeurs) { "greffe morte : $nom.$valeur est au plancher — le retirer de VALEURS" }
        require(valeur in hautes) { "VALEURS : $nom.$valeur absent de contrat/au-dessus/openapi.json" }
    }
    require(memeSchema(bas - "enum", haute - "enum") && hautes.toSet() == (valeurs + neuves).toSet()) {
        "énumération $nom changée au-dessus du plancher hors de VALEURS : la greffe ne réécrit pas le plancher"
    }
    return bas + ("enum" to valeurs + neuves)
}
