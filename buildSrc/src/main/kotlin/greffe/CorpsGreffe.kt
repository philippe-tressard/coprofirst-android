// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

/** La méthode dont le corps change, le corps d'au-dessus et le schéma neuf qu'il cite. */
class CorpsGreffe(val methode: String, val corps: Map<*, *>, val schema: String)

/**
 * Le CORPS d'une route du plancher, que l'installation plus récente reçoit sous un schéma NEUF (#758 : `ajouter-role` prend
 * `RoleDonne`, le `RoleAction` du plancher plus un mot de passe facultatif) : `CORPS` de contrat/plancher.env. Ni `GREFFES`
 * (la route est au plancher) ni `CHAMPS` (le schéma n'y est pas) ne le disent. Tout écart de plus arrête le build : l'app
 * enverrait à une installation plus ancienne un corps qu'elle refuse. Éprouvé par `MemeSchemaTest` (client-api).
 */
fun corpsGreffe(chemin: String, basse: Map<*, *>?, haute: Map<*, *>?, schemas: Map<*, *>, schemasHaut: Map<*, *>): CorpsGreffe {
    requireNotNull(basse) { "CORPS : $chemin absent du plancher — une route neuve va dans GREFFES" }
    requireNotNull(haute) { "CORPS : $chemin absent de contrat/au-dessus/openapi.json" }
    val changees = basse.keys.filter { corps(basse, it) != null && corps(basse, it) != corps(haute, it) }.map { it as String }
    require(changees.isNotEmpty()) { "greffe morte : le corps de $chemin est celui du plancher — le retirer de CORPS" }
    val methode = requireNotNull(changees.singleOrNull()) { "CORPS : plusieurs corps changent à $chemin ($changees)" }
    val bas = corps(basse, methode)!!
    val haut = requireNotNull(corps(haute, methode)) { "CORPS : $chemin n'a plus de corps au-dessus du plancher" }
    val (avant, apres) = nomDuSchema(chemin, bas) to nomDuSchema(chemin, haut)
    require(avant != apres && remplace(bas, avant, apres) == haut) { "CORPS : le corps de $chemin change d'autre chose que de schéma" }
    require(apres !in schemas) { "CORPS : $apres est au plancher, que la greffe ne réécrit pas" }
    val schemaBas = (schemas[avant] as Map<*, *>) - "title"
    val schemaHaut = (schemasHaut[apres] as? Map<*, *> ?: error("schéma $apres absent de contrat/au-dessus/openapi.json")) - "title"
    val ajoutes = (proprietes(schemaHaut).keys - proprietes(schemaBas).keys).map { it as String }
    require(ajoutes.none { it in (schemaHaut["required"] as? List<*>).orEmpty() }) {
        "CORPS : $apres exige $ajoutes, qu'une installation plus ancienne ne connaît pas"
    }
    require(memeSchemaHorsGreffes(schemaBas, schemaHaut, ajoutes)) { "CORPS : $apres n'est pas $avant plus des champs facultatifs" }
    return CorpsGreffe(methode, haut, apres)
}

private fun corps(route: Map<*, *>, methode: Any?): Map<*, *>? = (route[methode] as? Map<*, *>)?.get("requestBody") as? Map<*, *>

internal const val REF = "\$ref"
internal const val SCHEMAS = "#/components/schemas/"

private fun nomDuSchema(chemin: String, corps: Map<*, *>): String {
    val contenu = corps["content"] as? Map<*, *>
    val cite = ((contenu?.values?.singleOrNull() as? Map<*, *>)?.get("schema") as? Map<*, *>)?.get(REF) as? String
    return requireNotNull(cite) { "CORPS : le corps de $chemin ne cite pas un schéma" }.removePrefix(SCHEMAS)
}

internal fun remplace(noeud: Any?, avant: String, apres: String): Any? = when (noeud) {
    is Map<*, *> -> noeud.mapValues { (cle, valeur) -> if (cle == REF && valeur == SCHEMAS + avant) SCHEMAS + apres else remplace(valeur, avant, apres) }
    is List<*> -> noeud.map { remplace(it, avant, apres) }
    else -> noeud
}
