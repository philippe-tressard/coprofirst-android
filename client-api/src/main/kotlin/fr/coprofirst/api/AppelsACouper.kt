// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import okhttp3.Call
import okhttp3.Request

/**
 * Les requêtes d'un même geste, que l'on peut arrêter (coprofirst-android#798) : coupées ensemble, et toute
 * suivante naît coupée — un rejeu ne repart donc pas après l'arrêt. Une requête coupée échoue comme un
 * réseau perdu (`IOException`) : à l'appelant, qui a demandé l'arrêt, de ne pas le dire.
 *
 * Décorateur du client généré, comme `NulsExplicites` : route, méthode et corps restent les siens.
 */
class AppelsACouper {
    private var coupe = false
    private var enCours: Call? = null

    fun sur(client: Call.Factory) = object : Call.Factory {
        override fun newCall(request: Request): Call = retenir(client.newCall(request))
    }

    @Synchronized
    private fun retenir(appel: Call): Call {
        enCours = appel
        if (coupe) appel.cancel()
        return appel
    }

    @Synchronized
    fun couper() {
        coupe = true
        enCours?.cancel()
    }
}
