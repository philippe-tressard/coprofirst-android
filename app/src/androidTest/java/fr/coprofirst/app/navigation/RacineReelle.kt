// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.graphics.Rect
import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowInfoTrackerDecorator
import androidx.window.layout.WindowLayoutInfo
import fr.coprofirst.app.ActiviteAccueil
import fr.coprofirst.app.entree.ParcoursEntree
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * L'app telle qu'elle se lance (#823) : `ActiviteAccueil` avec SON contenu — ses réglages, sa posture, ses barres —, là où
 * les autres essais posent le leur. Seul le parcours d'entrée est celui de l'essai (`ServeurDeTest.parcours`) : il est mis
 * dans l'activité au moment où elle se crée, avant qu'elle ne demande le sien, et lui reste quand elle se recrée.
 */
class RacineReelle(private val parcours: () -> ParcoursEntree) : AutoCloseable {
    private val application = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val plis = MutableStateFlow(WindowLayoutInfo(emptyList()))
    private val pose = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (activity is ActiviteAccueil) ViewModelProvider(activity, viewModelFactory { initializer { parcours() } })[ParcoursEntree::class.java]
        }

        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
    private lateinit var scenario: ActivityScenario<ActiviteAccueil>

    // Le remplacement que la bibliothèque prévoit pour ses propres essais (`window-testing` ne fait que l'appeler).
    @SuppressLint("RestrictedApi")
    fun lancer() {
        WindowInfoTracker.overrideDecorator(object : WindowInfoTrackerDecorator {
            override fun decorate(tracker: WindowInfoTracker): WindowInfoTracker = object : WindowInfoTracker {
                override fun windowLayoutInfo(activity: Activity): Flow<WindowLayoutInfo> = plis
            }
        })
        application.registerActivityLifecycleCallbacks(pose)
        scenario = ActivityScenario.launch(ActiviteAccueil::class.java)
    }

    fun <T> lire(quoi: (ActiviteAccueil) -> T): T {
        var lu: Result<T>? = null
        scenario.onActivity { lu = Result.success(quoi(it)) }
        return requireNotNull(lu).getOrThrow()
    }

    /** L'appareil se plie en livre, un pli vertical à `gauche` pixels ; `null` : il se remet à plat. */
    fun plier(gauche: Int?) {
        val hauteur = lire { it.window.decorView.height }
        plis.value = WindowLayoutInfo(listOfNotNull(gauche?.let { PliVertical(Rect(it, 0, it + EPAISSEUR, hauteur)) }))
    }

    @SuppressLint("RestrictedApi")
    override fun close() {
        if (::scenario.isInitialized) scenario.close()
        application.unregisterActivityLifecycleCallbacks(pose)
        WindowInfoTracker.reset()
    }

    private class PliVertical(override val bounds: Rect) : FoldingFeature {
        override val isSeparating = true
        override val occlusionType = FoldingFeature.OcclusionType.NONE
        override val orientation = FoldingFeature.Orientation.VERTICAL
        override val state = FoldingFeature.State.HALF_OPENED
    }

    private companion object {
        const val EPAISSEUR = 16
    }
}
