// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import greffe.ecarter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Les routes dépréciées que le client ne compile pas (#747). */
class EcarteesTest {
    private val depreciee = mapOf("deprecated" to true)

    @Test
    fun seuleUneRouteEntierementDeprecieeSEcarte() {
        val routes = mutableMapOf<String, Any?>("/ecrans" to mapOf("get" to depreciee, "post" to depreciee), "/tv" to mapOf("get" to emptyMap<String, Any>()))
        ecarter(listOf("/ecrans"), routes)
        assertEquals(setOf("/tv"), routes.keys)
        val melee = mutableMapOf<String, Any?>("/ecrans" to mapOf("get" to depreciee, "post" to mapOf("deprecated" to false)))
        for ((quoi, contrat) in mapOf("vivante" to routes, "à moitié dépréciée" to melee)) {
            assertThrows(quoi, IllegalArgumentException::class.java) { ecarter(contrat.keys.toList(), contrat) }
        }
        assertThrows("dépréciée et oubliée", IllegalArgumentException::class.java) { ecarter(emptyList(), mutableMapOf("/ecrans" to mapOf("get" to depreciee))) }
        assertThrows("absente du plancher", IllegalArgumentException::class.java) { ecarter(listOf("/partie"), routes) }
    }
}
