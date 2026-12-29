// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import org.junit.Assert.assertEquals
import org.junit.Test

/** #787 : où défile une rangée pour montrer sa pastille retenue. Vue de 300, effacement de 20. */
class RangeeDefilanteTest {
    private fun vers(debut: Int, fin: Int, actuel: Int) = defilementVers(debut, fin, actuel, vue = 300, marge = 20)

    @Test
    fun dejaVisibleRienNeBouge() {
        assertEquals(0, vers(20, 120, 0))
        assertEquals(100, vers(120, 380, 100))
    }

    @Test
    fun horsDuBordElleRevientHorsDeLEffacement() {
        assertEquals("à droite", 220, vers(400, 500, 0))
        assertEquals("à gauche", 80, vers(100, 200, 300))
        assertEquals("sous l'effacement", 10, vers(200, 290, 0))
    }

    @Test
    fun plusLargeQueLaVueElleSeMontreParSonDebut() {
        assertEquals(380, vers(400, 900, 0))
        assertEquals(380, vers(400, 900, 600))
    }
}
