// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import fr.coprofirst.api.modeles.ObjetCree
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.api.routes.MaterielApi
import greffe.memeSchema
import greffe.valeursDuParametre
import greffe.valeursGreffees
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** `VALEURS` (#779) : la greffe n'ajoute à une énumération du plancher que les valeurs nommées — rien d'autre. */
class ValeursGreffeesTest {
    private fun etat(vararg valeurs: String, type: String = "string") = mapOf("type" to type, "enum" to valeurs.toList(), "description" to valeurs.joinToString())

    private fun greffer(haute: Map<String, Any?>, bas: Map<String, Any?> = etat("ouvert", "clos"), neuves: List<String> = listOf("neuf"), schema: String = "Etat") =
        valeursGreffees(schema, neuves, mapOf("Etat" to bas), mapOf("Etat" to haute))

    @Test
    fun uneValeurNommeeSAjouteALaSuite() {
        assertEquals("où qu'elle soit servie", listOf("ouvert", "clos", "neuf"), greffer(etat("ouvert", "neuf", "clos"))["enum"])
        assertTrue("citée par une autre greffe, elle se juge la même", memeSchema(greffer(etat("ouvert", "neuf", "clos")), etat("ouvert", "neuf", "clos")))
    }

    @Test
    fun toutAutreEcartEstRefuse() {
        mapOf(
            "déjà au plancher" to { greffer(etat("ouvert", "clos", "neuf"), etat("ouvert", "clos", "neuf")) },
            "absente d'au-dessus" to { greffer(etat("ouvert", "clos")) },
            "une autre valeur neuve" to { greffer(etat("ouvert", "clos", "neuf", "autre")) },
            "une valeur du plancher retirée" to { greffer(etat("ouvert", "neuf")) },
            "le type changé" to { greffer(etat("ouvert", "clos", "neuf", type = "integer")) },
            "un schéma sans valeurs" to { greffer(etat("ouvert", "clos", "neuf"), mapOf("type" to "string")) },
            "un schéma absent du plancher" to { greffer(etat("neuf"), schema = "Absent") },
        ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
    }

    /** L'énumération écrite dans un champ (#803) : elle seule change, et le même refus vaut pour elle. */
    @Test
    fun uneEnumerationDeChampSeGreffeDeMeme() {
        fun objet(etat: Map<String, Any?>) = mapOf("type" to "object", "properties" to mapOf("nom" to mapOf("type" to "string"), "etat" to etat))
        fun champ(haute: Map<String, Any?>, cible: String = "Objet.etat") =
            valeursGreffees(cible, listOf("neuf"), mapOf("Objet" to objet(etat("ouvert", "clos"))), mapOf("Objet" to objet(haute)))
        assertTrue(memeSchema(champ(etat("neuf", "ouvert", "clos")), objet(etat("ouvert", "clos", "neuf"))))
        mapOf(
            "une autre valeur neuve" to { champ(etat("ouvert", "clos", "neuf", "autre")) },
            "un champ absent" to { champ(etat("ouvert", "clos", "neuf"), "Objet.absent") },
            "un champ sans valeurs" to { champ(etat("ouvert", "clos", "neuf"), "Objet.nom") },
        ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
    }

    /** L'énumération d'un paramètre de requête (#803), nul ou non : elle seule change. */
    @Test
    fun uneEnumerationDeParametreSeGreffeDeMeme() {
        fun parametre(nom: String, schema: Map<String, Any?>) = mapOf("name" to nom, "in" to "query", "required" to false, "schema" to schema)
        fun nul(schema: Map<String, Any?>) = mapOf("anyOf" to listOf(schema, mapOf("type" to "null")))
        val numero = parametre("numero", mapOf("type" to "integer"))
        fun route(vararg parametres: Map<String, Any?>) = mapOf("/r" to mapOf("get" to mapOf("parameters" to parametres.toList())))
        fun greffer(haute: Map<*, *>, bas: Map<*, *> = route(parametre("etat", nul(etat("ouvert", "clos"))), numero), cible: String = "/r?etat") =
            valeursDuParametre(cible, listOf("neuf"), bas, haute)
        val (methode, greffes) = greffer(route(parametre("etat", nul(etat("neuf", "ouvert", "clos"))), numero))
        assertEquals("get", methode)
        assertEquals("à sa place, la neuve à la suite", listOf(parametre("etat", nul(etat("ouvert", "clos") + ("enum" to listOf("ouvert", "clos", "neuf")))), numero), greffes)
        val neuf = parametre("etat", etat("ouvert", "clos", "neuf"))
        assertTrue("jamais nul", memeSchema(greffer(route(neuf), route(parametre("etat", etat("ouvert", "clos")))).second, listOf(neuf)))
        val servi = parametre("etat", nul(etat("ouvert", "clos", "neuf")))
        mapOf(
            "déjà au plancher" to { greffer(route(servi, numero), route(servi, numero)) },
            "une autre valeur neuve" to { greffer(route(parametre("etat", nul(etat("ouvert", "clos", "neuf", "autre"))), numero)) },
            "devenu requis" to { greffer(route(servi + ("required" to true), numero)) },
            "un autre paramètre de plus" to { greffer(route(servi, numero, parametre("autre", mapOf("type" to "string")))) },
            "un paramètre absent" to { greffer(route(servi, numero), cible = "/r?absent") },
            "une route absente" to { greffer(route(servi, numero), cible = "/autre?etat") },
            "un paramètre sans valeurs" to { greffer(route(servi, numero), cible = "/r?numero") },
        ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
    }

    /** Ce que la greffe donne au client : la nature d'un consommable s'envoie, son état se lit. */
    @Test
    fun leClientSaitEnvoyerLaValeurGreffee() {
        assertEquals("consommable", ObjetCree.Nature.CONSOMMABLE.value)
        assertEquals("epuise", ObjetRead.Etat.EPUISE.value)
        assertEquals("consommable", MaterielApi.NatureGetMaterielEtiquettesPdf.CONSOMMABLE.value)
    }
}
