// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.fonctions.monlot.FixturesBauxCS
import fr.coprofirst.app.fonctions.monlot.GroupesDeBaux
import fr.coprofirst.app.fonctions.monlot.ResidenceSimulee
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Espace CS › Baux (coprofirst#3918, #656), né des arrivants de #636 (coprofirst#3778, contrat 3.19.0) : le
 * conseil lit tous les baux de la résidence et enregistre le locataire qui emménage. Le service réel, par le
 * client GÉNÉRÉ et greffé, contre la résidence simulée : la porte de version, la liste du conseil (un bail sans
 * bailleur s'y lit), les lots de la résidence, et chaque geste sur sa route, au corps que le serveur attend.
 */
class ServiceBauxCSTest {
    private val residence = ResidenceSimulee()
    private val serveur = MockWebServer().apply {
        dispatcher = repartiteur(repondre = residence::repondre)
        start()
    }

    private fun session(contrat: String?) = SessionOuverte(
        Installation("https://residence.test", "Les Glycines", versionContrat = contrat),
        SessionsParHote(OkHttpClient()),
        Dispatchers.Unconfined,
    ) { _: AdresseInstallation -> serveur.url("/api").toString() }

    private val ouverte = session(VersionContrat.ARRIVANTS.toString())
    private val service = ServiceBauxCSApi(ouverte)

    @After
    fun arreter() = serveur.close()

    @Test
    fun laPorteNeSOuvreQuAuContratQuiLeSert() = runTest {
        assertTrue(service.arrivantsServis)
        assertFalse(ServiceBauxCSApi(session("3.18.0")).arrivantsServis)
        assertFalse(ServiceBauxCSApi(session(null)).arrivantsServis)
        // Fermée : le conseil lit toujours `tous-les-baux`, qui ne sert jamais un bail sans bailleur.
        val ferme = ServiceBauxCSApi(session("3.18.0")).baux()
        assertEquals(3, ferme.size)
        assertTrue(ferme.none { it.sansBailleur })
        assertTrue(residence.recues.any { it.startsWith("GET /api/bailleur/tous-les-baux") })
        assertTrue(residence.recues.none { it.contains("baux-du-conseil") })
    }

    @Test
    fun laListeDuConseilLitUnBailSansBailleur() = runTest {
        val baux = service.baux()
        assertEquals(4, baux.size)
        val arrivant = baux.single { it.sansBailleur }
        assertEquals("Camille EXEMPLE", arrivant.nomLocataire)
        assertEquals(417, arrivant.lotId)
        assertTrue(arrivant.enCours)
        assertTrue(residence.recues.none { it.contains("tous-les-baux") || it.contains("mes-baux") })
    }

    /** L'onglet lit les baux et les lots de la résidence ; des lots illisibles ne taisent que le nom d'un lot. */
    @Test
    fun lesDonneesDeLOngletPortentLesLotsDeLaResidence() = runTest {
        val donnees = DonneesBauxCS.lire(service)
        assertEquals(4, donnees.baux.size)
        assertEquals(listOf(15, 417, 450), donnees.lots.map { it.id })
        val sansLots = DonneesBauxCS.lire(
            object : ServiceBauxCS by service {
                override suspend fun tousLesLots() = throw ErreurService.Injoignable
            },
        )
        assertEquals(4, sansLots.baux.size)
        assertTrue(sansLots.lots.isEmpty())
    }

    @Test
    fun enregistrerCorrigerPuisTerminerUnArrivant() = runTest {
        assertEquals(listOf(15, 417, 450), service.tousLesLots().map { it.id })
        service.enregistrerArrivant(
            SaisieArrivant(
                lotIds = setOf(450, 15), locataire = IdentiteLocataire(" Nina ", "Essai", " "), dateEntree = LocalDate.of(2026, 12, 21),
                dateSortiePrevue = LocalDate.of(2027, 6, 30),
            ),
        )
        val crees = service.baux().filter { it.locataireNom == "Essai" }
        assertEquals(listOf(15, 450), crees.map { it.lotId })
        assertTrue(crees.all { it.sansBailleur && it.enCours })
        service.corrigerBail(crees[0].id, CorrectionBail(IdentiteLocataire("Nina", "Essai", "", "01 99 00 00 99"), null, "Une note"))
        service.terminerBail(crees[1].id, LocalDate.of(2026, 12, 31))
        val gestes = residence.recues.filterNot { it.startsWith("GET") }
        assertEquals(
            "POST /api/bailleur/arrivants {\"lot_ids\":[15,450],\"date_entree\":\"2026-12-21\",\"locataire_nom\":\"Essai\"," +
                "\"locataire_prenom\":\"Nina\",\"date_sortie_prevue\":\"2027-06-30\"}",
            gestes[0],
        )
        assertEquals(
            "PATCH /api/bailleur/arrivants/${crees[0].id} {\"locataire_nom\":\"Essai\",\"locataire_prenom\":\"Nina\"," +
                "\"locataire_telephone\":\"01 99 00 00 99\",\"notes\":\"Une note\",\"locataire_email\":null,\"date_sortie_prevue\":null}",
            gestes[1],
        )
        assertEquals("POST /api/bailleur/arrivants/${crees[1].id}/terminer {\"date_sortie_reelle\":\"2026-12-31\"}", gestes[2])
        val relus = service.baux().associateBy { it.id }
        assertEquals("termine", relus.getValue(crees[1].id).statut)
        assertEquals("Une note", relus.getValue(crees[0].id).notes)
    }

    /** La liste d'une installation 3.36.0, par le service réel : la personne et le droit du conseil se lisent. */
    private fun avecBadges(contrat: VersionContrat = VersionContrat.BADGES_DU_BAIL, essai: suspend (ServiceBauxCS, ResidenceSimulee) -> Unit) = runTest {
        val servie = ResidenceSimulee(bauxDuConseil = FixturesBauxCS.BAUX)
        serveur.dispatcher = repartiteur(repondre = servie::repondre)
        essai(ServiceBauxCSApi(session(contrat.toString())), servie)
    }

    /** Sous 3.36.0, ni badge offert ni personne servie : les baux se groupent comme avant, et se lisent (#661). */
    @Test
    fun uneInstallationPlusAncienneGardeSonRegroupement() = runTest {
        assertFalse(service.badgesServis)
        assertFalse(ServiceBauxCSApi(session("3.35.0")).badgesServis)
        val arrivant = service.baux().single { it.sansBailleur }
        assertEquals("ext_6", arrivant.cleLocataire)
        assertFalse(arrivant.accesParLeConseil)
    }

    @Test
    fun corrigerUnePersonneSuitSesAutresBauxMaisPasSonHomonyme() = avecBadges { service, servie ->
        val baux = service.baux()
        assertEquals(listOf(listOf(6, 7, 8), listOf(9)), GroupesDeBaux.parLocataire(baux).map { g -> g.baux.map { it.id } })
        assertEquals(listOf(7), autresBauxDeLaPersonne(baux, baux.first { it.id == 6 }).map { it.id })
        assertTrue("un compte fait foi", autresBauxDeLaPersonne(baux, baux.first { it.id == 9 }).isEmpty())
        val fini = baux.map { if (it.id == 7) it.copy(statut = "termine") else it }
        assertTrue("un bail terminé ne se corrige pas", autresBauxDeLaPersonne(fini, fini.first()).isEmpty())
        // L'identité seule : un courriel vidé s'efface, la sortie prévue et les notes de l'autre bail ne partent pas.
        service.corrigerPersonne(7, IdentiteLocataire("Camille", "Essai"))
        assertEquals(
            "PATCH /api/bailleur/arrivants/7 {\"locataire_nom\":\"Essai\",\"locataire_prenom\":\"Camille\"," +
                "\"locataire_email\":null,\"locataire_telephone\":null}",
            servie.recues.single { it.startsWith("PATCH") },
        )
        val corrige = service.baux().first { it.id == 7 }
        assertEquals("Essai" to null, corrige.locataireNom to corrige.locataireEmail)
    }

    @Test
    fun leConseilRemetPuisReprendLesBadgesDuLot() = avecBadges { service, servie ->
        assertTrue(service.badgesServis)
        val (vigik, telecommande, perdu) = service.badges(6)
        assertTrue(vigik.recommande && vigik.choisissable(6))
        assertTrue("remise à ce bail, elle se reprend", telecommande.choisissable(6))
        assertFalse("en main d'un autre bail", telecommande.choisissable(7))
        assertFalse(perdu.choisissable(6))
        assertEquals("Accès inactif", perdu.motif)
        // « Tout récupérer » : ce que CE bail détient, seul ; un badge perdu en main du locataire ne se coche pas, mais revient.
        assertTrue(telecommande.detenu(6))
        assertFalse("détenu au titre d'un autre bail", telecommande.detenu(7))
        assertTrue(perdu.copy(chezLocataire = true, bailId = 6).let { it.detenu(6) && !it.choisissable(6) })
        service.remettre(6, listOf(vigik))
        service.reprendre(6, listOf(telecommande))
        assertEquals(listOf(true, false), service.badges(6).take(2).map { it.chezLocataire })
        service.toutReprendre(6)
        assertTrue(service.badges(6).none { it.chezLocataire })
        val gestes = servie.recues.filter { it.startsWith("POST") }
        assertEquals("POST /api/bailleur/arrivants/6/remettre-acces {\"vigik_ids\":[5],\"tc_ids\":[]}", gestes[0])
        assertEquals("POST /api/bailleur/arrivants/6/rendre-acces {\"vigik_ids\":[],\"tc_ids\":[5]}", gestes[1])
        // Un choix vide se lirait « tous » : il ne part pas.
        assertTrue(runCatching { service.reprendre(6, emptyList()) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(3, servie.recues.count { it.startsWith("POST") })
    }

    @Test
    fun autoRemetLesRecommandesEtRienDAutre() = avecBadges { service, servie ->
        assertEquals(1, service.affecterRecommandes(6))
        assertEquals("plus rien à remettre", 0, service.affecterRecommandes(6))
        assertEquals(1, servie.recues.count { it.startsWith("POST") })
        // Un copropriétaire inscrit : le serveur refuse, sa phrase remonte.
        val refus = runCatching { service.toutReprendre(9) }.exceptionOrNull()
        assertEquals(ErreurService.Refus("Accès interdit", 403), refus)
    }

    @Test
    fun lHistoriqueDitQuiEtQuand() = avecBadges { service, _ ->
        val remises = service.historique(6)
        assertEquals(listOf(true, false, false), remises.map { it.remis })
        assertEquals(listOf("Dominique FICTIF", "Dominique FICTIF", null), remises.map { it.auteur })
        assertEquals(Instant.parse("2026-12-02T09:30:00Z"), remises[0].le)
    }

    /** #670 : une fois par personne — ses deux baux et son homonyme, une même clé —, au groupe seulement si on le coche. */
    @Test
    fun leMessageDeBienvenueSePublieUneFoisParPersonne() = avecBadges(VersionContrat.BIENVENUE) { service, servie ->
        assertTrue(service.bienvenueServie)
        assertEquals(listOf(6, 7, 8), service.baux().filter(::aAccueillir).map { it.id })
        assertFalse(service.publierBienvenue(6, auGroupe = false))
        assertEquals("POST /api/bailleur/arrivants/6/bienvenue {\"partager_whatsapp\":false}", servie.recues.last())
        assertTrue(service.baux().none(::aAccueillir))
        val refus = runCatching { service.publierBienvenue(7, auGroupe = true) }.exceptionOrNull()
        assertEquals(ErreurService.Refus("Le message de bienvenue de ce locataire a déjà été publié.", 409), refus)
    }

    /** La case cochée n'est pas l'envoi : la diffusion éteinte, le serveur dit que rien n'est parti au groupe. */
    @Test
    fun leGroupeNeRecoitQueSiLaDiffusionEstAllumee() = avecBadges(VersionContrat.BIENVENUE) { service, servie ->
        servie.diffusionAuGroupe = false
        assertFalse(service.publierBienvenue(6, auGroupe = true))
        assertEquals("POST /api/bailleur/arrivants/6/bienvenue {\"partager_whatsapp\":true}", servie.recues.last())
    }

    @Test
    fun leMessageDeBienvenueNeSOffreNiSansNomNiSurUnBailFiniNiAvantSaVersion() = avecBadges { service, _ ->
        assertFalse(service.bienvenueServie)
        val bail = service.baux().first { it.id == 6 }
        assertTrue(aAccueillir(bail))
        assertFalse(aAccueillir(bail.copy(statut = "termine")))
        assertFalse(aAccueillir(bail.copy(locataireNomServi = " ")))
    }

    @Test
    fun unNomAbsentSeDitParLaPhraseDuServeur() = runTest {
        val refus = runCatching { service.enregistrerArrivant(SaisieArrivant(lotIds = setOf(15), dateEntree = LocalDate.of(2026, 12, 21))) }
            .exceptionOrNull()
        assertEquals(ErreurService.Refus("Le nom du locataire est requis", 422), refus)
    }

    @Test
    fun laSaisieExigeUnLotEtUnNom() {
        val entree = LocalDate.of(2026, 12, 21)
        assertFalse(SaisieArrivant(dateEntree = entree).complete)
        assertFalse(SaisieArrivant(lotIds = setOf(1), dateEntree = entree).complete)
        assertFalse(SaisieArrivant(lotIds = setOf(1), locataire = IdentiteLocataire(nom = "  "), dateEntree = entree).complete)
        val saisie = SaisieArrivant(locataire = IdentiteLocataire(nom = "Essai"), dateEntree = entree).avecLot(2, true).avecLot(3, true).avecLot(2, false)
        assertEquals(setOf(3), saisie.lotIds)
        assertTrue(saisie.complete)
    }
}
