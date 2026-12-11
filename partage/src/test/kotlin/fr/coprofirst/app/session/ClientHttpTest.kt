// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.app.commun.LangueDeLInterface
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * #479 : chaque requête dit au serveur la langue de l'interface (`Accept-Language`) — un compte
 * qui n'a rien choisi reçoit ses refus dans la langue de son appareil (coprofirst#3301), et
 * l'en-tête suit la langue appliquée quand elle change, sans reconstruire le client.
 */
class ClientHttpTest {
    private val serveur = MockWebServer().apply { start() }

    @After
    fun arreter() {
        serveur.close()
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
    }

    private fun enteteEnvoye(): String? {
        serveur.enqueue(MockResponse.Builder().code(204).build())
        ClientHttp.partage.newCall(Request.Builder().url(serveur.url("/api/langue")).build()).execute().close()
        return serveur.takeRequest().headers["Accept-Language"]
    }

    @Test
    fun laLangueDeLInterfacePartAvecChaqueRequete() {
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        assertEquals("en-GB", enteteEnvoye())
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        assertEquals("fr-FR", enteteEnvoye())
    }
}
