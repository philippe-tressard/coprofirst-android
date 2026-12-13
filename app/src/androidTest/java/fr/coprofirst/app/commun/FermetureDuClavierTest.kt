// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La boucle de `fermerLeClavier` (`attendreLeClavierFerme`) sur un écran simulé : ce que voit
 * l'app (l'encart du clavier) et ce que liste l'accessibilité y sont écrits, pas laissés à la
 * charge de l'émulateur (#478 : à la CI tablette, la fenêtre du clavier listée 3 s après sa
 * fermeture ; le Mac du poste ne le reproduit pas).
 */
class FermetureDuClavierTest {

    /**
     * Un écran dont le clavier se ferme pour l'app après `fermetures` demandes, et dont la liste
     * de l'accessibilité montre la fenêtre du clavier tant que `fenetreListee`.
     */
    private class EcranSimule(private val fermetures: Int, private val fenetreListee: () -> Boolean = { false }) {
        var demandes = 0
        private var instant = 0L

        fun essai() = attendreLeClavierFerme(
            encart = { if (demandes < fermetures) "encart ime de l'app : 600 px" else null },
            fenetre = fenetreListee,
            cacher = { demandes++ },
            horloge = { instant },
            attendre = { instant += PAS_NS },
        )
    }

    @Test
    fun unClavierFermeNeDemandeRien() {
        val ecran = EcranSimule(fermetures = 0)
        ecran.essai()
        assertEquals(0, ecran.demandes)
    }

    @Test
    fun unClavierOuvertSeFermeALaDemande() {
        val ecran = EcranSimule(fermetures = 2)
        ecran.essai()
        assertEquals(2, ecran.demandes)
    }

    /** L'app voit toujours le clavier : l'échec le dit, avec ce que l'app en voit. */
    @Test
    fun unClavierQuiResteOuvertPourLAppEchoue() {
        val ecran = EcranSimule(fermetures = Int.MAX_VALUE)
        val echec = assertThrows(IllegalStateException::class.java) { ecran.essai() }
        assertTrue(echec.message, echec.message!!.contains("encart ime de l'app"))
    }

    /**
     * #478 : fermé pour l'app (le serveur annule chaque nouvelle demande : déjà caché), la liste
     * de l'accessibilité garde la fenêtre du clavier. Le geste touche la vue de l'app, que cette
     * fenêtre ne recouvre pas : il ne l'attend pas.
     */
    @Test
    fun uneFenetreDuClavierEncoreListeeNeRetientPasLeGeste() {
        val ecran = EcranSimule(fermetures = 1, fenetreListee = { true })
        ecran.essai()
        assertEquals(1, ecran.demandes)
    }

    private companion object {
        /** Un pas de l'horloge simulée : 50 ms, celui du geste réel. */
        const val PAS_NS = 50_000_000L
    }
}
