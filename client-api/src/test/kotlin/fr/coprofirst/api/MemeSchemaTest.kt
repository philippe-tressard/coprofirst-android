// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import greffe.memeSchema
import greffe.memeSchemaHorsGreffes
import org.junit.Assert.assertFalse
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
}
