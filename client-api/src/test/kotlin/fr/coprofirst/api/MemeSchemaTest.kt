// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import greffe.corpsGreffe
import greffe.memeSchema
import greffe.memeSchemaHorsGreffes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La garde de la greffe (#757) : au-dessus du plancher, un schéma ne s'écarte que par ses champs greffés et par la valeur par
 * défaut d'un champ. Chaque autre écart est refusé ici, un par un : élargir la garde rougit.
 */
class MemeSchemaTest {
    private val refus = mapOf("type" to "boolean", "title" to "Refus", "default" to false)
    private val nom = mapOf("type" to "string", "maxLength" to 100, "description" to "Le nom.")
    private val bas = schema(mapOf("nom" to nom, "refus" to refus), listOf("nom", "id"))
    private val greffe = "a_demander" to mapOf("type" to "boolean", "default" to false)

    private fun schema(proprietes: Map<String, Any?>, requis: List<String>) =
        mapOf("type" to "object", "properties" to proprietes, "required" to requis)

    private fun passe(proprietes: Map<String, Any?>, requis: List<String> = listOf("nom", "id")) =
        memeSchemaHorsGreffes(bas, schema(proprietes, requis), listOf(greffe.first))

    @Test
    fun unDefautDifferentPasse() {
        assertTrue("le champ greffé seul", passe(mapOf("nom" to nom, "refus" to refus, greffe)))
        assertTrue("un défaut changé", passe(mapOf("nom" to nom, "refus" to refus + ("default" to true), greffe)))
        assertTrue("les bornes d'un nombre", passe(mapOf("nom" to nom, "refus" to refus + mapOf("minimum" to 1, "maximum" to 5), greffe)))
        val nombre = { borne: Int -> mapOf("anyOf" to listOf(mapOf("type" to "integer", "maximum" to borne), mapOf("type" to "null"))) }
        assertTrue(
            "les bornes d'un nombre qui peut être nul",
            memeSchemaHorsGreffes(schema(mapOf("combien" to nombre(99)), emptyList()), schema(mapOf("combien" to nombre(999), greffe), emptyList()), listOf(greffe.first)),
        )
        assertTrue("un défaut retiré", passe(mapOf("nom" to nom, "refus" to refus - "default", greffe)))
        assertTrue("un champ greffé requis", passe(mapOf("nom" to nom, "refus" to refus, greffe), listOf("id", greffe.first, "nom")))
    }

    @Test
    fun toutAutreEcartEstRefuse() {
        val change = mapOf(
            "le type" to mapOf("nom" to nom, "refus" to refus + ("type" to "string")),
            "un type devenu nullable" to mapOf("nom" to nom, "refus" to refus - "type" + ("anyOf" to listOf(mapOf("type" to "boolean"), mapOf("type" to "null")))),
            "une borne" to mapOf("nom" to nom + ("maxLength" to 50), "refus" to refus),
            "une énumération" to mapOf("nom" to nom + ("enum" to listOf("a")), "refus" to refus),
            "un titre" to mapOf("nom" to nom, "refus" to refus + ("title" to "Accord")),
            "un champ retiré" to mapOf("nom" to nom),
            "un champ de plus, hors de CHAMPS" to mapOf("nom" to nom, "refus" to refus, "autre" to refus),
        )
        change.forEach { (ecart, proprietes) -> assertFalse(ecart, passe(proprietes + greffe)) }
        val memes = mapOf("nom" to nom, "refus" to refus, greffe)
        assertFalse("un champ devenu obligatoire", passe(memes, listOf("nom", "id", "refus")))
        assertFalse("un champ devenu facultatif", passe(memes, listOf("id")))
    }

    /** Un schéma cité, sans champ greffé : même son défaut se juge ; une description, `readOnly` et l'ordre des requis non. */
    @Test
    fun unSchemaCiteResteLeMeme() {
        assertTrue(memeSchema(bas, schema(mapOf("nom" to nom + mapOf("description" to "Autre.", "readOnly" to true), "refus" to refus), listOf("id", "nom"))))
        assertFalse(memeSchema(bas, schema(mapOf("nom" to nom, "refus" to refus + ("default" to true)), listOf("nom", "id"))))
        assertFalse("une propriété nommée « description » se juge", memeSchema(mapOf("description" to refus), mapOf("description" to nom)))
    }

    private val role = schema(mapOf("role" to nom), listOf("role"))
    private val preuve = "mot_de_passe" to mapOf("anyOf" to listOf(mapOf("type" to "string"), mapOf("type" to "null")))

    private fun route(schema: String, requis: Boolean = true) = mapOf(
        "post" to mapOf(
            "requestBody" to mapOf(
                "required" to requis,
                "content" to mapOf("application/json" to mapOf("schema" to mapOf("\$ref" to "#/components/schemas/$schema"))),
            ),
        ),
    )

    private fun corps(donne: Map<String, Any?>, haute: Map<String, Any?> = route("RoleDonne"), plancher: Map<String, Any?> = mapOf("RoleAction" to role)) =
        corpsGreffe("/role", route("RoleAction"), haute, plancher, mapOf("RoleAction" to role, "RoleDonne" to donne))

    /** Le corps d'une route du plancher (#758) : un schéma neuf, celui du plancher plus des champs facultatifs — rien d'autre. */
    @Test
    fun unCorpsNePrendQueDesChampsFacultatifs() {
        val donne = schema(mapOf("role" to nom, preuve), listOf("role")) + ("title" to "RoleDonne")
        assertEquals("RoleDonne", corps(donne).schema)
        assertEquals("post", corps(donne).methode)
        mapOf(
            "un champ exigé" to { corps(schema(mapOf("role" to nom, preuve), listOf("role", preuve.first))) },
            "un champ du plancher changé" to { corps(schema(mapOf("role" to nom + ("maxLength" to 5), preuve), listOf("role"))) },
            "un champ du plancher retiré" to { corps(schema(mapOf(preuve), emptyList())) },
            "le corps du plancher" to { corps(donne, route("RoleAction")) },
            "un corps devenu facultatif" to { corps(donne, route("RoleDonne", requis = false)) },
            "un schéma déjà au plancher" to { corps(donne, plancher = mapOf("RoleAction" to role, "RoleDonne" to donne)) },
        ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
    }
}
