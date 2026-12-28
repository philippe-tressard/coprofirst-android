// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session.audience

import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.session.Installation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La réponse à la question de la mesure d'audience, telle que GET /auth/me la sert (coprofirst#4226, #757). */
class ReponseMesureTest {
    private fun installation(contrat: String) = Installation("https://residence.test", "Les Glycines", contrat)

    private fun lue(refus: Boolean, champ: String = "", contrat: String = "4.37.0") = ReponseMesure.lue(
        Serializer.kotlinxSerializationJson.decodeFromString<UserRead>(
            FixturesProfil.MOI.replace("\"opt_out_telemetrie\": false", "\"opt_out_telemetrie\": $refus$champ"),
        ),
        installation(contrat),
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
        assertEquals(ReponseMesure.NON, lue(refus = true, ", \"telemetrie_a_demander\": false"))
        assertTrue(ReponseMesure.NON.refusee)
    }

    /** Une installation d'avant la question : le refus du Profil, seul. */
    @Test
    fun uneInstallationPlusAncienneGardeSonRefus() {
        assertEquals(ReponseMesure.OUI, lue(refus = false))
        assertEquals(ReponseMesure.NON, lue(refus = true))
    }

    /** #769 : « Non, anonyme » se coche et n'arrête pas l'envoi. */
    @Test
    fun leNonAnonymeLaissePartirLesPages() {
        val reponse = lue(refus = true, ", \"telemetrie_muette\": false", contrat = "4.38.0")
        assertEquals(ReponseMesure.ANONYME, reponse)
        assertEquals(false, reponse?.accepte)
        assertFalse(ReponseMesure.ANONYME.refusee)
        assertEquals(ReponseMesure.OUI, lue(refus = false, contrat = "4.38.0"))
    }

    /** #769 : un « Non » donné à l'ancien texte ne compte toujours rien, et ne se coche pas : il se redemande. */
    @Test
    fun unNonDAvantResteMuet() {
        val reponse = lue(refus = true, ", \"telemetrie_muette\": true", contrat = "4.38.0")
        assertEquals(ReponseMesure.MUETTE, reponse)
        assertNull(reponse?.accepte)
        assertTrue(ReponseMesure.MUETTE.refusee)
    }

    /** Un compte qui ne dit rien de son choix : la mesure reste fermée. */
    @Test
    fun unChoixNonDitResteInconnu() {
        val moi = Serializer.kotlinxSerializationJson.decodeFromString<UserRead>(FixturesProfil.MOI)
        assertNull(ReponseMesure.lue(moi.copy(optOutTelemetrie = null), installation("4.38.0")))
    }
}
