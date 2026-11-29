// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.ReponseNotification
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * #424 : une valeur d'énumération que le client ne connaît pas encore (une installation plus
 * récente en ajoute une) ne fait jamais échouer le décodage de la réponse ENTIÈRE. Le client
 * généré la lit comme sa valeur de repli (`enumUnknownDefaultCase`, client-api/build.gradle.kts),
 * pour toute énumération, requise comme facultative. Tout est inventé.
 */
class EnumerationsInconnuesTest {
    @Test
    fun uneValeurInconnueDUneEnumerationRequiseSeDecode() {
        val reponse = Serializer.kotlinxSerializationJson.decodeFromString(
            ReponseNotification.serializer(),
            """{"statut": "differe", "motif": "plus tard"}""",
        )
        assertFalse(reponse.statut.value in setOf("envoye", "jeton_perime", "refuse"))
    }
}
