// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.masquages.AuteurAMasquer
import fr.coprofirst.app.commun.masquages.Masquage
import fr.coprofirst.app.commun.masquages.ReperesMasquage
import fr.coprofirst.app.commun.masquages.ServiceMasquages
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.session.ErreurService
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred

/**
 * Profil › « Personnes masquées » (#282), comme l'iOS : « Ne plus masquer » retire la
 * personne de la liste et le dit par l'avis ; un refus du serveur se dit par l'avis, avec
 * sa phrase, et la personne reste (#324 : le comportement que la factorisation garde).
 */
@RunWith(AndroidJUnit4::class)
class PersonnesMasqueesInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @Volatile
    private var refuser = true
    private val demasques = mutableListOf<Int>()

    /** Posée, la réponse de `demasquer` attend qu'on la rende (#506). */
    @Volatile
    private var retenue: CompletableDeferred<Unit>? = null

    @Volatile
    private var parti = false

    private val service = object : ServiceMasquages {
        override suspend fun masques() = listOf(Masquage(31, "Dominique EXEMPLE", Instant.parse("2026-11-02T10:00:00Z")))
        override suspend fun masquer(auteur: AuteurAMasquer) = Unit
        override suspend fun demasquer(auteurId: Int) {
            if (refuser) throw ErreurService.Refus("Ce masquage est introuvable.", 404)
            parti = true
            retenue?.await()
            synchronized(demasques) { demasques += auteurId }
        }
    }

    @Test
    fun unePersonneSeDemasqueOuLeRefusSeDit() {
        ecran.setContent { ThemeCoproFirst { FeuillePersonnesMasquees(service) {} } }
        ecran.toucherTag(ReperesMasquage.demasquer(31))
        ecran.attendreTexte("Ce masquage est introuvable.")
        ecran.attendreTag(ReperesMasquage.masque(31))

        refuser = false
        ecran.toucherTag(ReperesMasquage.demasquer(31))
        ecran.attendreTexte("Vous voyez de nouveau ce que publie Dominique EXEMPLE")
        ecran.attendreDisparitionTag(ReperesMasquage.masque(31))
        assertEquals(listOf(31), synchronized(demasques) { demasques.toList() })
    }

    /**
     * #506 : « OK » touché pendant « Ne plus masquer » fermait la feuille, et le geste s'annulait
     * avec elle — rien ne disait si la personne était encore masquée. La feuille attend la fin.
     */
    @Test
    fun laFeuilleAttendLaFinDuGeste() {
        refuser = false
        ecran.setContent {
            ThemeCoproFirst {
                var ouverte by remember { mutableStateOf(true) }
                if (ouverte) FeuillePersonnesMasquees(service) { ouverte = false }
            }
        }
        val reponse = CompletableDeferred<Unit>().also { retenue = it }
        try {
            ecran.toucherTag(ReperesMasquage.demasquer(31))
            ecran.waitUntil(DELAI_MS) { parti }
            ecran.toucherTag(ReperesProfil.MASQUEES_OK)
            // La fermeture va à son terme (animation comprise) AVANT que la réponse revienne.
            ecran.waitForIdle()
        } finally {
            reponse.complete(Unit)
        }
        ecran.waitUntil(DELAI_MS) { synchronized(demasques) { demasques.isNotEmpty() } }
        ecran.attendreTexte("Vous voyez de nouveau ce que publie Dominique EXEMPLE")
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
