// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import greffe.parametreGreffe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** `PARAMETRES` (#772) : la greffe n'ajoute à une route du plancher qu'un paramètre de requête facultatif — rien d'autre. */
class ParametreGreffeTest {
    private val jeton = mapOf("name" to "access_token", "in" to "cookie", "required" to false, "schema" to mapOf("type" to "string"))
    private val immediat = mapOf("name" to "immediat", "in" to "query", "required" to false, "schema" to mapOf("type" to "boolean", "default" to false))

    private fun route(vararg parametres: Map<String, Any?>, methode: String = "get") = mapOf(methode to mapOf("parameters" to parametres.toList()))

    private fun greffer(haute: Map<String, Any?>, basse: Map<String, Any?> = route(jeton), cite: String = "/r?immediat") =
        parametreGreffe(cite, mapOf("/r" to basse), mapOf("/r" to haute))

    @Test
    fun unParametreFacultatifSAjoute() {
        val greffe = greffer(route(immediat, jeton))
        assertEquals("get", greffe.methode)
        assertEquals(immediat, greffe.parametre)
        assertEquals("une route sans paramètre", immediat, greffer(route(immediat), mapOf("get" to emptyMap<String, Any?>())).parametre)
    }

    /** #831 : deux paramètres d'une même route se déclarent ensemble ; un seul des deux déclaré reste un écart. */
    @Test
    fun deuxParametresDUneRouteSeDeclarentEnsemble() {
        val autre = immediat + ("name" to "autre")
        val haute = mapOf("/r" to route(immediat, jeton, autre))
        val basse = mapOf("/r" to route(jeton))
        val declares = listOf("/r?immediat", "/r?autre")
        assertEquals(listOf(immediat, autre), declares.map { parametreGreffe(it, basse, haute, declares).parametre })
        assertThrows(IllegalArgumentException::class.java) { parametreGreffe("/r?immediat", basse, haute, listOf("/r?immediat", "/ailleurs?autre")) }
    }

    @Test
    fun toutAutreEcartEstRefuse() {
        mapOf(
            "déjà au plancher" to { greffer(route(immediat, jeton), route(immediat, jeton)) },
            "requis" to { greffer(route(immediat + ("required" to true), jeton)) },
            "hors de la requête" to { greffer(route(immediat + ("in" to "header"), jeton)) },
            "absent d'au-dessus" to { greffer(route(jeton)) },
            "un autre paramètre changé" to { greffer(route(immediat, jeton + ("required" to true))) },
            "un autre paramètre de plus" to { greffer(route(immediat, immediat + ("name" to "autre"), jeton)) },
            "deux méthodes" to { greffer(route(immediat, jeton) + route(immediat, methode = "delete")) },
            "une méthode absente du plancher" to { greffer(route(immediat, methode = "delete")) },
            "une route absente du plancher" to { greffer(route(immediat, jeton), cite = "/autre?immediat") },
            "une écriture illisible" to { greffer(route(immediat, jeton), cite = "/r") },
        ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
    }
}
