// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.montre

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.compose.material3.AppScaffold
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.fonctions.notifications.NotificationRecue
import fr.coprofirst.montre.cloche.Cloche
import fr.coprofirst.montre.cloche.LectureCloche
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger

/**
 * #434 : la cloche vue se note — à son ouverture et à chaque retour au premier plan, comme
 * l'Apple Watch ; le détail d'une alerte, qui n'a pas de page sur le site, ne se note pas.
 */
@RunWith(AndroidJUnit4::class)
class VueDeLaClocheInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    /** Le cycle de vie de l'app, tenu par le test : `ON_STOP` est le passage en arrière-plan. */
    private val appli = object : LifecycleOwner {
        val registre = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registre
    }

    private val vues = AtomicInteger()
    private val reliee = EtatMontre.Reliee("https://residence.exemple.test", "Les Tilleuls")
    private val alerte = NotificationRecue(7, "system", "Coupure d'eau jeudi", "", false, false, Instant.now(), null)

    private fun montrer() {
        ecran.runOnUiThread { appli.registre.currentState = Lifecycle.State.RESUMED }
        ecran.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides appli) {
                ThemeMontre {
                    AppScaffold { EcranMontre(reliee, LectureCloche.Lue(Cloche.de(listOf(alerte)))) { vues.incrementAndGet() } }
                }
            }
        }
        ecran.attendreTag(ReperesMontre.RESIDENCE)
    }

    @Test
    fun laClocheSeNoteALOuvertureEtAuRetourAuPremierPlan() {
        montrer()
        ecran.waitForIdle()
        assertEquals("à l'ouverture", 1, vues.get())
        ecran.runOnUiThread { appli.registre.currentState = Lifecycle.State.CREATED }
        ecran.runOnUiThread { appli.registre.currentState = Lifecycle.State.RESUMED }
        ecran.waitUntil(DELAI_MS) { vues.get() == 2 }
    }

    @Test
    fun leDetailDUneAlerteNeSeNotePas() {
        montrer()
        ecran.toucherTag(ReperesMontre.alerte(7))
        ecran.attendreTag(ReperesMontre.detail(7))
        ecran.waitForIdle()
        assertEquals(1, vues.get())
    }

    private companion object {
        const val DELAI_MS = 5_000L
    }
}
