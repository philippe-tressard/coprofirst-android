// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.AppelsACouper
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.Call

/**
 * `SessionOuverte.appeler`, pour un envoi que l'on peut arrêter (#798) : la coroutine annulée COUPE la
 * requête en cours — `appeler` seul attendrait sa réponse, jusqu'au délai du client —, et l'arrêt sort
 * en annulation, jamais en « injoignable ». Aucune requête ne part après lui, le rejeu d'une session
 * expirée compris. Le serveur a pu recevoir l'envoi avant : à l'écran de relire ce qu'il a retenu.
 */
suspend fun <R> SessionOuverte.appelerInterruptible(requete: (base: String, client: Call.Factory) -> R): R {
    val appels = AppelsACouper()
    return coroutineScope {
        val garde = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                appels.couper()
            }
        }
        try {
            appeler { base, client -> requete(base, appels.sur(client)) }
        } catch (erreur: ErreurService) {
            // La requête coupée échoue comme un réseau perdu : c'est l'arrêt demandé, rien à dire.
            currentCoroutineContext().ensureActive()
            throw erreur
        } finally {
            garde.cancel()
        }
    }
}
