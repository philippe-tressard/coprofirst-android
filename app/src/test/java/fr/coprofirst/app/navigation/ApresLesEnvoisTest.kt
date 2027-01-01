// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import fr.coprofirst.app.commun.AvisDuSite
import fr.coprofirst.app.session.EnvoisEnVol
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #823 : ce que la langue attend pour recréer l'écran — la réponse, puis le temps de la lire, l'app à l'écran. */
@OptIn(ExperimentalCoroutinesApi::class)
class ApresLesEnvoisTest {
    private val ecran = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }
    private var libre: Long? = null

    private fun TestScope.attendre() = backgroundScope.launch {
        apresLesEnvois(ecran.lifecycle)
        libre = currentTime
    }.also { runCurrent() }

    @Test
    fun sansEnvoiRienNAttend() = runTest {
        attendre()
        assertEquals(0L, libre)
    }

    @Test
    fun laReponsePuisLeTempsDeLaLire() = runTest {
        EnvoisEnVol.parti()
        attendre()
        advanceTimeBy(60_000)
        assertNull("sans réponse, la langue attend", libre)
        EnvoisEnVol.rendu()
        advanceTimeBy(AvisDuSite.DUREE_MS)
        assertNull("l'issue se lit encore", libre)
        runCurrent()
        assertEquals(60_000 + AvisDuSite.DUREE_MS, libre)
    }

    /** La langue se change dans les réglages : la réponse arrive sans personne devant l'app, et s'y lit au retour. */
    @Test
    fun laReponseArriveeHorsDeLEcranSeLitAuRetour() = runTest {
        EnvoisEnVol.parti()
        attendre()
        ecran.lifecycle.currentState = Lifecycle.State.CREATED
        EnvoisEnVol.rendu()
        advanceTimeBy(60_000)
        assertNull(libre)
        ecran.lifecycle.currentState = Lifecycle.State.RESUMED
        advanceTimeBy(AvisDuSite.DUREE_MS + 1)
        assertEquals(60_000 + AvisDuSite.DUREE_MS, libre)
    }

    @Test
    fun unEnvoiPartiPendantLaLectureAttendAussi() = runTest {
        EnvoisEnVol.parti()
        attendre()
        EnvoisEnVol.rendu()
        advanceTimeBy(1_000)
        EnvoisEnVol.parti()
        advanceTimeBy(60_000)
        assertNull(libre)
        EnvoisEnVol.rendu()
        advanceTimeBy(AvisDuSite.DUREE_MS + 1)
        assertEquals(61_000 + AvisDuSite.DUREE_MS, libre)
    }
}
