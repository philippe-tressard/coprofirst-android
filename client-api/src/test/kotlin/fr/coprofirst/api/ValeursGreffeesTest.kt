// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import fr.coprofirst.api.modeles.StatutTicket
import greffe.memeSchema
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

    /** Ce que la greffe donne au client : l'état s'envoie. */
    @Test
    fun leClientSaitEnvoyerLaValeurGreffee() = assertEquals("a_confirmer", StatutTicket.decode("a_confirmer")?.value)
}
