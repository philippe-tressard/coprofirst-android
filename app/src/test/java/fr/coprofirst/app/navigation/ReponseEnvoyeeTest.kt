// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import fr.coprofirst.app.fonctions.espacecs.ServeurCS
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Ce qui part au serveur quand on répond à la question de la mesure, ou qu'on la remet (#769), par le client GÉNÉRÉ. */
class ReponseEnvoyeeTest {
    /** `anonyme` ne part que sous le nouveau texte : sans lui, le serveur ne compte rien d'un « Non », ce que l'ancien texte promet. */
    @Test
    fun anonymeNePartQueSousLeNouveauTexte() = runTest {
        ServeurCS().use { banc ->
            val service = ServiceCompteApi(banc.session)
            // Le banc ne connaît pas ces routes : seule la requête compte.
            for (geste in listOf<suspend () -> Unit>({ service.repondreMesure(false, anonyme = true) }, { service.repondreMesure(false, anonyme = false) }, service::reporterLaQuestion)) {
                try {
                    geste()
                } catch (_: ErreurService) {
                }
            }
            assertEquals(
                listOf(
                    """PATCH /api/auth/me/opt-out-telemetrie {"opt_out_telemetrie":true,"anonyme":true}""",
                    """PATCH /api/auth/me/opt-out-telemetrie {"opt_out_telemetrie":true}""",
                    "POST /api/auth/question-mesure/plus-tard",
                ),
                banc.residence.recues.toList(),
            )
        }
    }
}
