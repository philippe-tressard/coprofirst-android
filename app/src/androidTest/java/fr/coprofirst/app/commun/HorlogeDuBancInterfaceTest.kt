// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * La sonde du banc d'interface décalé (#605, `scripts/avancer-emulateur.sh`), pendant de
 * `HorlogeDuBancTest` (#599). Sous ce banc, l'horloge de l'émulateur est avancée, et rien ne
 * vaut tant que ce n'est pas prouvé : un décalage qui n'aurait pas pris rendrait verts des
 * tests jamais joués dans le futur. Hors du banc, elle est ignorée, et le rapport le montre.
 */
class HorlogeDuBancInterfaceTest {
    @Test
    fun leBancDecaleAvanceLHorlogeDeLEmulateur() {
        val attendu = InstrumentationRegistry.getArguments().getString("banc_jour_attendu")
        assumeTrue("hors du banc décalé", attendu != null)
        val aujourdhui = LocalDate.now(ZoneOffset.UTC)
        assertFalse("le banc devait être au $attendu au moins, l'émulateur dit $aujourdhui", aujourdhui.isBefore(LocalDate.parse(attendu)))
    }
}
