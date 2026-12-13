// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.formats

import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.VersionLue
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * #552 (parité attendue : coprofirst-ios#603) : une seule règle pour un horodatage servi. La même chaîne lue
 * par un champ `date-time` du client et servie en texte (`FormatsDuSite.lire`) donne le même instant,
 * avec ou sans fuseau — sans fuseau, l'écart était d'une à deux heures (Paris contre UTC).
 */
class DeuxLecturesDesDatesTest {
    private val json = Serializer.kotlinxSerializationJson

    private fun parLeClient(iso: String) =
        json.decodeFromString<VersionLue>("""{"version": "1.0", "publiee_le": "$iso"}""").publieeLe.toInstant()

    @Test
    fun laMemeChaineDonneLeMemeInstant() {
        for (iso in listOf("2026-04-10T16:00:00", "2026-01-10T16:00:00.123456", "2026-04-10T16:00:00Z", "2026-04-10T16:00:00+02:00")) {
            assertEquals(iso, parLeClient(iso), FormatsDuSite.lire(iso))
        }
    }
}
