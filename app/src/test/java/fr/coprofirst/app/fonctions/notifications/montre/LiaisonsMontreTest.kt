// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.montre

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.ReglagesEnMemoire
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.ClientHttp
import fr.coprofirst.app.session.AbonneSession
import fr.coprofirst.app.session.AbonnesSession
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LiaisonsMontreTest {
    private val adresse = "https://residence.exemple.test"
    private val session = SessionOuverte(Installation(adresse, "Les Tilleuls"), SessionsParHote(ClientHttp.partage))
    private val expire = Instant.parse("2026-12-17T10:00:00Z")

    /** Le Data Layer simulé : `panne`, Google Play services échoue ; `muet`, il ne répond jamais. */
    private class Canal(var jointe: Boolean = true, var panne: Boolean = false, var muet: Boolean = false) : CanalMontre {
        val transmis = mutableListOf<MessageLiaison>()
        override suspend fun montreJointe(): Boolean {
            repondre()
            return jointe
        }
        override suspend fun transmettre(message: MessageLiaison) {
            repondre()
            transmis += message
        }
        private suspend fun repondre() {
            if (muet) awaitCancellation()
            if (panne) throw IllegalStateException("API_UNAVAILABLE")
        }
    }

    private inner class Service(
        var renouvelable: Boolean = true,
        var retraitEchoue: Boolean = false,
        var refus: Boolean? = false,
        var refusIllisible: Boolean = false,
    ) : ServiceMontres {
        val gestes = mutableListOf<String>()
        override suspend fun emettre(session: SessionOuverte) = JetonDeMontre(7, "neuf", expire).also { gestes += "emettre" }
        override suspend fun renouveler(id: Int, session: SessionOuverte): JetonDeMontre {
            gestes += "renouveler $id"
            if (!renouvelable) throw ErreurService.Introuvable
            return JetonDeMontre(id, "renouvele", expire)
        }
        override suspend fun retirer(id: Int, session: SessionOuverte) {
            gestes += "retirer $id"
            if (retraitEchoue) throw ErreurService.SessionExpiree
        }
        override suspend fun refusMesure(session: SessionOuverte): Boolean? {
            gestes += "refus"
            if (refusIllisible) throw ErreurService.Injoignable
            return refus
        }
    }

    private val reglages = ReglagesEnMemoire()
    private val gardees = MontresGardees(reglages)
    private val canal = Canal()
    private val service = Service()
    private fun liaisons(actif: Boolean = true) = LiaisonsMontre({ canal }, service, gardees, actif)

    @Test
    fun eteinte_rienNePart() = runTest {
        liaisons(actif = false).residenceOuverte(session)
        gardees.garder(adresse, 3)
        liaisons(actif = false).residenceFermee(session)
        assertEquals(emptyList<String>(), service.gestes)
        assertEquals(emptyList<MessageLiaison>(), canal.transmis)
    }

    @Test
    fun eteinte_leCanalNEstMemePasCree() = runTest {
        var cree = false
        val eteinte = LiaisonsMontre({ cree = true; canal }, service, gardees, actif = false)
        eteinte.residenceOuverte(session)
        eteinte.residenceFermee(session)
        assertEquals(false, cree)
    }

    @Test
    fun uneSessionNeuvePourLaMemeResidence_laMemeMontre() = runTest {
        liaisons().residenceOuverte(session)
        // Le parcours crée une SessionOuverte NEUVE à chaque geste : seule l'adresse compte.
        val autre = SessionOuverte(Installation(adresse, "Les Tilleuls"), SessionsParHote(ClientHttp.partage))
        liaisons().residenceFermee(autre)
        assertEquals(listOf("emettre", "retirer 7"), service.gestes)
    }

    @Test
    fun sansMontreJointe_rienNeSeDemande() = runTest {
        canal.jointe = false
        liaisons().residenceOuverte(session)
        assertEquals(emptyList<String>(), service.gestes)
    }

    /** Sans montre joignable, Google Play services en panne : le téléphone se conduit comme avant #207. */
    @Test
    fun playServicesEnPanne_rienNeSeDemandeEtRienNeSeVoit() = runTest {
        canal.panne = true
        liaisons().residenceOuverte(session)
        gardees.garder(adresse, 3)
        liaisons().residenceFermee(session)
        // Le jeton se retire quand même au serveur, qui ne le sert plus à la montre ; rien ne se lève.
        assertEquals(listOf("retirer 3"), service.gestes)
        assertNull(gardees.id(adresse))
    }

    /** Google Play services ne répond pas : rien n'attend plus que la borne, et rien ne se lève. */
    @Test
    fun playServicesMuet_laSessionNAttendQueLaBorne() = runTest {
        canal.muet = true
        liaisons().residenceOuverte(session)
        assertEquals(LiaisonsMontre.BORNE_MS, currentTime)
        assertEquals(emptyList<String>(), service.gestes)
        gardees.garder(adresse, 3)
        liaisons().residenceFermee(session)
        assertEquals(2 * LiaisonsMontre.BORNE_MS, currentTime)
        assertNull(gardees.id(adresse))
    }

    /** Le point d'accroche commun : la liaison muette n'empêche pas l'abonné suivant d'être prévenu. */
    @Test
    fun playServicesMuet_lAbonneSuivantEstPrevenu() = runTest {
        canal.muet = true
        val prevenus = mutableListOf<String>()
        val suivant = object : AbonneSession {
            override suspend fun residenceOuverte(session: SessionOuverte) { prevenus += "ouverte" }
            override suspend fun residenceFermee(session: SessionOuverte) { prevenus += "fermee" }
        }
        val abonnes = AbonnesSession(listOf(liaisons(), suivant))
        abonnes.ouverte(session)
        gardees.garder(adresse, 3)
        abonnes.fermee(session)
        assertEquals(listOf("ouverte", "fermee"), prevenus)
    }

    /** La montre n'a pas reçu son jeton : rien ne se lève, la prochaine ouverture le renouvelle. */
    @Test
    fun transmissionEchouee_leJetonSeRenouvelleALaProchaineOuverture() = runTest {
        val enPanneALaTransmission = object : CanalMontre {
            override suspend fun montreJointe() = true
            override suspend fun transmettre(message: MessageLiaison) = throw IllegalStateException("TARGET_NODE_NOT_CONNECTED")
        }
        LiaisonsMontre({ enPanneALaTransmission }, service, gardees, actif = true).residenceOuverte(session)
        assertEquals(7, gardees.id(adresse))
        liaisons().residenceOuverte(session)
        assertEquals(listOf("emettre", "renouveler 7"), service.gestes)
    }

    @Test
    fun premiereOuverture_unJetonNeufPartAvecLaResidence() = runTest {
        liaisons().residenceOuverte(session)
        assertEquals(listOf("emettre"), service.gestes)
        assertEquals(7, gardees.id(adresse))
        assertEquals(listOf(MessageLiaison.Liaison(adresse, "Les Tilleuls", "neuf", expire.toString())), canal.transmis)
        // L'identifiant seul se garde, jamais le jeton.
        assertEquals(mapOf("montre:$adresse" to "7"), reglages.valeurs)
    }

    @Test
    fun montreDejaReliee_sonJetonSeRenouvelle() = runTest {
        gardees.garder(adresse, 3)
        liaisons().residenceOuverte(session)
        assertEquals(listOf("renouveler 3"), service.gestes)
        assertEquals("renouvele", (canal.transmis.single() as MessageLiaison.Liaison).jeton)
    }

    @Test
    fun montreInconnueDuServeur_unJetonNeufLaRemplace() = runTest {
        gardees.garder(adresse, 3)
        service.renouvelable = false
        liaisons().residenceOuverte(session)
        assertEquals(listOf("renouveler 3", "emettre"), service.gestes)
        assertEquals(7, gardees.id(adresse))
    }

    @Test
    fun fermeture_retireDuServeurEtEffaceLaMontre() = runTest {
        gardees.garder(adresse, 3)
        liaisons().residenceFermee(session)
        assertEquals(listOf("retirer 3"), service.gestes)
        assertEquals(listOf(MessageLiaison.Effacement(adresse)), canal.transmis)
        assertNull(gardees.id(adresse))
    }

    @Test
    fun fermeture_surSessionRefusee_laMontreSEffaceQuandMeme() = runTest {
        gardees.garder(adresse, 3)
        service.retraitEchoue = true
        liaisons().residenceFermee(session)
        assertEquals(listOf(MessageLiaison.Effacement(adresse)), canal.transmis)
        assertNull(gardees.id(adresse))
    }

    @Test
    fun fermetureSansMontreReliee_rienAFaire() = runTest {
        liaisons().residenceFermee(session)
        assertEquals(emptyList<String>(), service.gestes)
        assertEquals(emptyList<MessageLiaison>(), canal.transmis)
    }

    /**
     * #434 : sans contrat servi, la montre ne mesure pas, et le choix du compte ne se demande
     * même pas ; au plancher (coprofirst#3195 y est depuis #447), elle mesure si le compte ne
     * l'a pas refusée — un choix illisible vaut non.
     */
    @Test
    fun laMesureDeLaMontre_seulementAuPlancherEtSansRefus() = runTest {
        liaisons().residenceOuverte(session)
        assertFalse((canal.transmis.last() as MessageLiaison.Liaison).mesure)
        assertEquals(listOf("emettre"), service.gestes)

        val servie = SessionOuverte(
            Installation(adresse, "Les Tilleuls", versionContrat = VERSION_CONTRAT_PLANCHER),
            SessionsParHote(ClientHttp.partage),
        )
        liaisons().residenceOuverte(servie)
        assertTrue((canal.transmis.last() as MessageLiaison.Liaison).mesure)
        service.refus = true
        liaisons().residenceOuverte(servie)
        assertFalse((canal.transmis.last() as MessageLiaison.Liaison).mesure)
        service.refus = null
        liaisons().residenceOuverte(servie)
        assertFalse((canal.transmis.last() as MessageLiaison.Liaison).mesure)
        service.refus = false
        service.refusIllisible = true
        liaisons().residenceOuverte(servie)
        assertFalse((canal.transmis.last() as MessageLiaison.Liaison).mesure)
    }
}
