// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.fil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * L'aperçu du fil d'« En savoir plus » (#153) : son `meta` est relu comme celui d'un vrai
 * élément — si la forme servie change, l'illustration perdrait ses pastilles en silence.
 */
class ApercuDuFilTest {
    private val elements = ApercuDuFil.elements(Instant.parse("2026-11-16T10:00:00Z"))

    @Test
    fun troisCartesUneUrgenceUneActualiteDateeUneAffaireDuJour() {
        assertEquals(3, elements.size)
        val (fuite, coupure, ramonage) = elements
        assertTrue(fuite.urgent)
        assertEquals("Parking", fuite.meta.lieu)
        assertFalse(coupure.urgent)
        assertEquals("J-2", coupure.echeance?.libelle)
        assertEquals(listOf("actualite", "calendrier"), coupure.meta.natures)
        assertEquals("Jour J", ramonage.echeance?.libelle)
        assertNotNull("qui la lit", ramonage.meta.lecture)
        assertEquals("Bâtiment B", ramonage.meta.lieu)
    }

    /**
     * #475 : dans l'interface anglaise, l'aperçu se lit en anglais — rien de français au milieu de
     * la vitrine anglaise —, et ce qui imite le serveur a sa forme anglaise servie (coprofirst v3.150.3,
     * `messages_api.json` : « D-{jours} », « Today », `lectures`).
     */
    @Test
    fun enAnglaisLApercuSeLitEnAnglaisALaFormeServie() {
        val anglais = ApercuDuFil.elements(Instant.parse("2026-11-16T10:00:00Z"), anglais = true)
        assertEquals(elements.map { it.id }, anglais.map { it.id })
        val (fuite, coupure, ramonage) = anglais
        assertEquals("Car park", fuite.meta.lieu)
        assertEquals("D-2", coupure.echeance?.libelle)
        assertEquals("Today", ramonage.echeance?.libelle)
        val lecture = checkNotNull(ramonage.meta.lecture)
        assertEquals("Co-owners", lecture.court)
        assertEquals("Co-owners (owner-occupiers and landlords)", lecture.titre)
        assertEquals("Read by co-owners (owner-occupiers and landlords), throughout the co-owned building.", lecture.phrase)
        assertEquals("Not letting agents, nor tenants.", lecture.exclus)
        val francais = Regex("[àâçéèêëîïôùûüœÀÂÇÉÈÊÎÔÙÛŒ]")
        anglais.forEach { e ->
            listOf(e.titre, e.detail.orEmpty(), e.meta.lieu.orEmpty(), e.echeance?.libelle.orEmpty(), e.meta.lecture?.court.orEmpty()).forEach {
                assertFalse("du français dans l'aperçu anglais : $it", francais.containsMatchIn(it))
            }
        }
        anglais.zip(elements).forEach { (en, fr) -> assertNotEquals("${fr.id} traduit", fr.titre, en.titre) }
    }

    @Test
    fun lesIdentifiantsSuiventLaFormeDuFil() {
        elements.forEach { assertTrue(it.id, it.id.startsWith("${it.type}:")) }
        assertEquals(elements.size, elements.map { it.id }.toSet().size)
    }
}
