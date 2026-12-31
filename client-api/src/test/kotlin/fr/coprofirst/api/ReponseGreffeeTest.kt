// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import greffe.reponseGreffee
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** `REPONSES` (#812) : une route du plancher rend au-dessus un schéma neuf, celui du plancher plus des champs — rien d'autre. */
class ReponseGreffeeTest {
    private val texte = mapOf("type" to "string")
    private val lue = schema(mapOf("nom" to texte), listOf("nom"))
    private val suivie = schema(mapOf("nom" to texte, "suivi" to texte), listOf("nom", "suivi"))

    private fun schema(proprietes: Map<String, Any?>, requis: List<String>) =
        mapOf("type" to "object", "title" to requis.joinToString(), "properties" to proprietes, "required" to requis)

    private fun route(schema: String, liste: Boolean = true): Map<String, Any?> {
        val cite = mapOf("\$ref" to "#/components/schemas/$schema")
        val rendu = if (liste) mapOf("type" to "array", "items" to cite) else cite
        return mapOf("get" to mapOf("responses" to mapOf("200" to mapOf("content" to mapOf("application/json" to mapOf("schema" to rendu))))))
    }

    private fun greffer(
        neuf: Map<String, Any?> = suivie,
        haute: Map<String, Any?> = route("Suivie"),
        plancher: Map<String, Any?> = mapOf("Lue" to lue),
        cite: String = "/demandes:get",
    ) = reponseGreffee(cite, mapOf("/demandes" to route("Lue")), mapOf("/demandes" to haute), plancher, mapOf("Lue" to lue, "Suivie" to neuf))

    @Test
    fun desChampsNeufsMemeRequisSAjoutent() = assertEquals("Suivie", greffer().schema)

    @Test
    fun toutAutreEcartEstRefuse() = mapOf(
        "un champ du plancher retiré" to { greffer(schema(mapOf("suivi" to texte), listOf("suivi"))) },
        "un champ du plancher changé" to { greffer(schema(mapOf("nom" to mapOf("type" to "integer"), "suivi" to texte), listOf("nom", "suivi"))) },
        "un champ du plancher devenu facultatif" to { greffer(schema(mapOf("nom" to texte, "suivi" to texte), listOf("suivi"))) },
        "la réponse du plancher" to { greffer(haute = route("Lue")) },
        "une liste devenue un objet" to { greffer(haute = route("Suivie", liste = false)) },
        "un schéma déjà au plancher" to { greffer(plancher = mapOf("Lue" to lue, "Suivie" to suivie)) },
        "une route absente du plancher" to { greffer(cite = "/autre:get") },
    ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
}
