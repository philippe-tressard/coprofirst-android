// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.apercu.ServiceNoms
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Une fiche liée devenue celle d'un autre se confirme, avant l'envoi ou après lui (coprofirst#4386, coprofirst#4408, #825). */
@OptIn(ExperimentalCoroutinesApi::class)
class LienDeLaFicheTest {
    private val ouverte = RapprochementEnSaisie("Camille", "Exemple", parPrenom = true, enregistre = null, suivi = true)
        .enregistree(Identite(userId = 21, inscrit = "Camille EXEMPLE"))
    private val noms = object : ServiceNoms {
        override suspend fun nomAffiche(prenom: String?, nom: String?) = "$prenom ${nom?.uppercase()}"
    }
    private val envoyees = mutableListOf<RapprochementEnSaisie>()

    /** Le serveur garde le lien, et voit l'écart. */
    private fun enregistrer(saisie: RapprochementEnSaisie): RapprochementEnSaisie {
        envoyees += saisie
        return saisie.enregistree(Identite(userId = saisie.lien, inscrit = "Camille EXEMPLE".takeIf { saisie.lien == 21 }, lienARevoir = saisie.lien == 21))
    }

    private fun renommee(rapprocher: suspend (QuestionRapprochement) -> Rapprochement = { Rapprochement(userId = 31, inscrit = "Alix INVENTÉ", lienARevoir = it.lie == 21) }) =
        LienDeLaFiche(ouverte, rapprocher, noms).apply { saisir("Alix", "Inventé") }

    private fun TestScope.envoyer(lien: LienDeLaFiche) = async { lien.envoyer(null, ::enregistrer) }.also { runCurrent() }

    @Test
    fun revenirALaFicheNEnvoieRien() = runTest {
        val lien = renommee()
        val envoi = envoyer(lien)
        assertEquals("Alix INVENTÉ", lien.question)
        lien.trancher(garder = false)
        assertFalse(envoi.await())
        assertEquals(0, envoyees.size)
        assertNull(lien.question)
        assertNull("rien n'est enregistré : rien à dire", lien.resteLieA)
        lien.delier()
        assertTrue("déliée, elle part sans question", envoyer(lien).await())
        assertEquals(null to true, envoyees.single().lien to envoyees.single().retire)
    }

    /** La boîte se ferme, puis son verbe agit : c'est lui qui compte. */
    @Test
    fun garderLeLienEnvoieEtNeSeRedemandePas() = runTest {
        val lien = renommee()
        val envoi = envoyer(lien)
        lien.trancher(garder = false)
        lien.trancher(garder = true)
        assertTrue(envoi.await())
        assertEquals(21, envoyees.single().lien)
    }

    /** L'aide ne répond pas : quatre secondes, puis l'enregistrement part, et c'est lui qui révèle l'écart. */
    @Test
    fun lEnregistrementNAttendPasSansFin() = runTest {
        val lien = renommee { awaitCancellation() }
        val envoi = async { lien.envoyer(null, ::enregistrer) }
        testScheduler.advanceTimeBy(3_999)
        assertEquals(0, envoyees.size)
        testScheduler.advanceUntilIdle()
        assertEquals(4_000L, currentTime)
        assertEquals(1, envoyees.size)
        assertEquals("Alix INVENTÉ", lien.question)
        lien.trancher(garder = false)
        assertFalse("la feuille reste ouverte", envoi.await())
        assertEquals("Camille EXEMPLE", lien.resteLieA)
        lien.delier()
        assertNull(lien.resteLieA)
    }

    @Test
    fun uneAideRefuseeNeRetientRien() = runTest {
        val lien = renommee { throw ErreurService.Injoignable }
        envoyer(lien)
        assertEquals(1, envoyees.size)
        lien.trancher(garder = true)
        runCurrent()
        assertNull(lien.question)
    }
}
