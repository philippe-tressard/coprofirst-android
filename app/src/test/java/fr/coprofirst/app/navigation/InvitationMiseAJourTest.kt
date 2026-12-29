// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import fr.coprofirst.app.commun.ReglagesEnMemoire
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'invitation à mettre à jour (#791) : quand elle se fait, et quand elle se tait. */
class InvitationMiseAJourTest {
    private var heure = Instant.parse("2027-03-01T10:00:00Z")
    private val reglages = ReglagesEnMemoire()

    private fun invitation(installee: String? = "0.8.400") = InvitationMiseAJour(installee, "https://magasin.exemple.test", reglages) { heure }

    @Test
    fun uneCleVideAbsenteOuIllisibleNeDitRien() {
        listOf(null, "", "  ", "v", "v1", "v1.2", "v1.2.3.4", "v1.2.x", "bientôt", "vv9.9.9", "v99999999999.0.0").forEach {
            assertFalse("« $it »", invitation().due(it))
        }
    }

    @Test
    fun laComparaisonSeFaitNombreParNombre() {
        assertFalse("égale", invitation().due("v0.8.400"))
        assertFalse("0.8.400 est au-dessus de 0.8.99", invitation().due("v0.8.99"))
        assertFalse(invitation("1.0.0").due("v0.9.999"))
        assertTrue(invitation().due("v0.8.401"))
        assertTrue("0.8.99 est en dessous de 0.8.400", invitation("0.8.99").due("v0.8.400"))
        assertTrue(invitation().due("v0.10.0"))
        assertTrue(invitation().due("v1.0.0"))
    }

    @Test
    fun uneVersionInstalleeIllisibleNInvitePas() {
        assertFalse(invitation(null).due("v1.0.0"))
        assertFalse(invitation("dev").due("v1.0.0"))
    }

    /** « Plus tard » se retient d'un lancement à l'autre, et ne tait pas l'invitation pour toujours. */
    @Test
    fun plusTardLaTaitQuatorzeJours() {
        invitation().reporter()
        assertFalse(invitation().due("v1.0.0"))
        heure += InvitationMiseAJour.REPORT
        assertFalse(invitation().due("v1.0.0"))
        heure += Duration.ofSeconds(1)
        assertTrue(invitation().due("v1.0.0"))
    }

    @Test
    fun unReportIllisibleNeTaitRien() {
        reglages.valeurs["reportee"] = "hier"
        assertTrue(invitation().due("v1.0.0"))
    }
}
