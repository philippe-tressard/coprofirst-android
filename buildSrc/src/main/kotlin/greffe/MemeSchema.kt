// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

/**
 * Le même schéma, au plancher et au-dessus ? La greffe (`client-api/build.gradle.kts`) n'AJOUTE au plancher que les champs de
 * `CHAMPS` : tout autre écart arrête le build. Éprouvé par `MemeSchemaTest` (client-api), qui rougit si la règle s'élargit.
 *
 * Une description n'est pas un type : le client n'en fait qu'un commentaire (#593 : celle de
 * `AccesAdminOut.perimetre_libelle` raccourcie en v3.153.4). Elle s'écarte du jugement. `readOnly` de même
 * (#664 : `BailOut.locataire_nom_affiche` l'a perdu en v4.25.0) : le champ se lit pareil dans une réponse. L'ordre
 * des champs requis n'en est pas un non plus (#676 : `ObjetOut` les sert dans un autre ordre, contrat 4.5.0) : un ENSEMBLE. Les valeurs d'une énumération
 * aussi (#779) : la neuve se sert au milieu, la greffe la pose à la suite.
 */
fun memeSchema(bas: Any?, haute: Any?): Boolean = sansAnnotations(bas) == sansAnnotations(haute)

/**
 * Le même schéma hors des champs `greffes`, que `haute` porte en plus ? La valeur par défaut d'un champ du plancher ne compte
 * pas (#757 : `UserRead.opt_out_telemetrie`, faux puis vrai en v4.60.0) : le serveur sert toujours le champ, et le plancher
 * garde la sienne. Les bornes d'un nombre non plus (#812 : `CommandeAccesCreate.quantite`, de 1 à 5 en v4.82.0) : le client généré
 * n'en a pas, et le serveur dit son refus ; celles d'un nombre qui peut être nul sont dans son `anyOf` (#803 : `ObjetModifie.quantite`). Elles seules : son type, sa présence et son caractère requis se jugent.
 */
fun memeSchemaHorsGreffes(bas: Map<*, *>, haute: Map<*, *>, greffes: Collection<String>): Boolean {
    val requis = (haute["required"] as? List<*>).orEmpty()
    val sansGreffes = haute.toMutableMap().apply {
        put("properties", proprietes(haute).filterKeys { it !in greffes })
        if (requis.any { it in greffes }) put("required", requis.filter { it !in greffes })
    }
    return memeSchema(sansReglages(bas), sansReglages(sansGreffes))
}

internal fun proprietes(schema: Map<*, *>): Map<*, *> = schema["properties"] as Map<*, *>

private val REGLAGES = setOf("default", "minimum", "maximum")

private fun sansReglages(schema: Map<*, *>): Map<*, *> =
    schema + ("properties" to proprietes(schema).mapValues { (_, propriete) -> sansReglage(propriete as Map<*, *>) })

private fun sansReglage(propriete: Map<*, *>): Map<*, *> =
    propriete.filterKeys { it !in REGLAGES }.mapValues { (cle, valeur) ->
        if (cle == "anyOf" && valeur is List<*>) valeur.map { (it as? Map<*, *>)?.let(::sansReglage) ?: it } else valeur
    }

private val ENSEMBLES = setOf("required", "enum")

private fun sansAnnotations(noeud: Any?): Any? = when (noeud) {
    // Une PROPRIÉTÉ nommée « description » est un objet, et se juge : seul le texte s'écarte.
    is Map<*, *> -> noeud.filter { (cle, valeur) -> !(cle == "description" && valeur is String) && !(cle == "readOnly" && valeur is Boolean) }
        .mapValues { (cle, valeur) -> if (cle in ENSEMBLES && valeur is List<*>) valeur.toSet() else sansAnnotations(valeur) }
    is List<*> -> noeud.map { sansAnnotations(it) }
    else -> noeud
}
