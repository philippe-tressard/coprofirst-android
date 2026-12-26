// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import android.content.Intent
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ActiviteAccueil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #698 : la VRAIE activité, que les autres tests d'interface ne lancent pas — le navigateur s'y inscrit avant
 * son démarrage, la demande vit dans son état d'instance. Elle démarre, se recrée, et reçoit un retour qui ne
 * répond à aucune demande sans garder le code dans son intention.
 */
@RunWith(AndroidJUnit4::class)
class RetourDansLActiviteTest {
    @Test
    fun lActiviteDemarreSeRecreeEtNeGardePasLeCode() {
        ActivityScenario.launch(ActiviteAccueil::class.java).use { activite ->
            activite.recreate()
            assertEquals(Lifecycle.State.RESUMED, activite.state)
            val retour = "${DemandeNavigateur.ADRESSE_RETOUR}#code=inconnu&state=inconnu&iss=https%3A%2F%2Fresidence.exemple.test"
            activite.onActivity { it.startActivity(Intent(Intent.ACTION_VIEW, retour.toUri(), it, ActiviteAccueil::class.java)) }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            activite.onActivity {
                assertEquals("le retour est arrivé à l'activité ouverte", Intent.ACTION_VIEW, it.intent.action)
                assertNull(it.intent.dataString)
            }
            assertEquals(Lifecycle.State.RESUMED, activite.state)
        }
    }
}
