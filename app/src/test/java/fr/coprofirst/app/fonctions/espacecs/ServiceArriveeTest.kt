// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.PhraseAvis
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.arrivee.ArriveeDeclaree
import fr.coprofirst.app.commun.arrivee.ArriveeDuCompte
import fr.coprofirst.app.commun.arrivee.ArriveesSimulees
import fr.coprofirst.app.commun.arrivee.QuestionsDArrivee
import fr.coprofirst.app.commun.arrivee.SaisieArrivee
import fr.coprofirst.app.commun.arrivee.ServiceArrivees
import fr.coprofirst.app.commun.arrivee.ServiceArriveesApi
import fr.coprofirst.app.commun.arrivee.ServiceMonArriveeApi
import fr.coprofirst.app.commun.validations.AccueilArrivant
import fr.coprofirst.app.commun.validations.EtatValidations
import fr.coprofirst.app.commun.validations.ServiceValidationsApi
import fr.coprofirst.app.commun.validations.file
import fr.coprofirst.app.session.ErreurService
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * L'arrivée ou l'achat déclaré (#737) contre la résidence simulée, par le client GÉNÉRÉ : ce que la personne envoie et
 * efface, ce que le conseil complète, traite et rattache.
 */
class ServiceArriveeTest {
    private val banc = ServeurCS()
    private val residence = banc.residence
    private val proprietaire = QuestionsDArrivee.de("copropriétaire_résident")
    private val service = ServiceArriveesApi(banc.session)

    private fun gestes() = residence.recues.filterNot { it.startsWith("GET") }

    @After
    fun arreter() = banc.close()

    @Test
    fun laPersonneRepondPuisEfface() = runTest {
        val mienne = ServiceMonArriveeApi(banc.session)
        assertFalse(mienne.lire().renseignee)
        val rendue = mienne.enregistrer(SaisieArrivee(emmenage = true, achat = false).envoyee(proprietaire, avecSociete = false))
        assertEquals(listOf(true, true, false), listOf(rendue.renseignee, rendue.emmenage, rendue.achat))
        assertFalse(mienne.enregistrer(SaisieArrivee().envoyee(proprietaire, avecSociete = false)).renseignee)
        assertEquals(
            listOf("PUT /api/auth/mon-arrivee {\"emmenage\":true,\"achat\":false,\"biens\":[]}", "PUT /api/auth/mon-arrivee {\"biens\":[]}"),
            gestes(),
        )
    }

    @Test
    fun leConseilLitCompleteEtTraite() = runTest {
        residence.arrivees.poser(31, ArriveesSimulees.ACHAT)
        val lue = service.lire(31)
        assertEquals(listOf(listOf(45), emptyList()), lue.biens.map { bien -> bien.lots.map { it.id } })
        assertEquals("Logement 31 (lot 12)" to "SCI EXEMPLE", lue.lotsDeSociete.single().let { it.nomDuLot to it.nomDuFichier })
        assertFalse(service.traiter(31, 1).traitee)
        assertTrue(service.traiter(31, null).traitee)
        assertEquals(
            listOf("POST /api/admin/utilisateurs/31/arrivee/traiter {\"bien_id\":1}", "POST /api/admin/utilisateurs/31/arrivee/traiter {}"),
            gestes(),
        )
    }

    /** La personne a répondu depuis : le refus se dit, et ce sont ses nouvelles réponses qui se lisent ensuite. */
    @Test
    fun completerSurDesReponsesPerimeesEstRefuse() = runTest {
        residence.arrivees.poser(31, ArriveesSimulees.ACHAT)
        val chargeur = Chargeur<ArriveeDeclaree>().apply { etat = EtatChargement.Pret(service.lire(31)) }
        val arrivee = ArriveeDuCompte(service, 31, proprietaire, chargeur)
        val lue = requireNotNull(arrivee.lue)
        residence.arrivees.poser(31, """{"renseignee": true, "emmenage": false, "achat": false}""")
        val refus = runCatching { arrivee.completer(SaisieArrivee.de(lue).envoyee(proprietaire, avecSociete = true), lue.version) }.exceptionOrNull()
        assertEquals(ArriveesSimulees.REFUS_VERSION, (refus as? ErreurService.Refus)?.phraseServie)
        assertEquals(false, arrivee.lue?.achat)
        arrivee.completer(SaisieArrivee(achat = true).envoyee(proprietaire, avecSociete = true), requireNotNull(arrivee.lue).version)
        assertEquals(true, arrivee.lue?.achat)
    }

    /** Aucun lot de la société n'est retenu d'avance, et une case qui ne se voit plus ne part pas. */
    @Test
    fun seulsLesLotsCochesEtVisiblesSeRattachent() = runTest {
        residence.arrivees.poser(31, ArriveesSimulees.ACHAT)
        val chargeur = Chargeur<ArriveeDeclaree>().apply { etat = EtatChargement.Pret(service.lire(31)) }
        val arrivee = ArriveeDuCompte(service, 31, proprietaire, chargeur)
        assertTrue(arrivee.retenus.isEmpty())
        arrivee.retenir(81, true)
        arrivee.retenir(99, true)
        assertEquals(setOf(81), arrivee.retenus)
        arrivee.rattacher()
        assertEquals("POST /api/admin/utilisateurs/31/societe/confirmer {\"import_ids\":[81]}", gestes().single())
        assertTrue(arrivee.lue?.lotsDeSociete.orEmpty().isEmpty())
        assertTrue(arrivee.retenus.isEmpty())
    }

    /** « Relisez-les » : le refus se dit, la liste se relit sur place, un lot encore proposé garde sa case, et le nouvel essai passe. */
    @Test
    fun desLotsDeSocietePerimesSeRelisent() = runTest {
        residence.arrivees.poser(31, ArriveesSimulees.ACHAT)
        val chargeur = Chargeur<ArriveeDeclaree>().apply { etat = EtatChargement.Pret(service.lire(31)) }
        val arrivee = ArriveeDuCompte(service, 31, proprietaire, chargeur)
        arrivee.retenir(81, true)
        residence.arrivees.lotsRemplacants = """[{"import_id": 81, "nom_du_fichier": "SCI EXEMPLE", "nom_du_lot": "Logement 31 (lot 12)"},
            {"import_id": 82, "nom_du_fichier": "SCI EXEMPLE", "nom_du_lot": "Cave (lot 47)"}]"""
        val refus = runCatching { arrivee.rattacher() }.exceptionOrNull()
        assertEquals(ArriveesSimulees.REFUS_SOCIETE, (refus as? ErreurService.Refus)?.phraseServie)
        assertEquals(listOf(81, 82), arrivee.lue?.lotsDeSociete?.map { it.ligne })
        assertEquals(setOf(81), arrivee.retenus)
        arrivee.rattacher()
        assertEquals(listOf(82), arrivee.lue?.lotsDeSociete?.map { it.ligne })
    }

    /** Une panne ne dit rien de la liste : rien ne se relit, et les cases restent. */
    @Test
    fun unePanneNeRelitRien() = runTest {
        residence.arrivees.poser(31, ArriveesSimulees.ACHAT)
        val enPanne = object : ServiceArrivees by service {
            override suspend fun confirmerSociete(compte: Int, lignes: Collection<Int>): ArriveeDeclaree = throw ErreurService.Injoignable
        }
        val chargeur = Chargeur<ArriveeDeclaree>().apply { etat = EtatChargement.Pret(service.lire(31)) }
        val arrivee = ArriveeDuCompte(enPanne, 31, proprietaire, chargeur)
        arrivee.retenir(81, true)
        val avant = residence.recues.size
        assertEquals(ErreurService.Injoignable, runCatching { arrivee.rattacher() }.exceptionOrNull())
        assertEquals("rien n'est relu", avant, residence.recues.size)
        assertEquals(setOf(81), arrivee.retenus)
    }

    /** Valider, puis rattacher, puis accueillir ; un rattachement manqué se dit et n'arrête pas l'accueil. */
    @Test
    fun leRattachementSuitLaValidationSansLArreter() = runTest {
        val validations = ServiceValidationsApi(banc.session)
        val etat = EtatValidations(validations, validations.file())
        val annonce = etat.valider(etat.comptes.first(), AccueilArrivant("", ""), { "Accueil envoyé." }) {
            assertTrue(residence.recues.none { it.contains("accueil-arrivant") })
            PhraseAvis("Lots non rattachés.", TonAvis.Avertissement)
        }
        assertEquals("Compte activé — 1 lot rattaché. Lots non rattachés. Accueil envoyé.", annonce?.texte)
        assertEquals(TonAvis.Avertissement, annonce?.ton)
        assertTrue(gestes().last().contains("accueil-arrivant"))
    }

    /** Le bail d'un locataire inscrit se prépare de ce qu'il a déclaré : son compte, son entrée, le lot choisi. */
    @Test
    fun leBailReprendCeQueLeLocataireADeclare() = runTest {
        residence.arrivees.poser(31, ArriveesSimulees.BAIL)
        val bail = ServiceBauxCSApi(banc.session).preparer(BailAPreparer(31, 15))
        assertEquals(SaisieArrivant(lotIds = setOf(15), dateEntree = LocalDate.of(2026, 12, 15), compte = CompteLocataire(31, "Sacha EXEMPLE")), bail)
        assertTrue("un compte dispense du nom", bail.complete)
        residence.arrivees.lectureEnEchec = 500
        assertNotNull(runCatching { ServiceBauxCSApi(banc.session).preparer(BailAPreparer(31, 15)) }.exceptionOrNull() as? ErreurService)
    }

    @Test
    fun laDemandeDeBailVoyageParSesIdentifiants() {
        listOf(BailAPreparer(31, 15), BailAPreparer(31, null)).forEach { assertEquals(it, BailAPreparer.deCle(it.cle)) }
        assertNull(BailAPreparer.deCle("lot.12"))
    }
}
