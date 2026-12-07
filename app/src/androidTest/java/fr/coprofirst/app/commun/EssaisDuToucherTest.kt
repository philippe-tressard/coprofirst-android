// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * La boucle de `toucher` (`essaisDuToucher`) sur un écran simulé : l'ordre des lectures y est
 * écrit, pas laissé à la vitesse de l'émulateur — le Mac du poste ne reproduit pas la CI x86 (#460).
 */
class EssaisDuToucherTest {

    /**
     * Un écran dont le clavier, demandé par la frappe, monte JUSTE APRÈS la première lecture qui
     * suit une préparation (`montees` fois) — le rouge de la CI tablette (#460) : clavier lu fermé,
     * puis la page rétrécit et le bouton passe sous lui avant le toucher.
     */
    private class EcranSimule(private val montees: Int) {
        var clavier = false
        var preparations = 0
        var touches = 0
        private var lectures = 0

        fun preparer() {
            clavier = false
            preparations++
            lectures = 0
        }

        fun clavierOuvert(): Boolean {
            val lu = clavier
            if (++lectures == 1 && preparations <= montees) clavier = true
            return lu
        }

        fun affiche() = !clavier

        fun toucher(): String {
            if (!affiche()) throw AssertionError("touché sous le clavier")
            touches++
            return "touché"
        }

        fun essais(n: Int = ESSAIS) = essaisDuToucher(n, ::preparer, ::clavierOuvert, ::affiche, ::toucher)
    }

    @Test
    fun unClavierQuiMonteApresLaLectureSeRefermeAvantLeToucher() {
        val ecran = EcranSimule(montees = 1)
        assertEquals("touché", ecran.essais())
        assertEquals(2, ecran.preparations)
        assertEquals(1, ecran.touches)
    }

    @Test
    fun unClavierQuiRemonteAChaqueFoisEchoueAuBoutDesEssais() {
        val ecran = EcranSimule(montees = Int.MAX_VALUE)
        assertThrows(AssertionError::class.java) { ecran.essais() }
        assertEquals(ESSAIS, ecran.preparations)
        assertEquals(0, ecran.touches)
    }

    /** Le test n'est pas relâché : un nœud non affiché, clavier fermé, échoue au premier essai. */
    @Test
    fun unNoeudNonAfficheClavierFermeEchoueSansRecommencer() {
        var preparations = 0
        assertThrows(AssertionError::class.java) {
            essaisDuToucher(ESSAIS, { preparations++ }, { false }, { false }) { throw AssertionError("non affiché") }
        }
        assertEquals(1, preparations)
    }

    private companion object {
        const val ESSAIS = 4
    }
}
