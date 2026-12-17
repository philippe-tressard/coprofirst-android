// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * La sonde du banc décalé (#599, `scripts/horloge-du-banc.init.gradle.kts`) : sous ce banc,
 * l'heure de la JVM de test est avancée, et rien ne vaut tant que ce n'est pas prouvé. Un
 * décalage qui n'aurait pas pris rendrait verts des tests jamais joués dans le futur. Hors du
 * banc, elle est ignorée, et le rapport le montre.
 */
class HorlogeDuBancTest {
    @Test
    fun leBancDecaleAvanceLHorloge() {
        val attendu = System.getenv("BANC_JOUR_ATTENDU")
        assumeTrue("hors du banc décalé", attendu != null)
        val aujourdhui = LocalDate.now(ZoneOffset.UTC)
        assertFalse("le banc devait être au $attendu au moins, l'horloge dit $aujourdhui", aujourdhui.isBefore(LocalDate.parse(attendu)))
    }
}
