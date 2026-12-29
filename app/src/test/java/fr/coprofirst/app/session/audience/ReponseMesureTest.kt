// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session.audience

import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La réponse à la question de la mesure d'audience, telle que GET /auth/me la sert (coprofirst#4226, #757). */
class ReponseMesureTest {
    private fun lue(refus: Boolean, champ: String = "") = ReponseMesure.lue(
        Serializer.kotlinxSerializationJson.decodeFromString<UserRead>(
            FixturesProfil.MOI.replace("\"opt_out_telemetrie\": false", "\"opt_out_telemetrie\": $refus$champ"),
        ),
    )

    /** Le serveur sert « refus » tant que le compte n'a pas répondu : ce n'en est pas un. */
    @Test
    fun sansReponseLEnvoiContinueMalgreLeRefusServi() {
        val reponse = lue(refus = true, ", \"telemetrie_a_demander\": true")
        assertEquals(ReponseMesure.AUCUNE, reponse)
        assertFalse(ReponseMesure.AUCUNE.refusee)
    }

    @Test
    fun laReponseDonneeSeLit() {
        assertEquals(ReponseMesure.OUI, lue(refus = false, ", \"telemetrie_a_demander\": false"))
        assertEquals(ReponseMesure.ANONYME, lue(refus = true, ", \"telemetrie_a_demander\": false"))
    }

    /** #769 : « Non, anonyme » se coche et n'arrête pas l'envoi. */
    @Test
    fun leNonAnonymeLaissePartirLesPages() {
        val reponse = lue(refus = true, ", \"telemetrie_muette\": false")
        assertEquals(ReponseMesure.ANONYME, reponse)
        assertEquals(false, reponse?.accepte)
        assertFalse(ReponseMesure.ANONYME.refusee)
        assertEquals(ReponseMesure.OUI, lue(refus = false))
    }

    /** #769 : un « Non » donné à l'ancien texte ne compte toujours rien, et ne se coche pas : il se redemande. */
    @Test
    fun unNonDAvantResteMuet() {
        val reponse = lue(refus = true, ", \"telemetrie_muette\": true")
        assertEquals(ReponseMesure.MUETTE, reponse)
        assertNull(reponse?.accepte)
        assertTrue(ReponseMesure.MUETTE.refusee)
    }

    /** Un compte qui ne dit rien de son choix : la mesure reste fermée. */
    @Test
    fun unChoixNonDitResteInconnu() {
        val moi = Serializer.kotlinxSerializationJson.decodeFromString<UserRead>(FixturesProfil.MOI)
        assertNull(ReponseMesure.lue(moi.copy(optOutTelemetrie = null)))
    }
}
