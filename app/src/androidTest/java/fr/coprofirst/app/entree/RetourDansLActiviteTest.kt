// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import android.content.Intent
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ActiviteAccueil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #698 : la VRAIE activité, que les autres tests d'interface ne lancent pas — le navigateur s'y inscrit avant
 * son démarrage, la demande vit dans son état d'instance. Elle démarre, se recrée, et reçoit un retour qui ne
 * répond à aucune demande sans garder le code dans son intention.
 *
 * Après le retour, l'état se lit sur l'activité elle-même : `ActivityScenario` la reconnaît à son intention de
 * lancement, que `onNewIntent` remplace. Il ignore alors ses changements d'état, et la dit encore en pause quand
 * elle est revenue devant ; l'intention de lancement lui est rendue pour qu'il voie la fermeture.
 */
@RunWith(AndroidJUnit4::class)
class RetourDansLActiviteTest {
    @Test
    fun lActiviteDemarreSeRecreeEtNeGardePasLeCode() {
        ActivityScenario.launch(ActiviteAccueil::class.java).use { scenario ->
            scenario.recreate()
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            lateinit var activite: ActiviteAccueil
            lateinit var lancement: Intent
            val retour = "${DemandeNavigateur.ADRESSE_RETOUR}#code=inconnu&state=inconnu&iss=https%3A%2F%2Fresidence.exemple.test"
            scenario.onActivity {
                activite = it
                lancement = it.intent
                it.startActivity(Intent(Intent.ACTION_VIEW, retour.toUri(), it, ActiviteAccueil::class.java))
            }
            try {
                // Le système livre le retour en différé : l'activité passe en pause, le reçoit, puis revient devant.
                val limite = SystemClock.uptimeMillis() + ATTENTE_MS
                do {
                    SystemClock.sleep(PAS_MS)
                    var recu = false
                    scenario.onActivity { recu = it.intent.action == Intent.ACTION_VIEW && it.lifecycle.currentState == Lifecycle.State.RESUMED }
                } while (!recu && SystemClock.uptimeMillis() < limite)
                scenario.onActivity {
                    assertEquals("le retour est arrivé à l'activité ouverte", Intent.ACTION_VIEW, it.intent.action)
                    assertEquals("pas une seconde activité", activite, it)
                    assertNull(it.intent.dataString)
                    assertEquals("revenue devant", Lifecycle.State.RESUMED, it.lifecycle.currentState)
                }
            } finally {
                scenario.onActivity { it.intent = lancement }
            }
        }
    }

    private companion object {
        const val ATTENTE_MS = 10_000L
        const val PAS_MS = 50L
    }
}
