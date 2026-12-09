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

    /** Quand le clavier, demandé par la frappe, monte après une préparation : un ordre par rouge de la CI tablette. */
    private enum class Montee {
        /** Juste après la première lecture « fermé » (#460). */
        APRES_LA_LECTURE,

        /** Après la DERNIÈRE lecture, pendant la vérification du toucher (#468) : aucune relecture ne le voit. */
        A_LA_VERIFICATION,
    }

    /**
     * Un écran dont le clavier monte au [moment] dit, après chacune des `montees` premières
     * préparations : la page rétrécit et le bouton passe sous lui avant le toucher.
     */
    private class EcranSimule(private val montees: Int, private val moment: Montee = Montee.APRES_LA_LECTURE) {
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
            if (++lectures == 1 && moment == Montee.APRES_LA_LECTURE && preparations <= montees) clavier = true
            return lu
        }

        /** Comme le geste réel (`toucherDUnTrait`) : clavier ouvert au moment du clic, rien n'est touché. */
        fun toucher(): String? {
            if (moment == Montee.A_LA_VERIFICATION && preparations <= montees) clavier = true
            if (clavier) return null
            touches++
            return "touché"
        }

        fun essais(n: Int = ESSAIS) = essaisDuToucher(n, ::preparer, ::clavierOuvert, ::toucher)
    }

    @Test
    fun unClavierQuiMonteApresLaLectureSeRefermeAvantLeToucher() {
        val ecran = EcranSimule(montees = 1)
        assertEquals("touché", ecran.essais())
        assertEquals(2, ecran.preparations)
        assertEquals(1, ecran.touches)
    }

    /** #468 : le clavier monte après la dernière lecture ; c'est l'échec de la vérification qui le révèle. */
    @Test
    fun unClavierQuiMonteALaVerificationSeRefermeAvantLeToucher() {
        val ecran = EcranSimule(montees = 1, moment = Montee.A_LA_VERIFICATION)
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
            essaisDuToucher<String>(ESSAIS, { preparations++ }, { false }) { throw AssertionError("non affiché") }
        }
        assertEquals(1, preparations)
    }

    private companion object {
        const val ESSAIS = 4
    }
}
