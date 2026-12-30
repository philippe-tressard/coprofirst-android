// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import greffe.methodeGreffee
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** `METHODES` (#798) : la greffe n'ajoute à une route du plancher qu'une méthode qu'il n'a pas. */
class MethodeGreffeeTest {
    private val envoyer = mapOf("operationId" to "post_photo")
    private val retirer = mapOf("operationId" to "delete_photo")

    private fun greffer(haute: Map<String, Any?>, basse: Map<String, Any?> = mapOf("post" to envoyer), cite: String = "/photo:delete") =
        methodeGreffee(cite, mapOf("/photo" to basse), mapOf("/photo" to haute))

    @Test
    fun uneMethodeNeuveSAjoute() = assertEquals(retirer, greffer(mapOf("post" to envoyer, "delete" to retirer)))

    @Test
    fun toutAutreEcartEstRefuse() {
        val haute = mapOf("post" to envoyer, "delete" to retirer)
        mapOf(
            "déjà au plancher" to { greffer(haute, haute) },
            "absente d'au-dessus" to { greffer(mapOf("post" to envoyer)) },
            "une route absente du plancher" to { greffer(haute, cite = "/autre:delete") },
            "sans méthode" to { greffer(haute, cite = "/photo") },
            "une méthode inconnue" to { greffer(haute, cite = "/photo:retirer") },
            "en capitales" to { greffer(haute, cite = "/photo:DELETE") },
        ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
    }
}
