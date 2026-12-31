// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Un accordéon (`accordeon.ts`) : un seul élément ouvert, et le seul d'une liste s'ouvre sans geste. */
class AccordeonTest {
    private fun ouvert(liste: List<Int>, choix: Int?, replie: Boolean = false) = ouvertOuSeul(liste, choix, replie) { e, c -> e == c }

    @Test
    fun unSeulOuvertEtLeSeulSOuvreSansGeste() {
        assertNull("plusieurs : tout est replié à l'arrivée", ouvert(listOf(1, 2), null))
        assertEquals(2, ouvert(listOf(1, 2), 2))
        assertEquals("le seul s'ouvre", 7, ouvert(listOf(7), null))
        assertNull("replié à la main, il ne se rouvre pas", ouvert(listOf(7), null, replie = true))
        assertEquals("un choix disparu vaut pas de choix", 7, ouvert(listOf(7), 3))
    }
}
