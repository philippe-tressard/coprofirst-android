// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le service réel, par le client GÉNÉRÉ, contre la résidence simulée : chaque réponse de
 * `FixturesMonLot` se lit comme une vraie (le garde-fou du bogue iOS du 05/11/2026), et
 * chaque geste part sur la bonne route.
 */
class ServiceMonLotTest {
    private val residence = ResidenceSimulee()
    private val serveur = serveurDe(residence)
    private val session = session(serveur)
    private val service = ServiceMonLotApi(session)

    private fun serveurDe(simulee: ResidenceSimulee) = MockWebServer().apply {
        dispatcher = repartiteur(repondre = simulee::repondre)
        start()
    }

    private fun session(serveur: MockWebServer) = SessionOuverte(
        Installation("https://residence.test", "Les Glycines"),
        SessionsParHote(OkHttpClient()),
        Dispatchers.Unconfined,
    ) { _: AdresseInstallation -> serveur.url("/api").toString() }

    /** Le compte relu par la résidence (`ContexteDeMenu.relireDroits`, #538) : le service ne le relit plus. */
    private val relire: suspend () -> UserRead? = { ServiceCompteApi(session).moiOuRien() }

    @After
    fun arreter() = serveur.close()

    @Test
    fun lesReponsesSeLisentParLesTypesGeneres() = runTest {
        val lots = service.mesLots()
        assertEquals(listOf(15, 417, 450), lots.map { it.id })
        assertEquals("Appartement – T3", lots[0].typeLu)
        assertEquals("2ème", lots[0].etageLu)
        assertEquals("Bâtiment A", lots[0].perimetres("situe_dans"))
        assertEquals(64.5, lots[0].superficie)
        assertEquals(listOf("vigik", "vigik", "vigik"), service.mesAcces(TypeAcces.Vigik).map { it.type })
        assertEquals(listOf("telecommande"), service.mesAcces(TypeAcces.Telecommande).map { it.type })
        assertEquals(listOf("vigik"), service.accesRecus().map { it.type })
        val baux = service.mesBaux()
        assertEquals(listOf("2025-09-01", "2023-02-15", "2021-03-01"), baux.map { it.dateEntree })
        assertEquals("Locataire DU LOT 15", baux[0].nomLocataire)
        assertEquals(listOf("cle"), baux[0].objets.map { it.type })
    }

    /**
     * #517 : depuis la v3.150.4, le serveur sert le type, la nature, le nom et l'étage d'un lot dans
     * la langue de la requête (coprofirst#3392, #3413). L'app les affiche tels que servis — aucune
     * table locale ne les remplace, aucun écran ne les compare (`scripts/test_libelles_servis.py`).
     */
    @Test
    fun lesLibellesDUnLotServisEnAnglaisSAffichentTelsQuels() = runTest {
        residence.mesLots = FixturesMonLot.MES_LOTS
            .replace("\"Appartement – T3\"", "\"Flat – T3\"").replace("\"2ème\"", "\"2nd floor\"")
            .replace("\"libelle_type_complet\": \"Cave\"", "\"libelle_type_complet\": \"Cellar\"").replace("\"SS 1\"", "\"Basement 1\"")
            .replace("\"Bât. A\"", "\"Block A\"").replace("Logement 21 (lot 15)", "Dwelling 21 (unit 15)")
        val lots = service.mesLots()
        // #526 : le bâtiment servi dans la langue de la requête, tel quel dans l'en-tête de la carte.
        assertEquals(listOf("Block A / Dwelling 21 (unit 15)", "Block A / Local à vélos (lot 417)", "Bât. B / Place 5 & 6 (lot 450)"), lots.map { it.intitule(parNumero(it)) })
        assertEquals(listOf("Flat – T3", "Cellar", "Parking"), lots.map { it.typeLu })
        assertEquals(listOf("2nd floor", "Basement 1", "SS 2"), lots.map { it.etageLu })
        residence.moi = FixturesMonLot.moiLocataire
        residence.locations = FixturesHistorique.LOCATIONS.replace("\"2ème\"", "\"2nd\"").replace("Appartement – T3", "Flat – T3")
        val lot = (service.mesLocations() as LocationsLues.Lues).enCours.first().lot
        assertEquals("Flat – T3", lot.typeLu)
        assertEquals("2nd", lot.etageLu)
    }

    /**
     * #672 (coprofirst#3959) : le nom courant et la mention du règlement se lisent ; blancs ou non servis, ils manquent.
     */
    @Test
    fun leNomCourantEtLaDesignationDuReglementSeLisent() = runTest {
        val (logement, cave) = service.mesLots()
        assertEquals("Local à vélos" to "Remise", cave.nomCourant to cave.designationReglement)
        assertEquals(null to null, logement.nomCourant to logement.designationReglement)
        residence.mesLots = FixturesMonLot.MES_LOTS.replace("\"nom_courant\": \"Local à vélos\"", "\"nom_courant\": \"  \"")
            .replace("\"designation_reglement\": \"Remise\"", "\"designation_reglement\": \"\"")
        val blanc = service.mesLots()[1]
        assertEquals(null to null, blanc.nomCourant to blanc.designationReglement)
    }

    /**
     * #675 (coprofirst#3975) : un lot se dit par son nom SERVI, dans la langue du lecteur, derrière son bâtiment s'il en a un ;
     * le nom ne se recompose jamais du type ou du numéro.
     */
    @Test
    fun leLotSeNommeParSonNomServi() = runTest {
        residence.mesLots = """
            [{"id": 11, "numero": "312", "type": "appartement", "batiment_nom": "Block A", "nom_du_lot": "Dwelling 321 (unit 312)"},
             {"id": 12, "numero": "490", "type": "parking", "numero_usage": "50", "nom_du_lot": "Space 50 (unit 490)"},
             {"id": 13, "numero": "417", "type": "cave", "batiment_nom": "Block B", "nom_du_lot": ""}]
        """
        val lots = service.mesLots()
        assertEquals(listOf("Block A / Dwelling 321 (unit 312)", "Space 50 (unit 490)", "Block B / Lot 417"), lots.map { it.intitule(parNumero(it)) })
        assertEquals(listOf("Block A / Dwelling 321 (unit 312)", "Space 50 (unit 490)"), lots.take(2).map { it.designation(parNumero(it)) })
    }

    /**
     * Un lot que le serveur ne nomme pas : l'app dit le bâtiment, « Lot 450 » et ce qu'est le lot, comme l'iOS (#675,
     * coprofirst-ios#783).
     */
    @Test
    fun unLotSansNomServiSeDitParSonNumero() = runTest {
        residence.mesLots = FixturesMonLot.MES_LOTS.replace(Regex("\"nom_du_lot\": \"[^\"]*\""), "\"nom_du_lot\": \"\"")
        val lots = service.mesLots()
        assertEquals(listOf("Bât. A / Lot 15", "Bât. A / Lot 417", "Bât. B / Lot 450"), lots.map { it.intitule(parNumero(it)) })
        assertEquals(listOf("Logement", "Local à vélos", "Parking").zip(lots) { quoi, lot -> lot.intitule(parNumero(lot)) + Separateur.point + quoi }, lots.map { it.designation(parNumero(it)) })
    }

    @Test
    fun lesDroitsSeLisentDansLeProfilServi() = runTest {
        assertTrue(DonneesMonLot.lire(service, DroitsOnglet(), relire).droits.conseil)
        residence.moi = FixturesMonLot.moiBailleur
        assertTrue(DonneesMonLot.lire(service, DroitsOnglet(), relire).droits.bailleur)
        residence.moi = FixturesMonLot.moiLocataire
        assertTrue(DonneesMonLot.lire(service, DroitsOnglet(), relire).droits.locataire)
        assertEquals("le compte se relit à chaque chargement, par la résidence seule", 3, residence.recues.count { it == "GET /api/auth/me" })
    }

    @Test
    fun lesGestesPartentSurLeursRoutes() = runTest {
        service.signalerPerdu(AccesDetenu(21, "TC-2048", "actif", "telecommande"))
        service.signalerPerdu(AccesDetenu(12, "A4F21C08", "actif", "vigik"))
        assertEquals("perdu", service.mesAcces(TypeAcces.Vigik).first { it.id == 12 }.statut)
        assertTrue(service.declarer(TypeAcces.Vigik, "IMPORT-1"))
        assertFalse(service.declarer(TypeAcces.Telecommande, "TC-7777"))
        service.demander(DemandeAcces(TypeAcces.Telecommande, 450, 2, "  "))
        assertEquals("le Vigik 13, chez le locataire du bail 3", 1, service.badgesDuBailleur.toutReprendre(3))
        assertEquals("rien n'est revenu", 0, service.badgesDuBailleur.toutReprendre(4))
        val gestes = residence.recues.filterNot { it.startsWith("GET") }
        assertEquals("PATCH /api/acces/telecommandes/21/perdu {\"raison\":\"\"}", gestes[0])
        assertTrue(gestes[1].startsWith("PATCH /api/acces/vigiks/12/perdu"))
        assertTrue(gestes[2], gestes[2].contains("\"type\":\"vigik\"") && gestes[2].contains("\"code\":\"IMPORT-1\""))
        // Un motif blanc ne part pas (un null ne s'envoie plus, #99).
        assertEquals("POST /api/acces/commandes {\"lot_id\":450,\"type\":\"telecommande\",\"quantite\":2}", gestes[4])
        assertTrue(gestes[5].startsWith("POST /api/bailleur/baux/3/recuperer-acces"))
    }

    /**
     * #676 (coprofirst#3974) : le locataire lit tous ses baux, terminés compris, chacun avec son lot, ses badges et son
     * inventaire ; ceux d'un même propriétaire portent la même clé, et un propriétaire sans compte n'a pas de nom.
     */
    @Test
    fun leLocataireLitTousSesBaux() = runTest {
        residence.moi = FixturesMonLot.moiLocataire
        val donnees = DonneesMonLot.lire(service, DroitsOnglet(), relire)
        val lues = donnees.locations as LocationsLues.Lues
        assertEquals(listOf(3, 5, 6) to listOf(2), lues.enCours.map { it.bail.id } to lues.termines.map { it.bail.id })
        assertEquals(listOf("u70", "u70", ""), lues.enCours.map { it.bailleurCle })
        assertEquals(listOf("Sacha EXEMPLE", "Sacha EXEMPLE", null), lues.enCours.map { it.nomBailleur })
        val premier = lues.enCours.first()
        assertEquals("Bât. A / Logement 21 (lot 15)", premier.lot.intitule(parNumero(premier.lot)))
        assertEquals(listOf("vigik.13") to listOf("Clé de la porte palière"), premier.badges.map { it.cle } to premier.bail.objets.map { it.libelle })
        assertNull("les notes du bailleur ne se servent pas au locataire", premier.bail.notes)
        assertEquals("2025-07-02", lues.termines.single().bail.dateSortieReelle)
        residence.locations = null
        assertTrue("« pas pu lire » n'est pas « aucun bail »", service.mesLocations() is LocationsLues.Illisibles)
    }

    /** Chaque lecteur a ses deux routes (#676). */
    @Test
    fun lHistoriqueSeLitParLesRoutesDeSonLecteur() = runTest {
        residence.bauxSupprimes = FixturesHistorique.SUPPRIMES
        LecteurDeBaux.entries.forEach { lecteur ->
            val historique = HistoriqueDesBaux(session, lecteur)
            assertEquals(listOf(null, "Dominique FICTIF"), historique.duBail(3).map { it.auteur })
            assertTrue(historique.duBail(3).last().precisions.single().endsWith("31/12/2026"))
            val supprime = historique.supprimes().single()
            assertEquals("Place 50 (lot 490)" to "Bail supprimé", supprime.lot to supprime.historique.single().texte)
        }
        assertEquals(
            listOf(
                "GET /api/bailleur/baux/3/historique", "GET /api/bailleur/baux-supprimes",
                "GET /api/bailleur/arrivants/3/historique", "GET /api/bailleur/baux-supprimes-du-conseil",
                "GET /api/bailleur/mes-locations/3/historique", "GET /api/bailleur/mes-locations-supprimees",
            ),
            residence.recues.distinct(),
        )
    }

    /** #667 : le bailleur lit les badges de ses baux en cours, en une fois ; l'échec se distingue de « aucun badge ». */
    @Test
    fun lesBadgesDesBauxDuBailleur() = runTest {
        val lus = service.badgesDuBailleur.badgesDesBaux() as BadgesDesBaux.Lus
        assertEquals(mapOf(3 to listOf("vigik.11", "vigik.12", "vigik.13"), 4 to emptyList()), lus.parBail.mapValues { (_, l) -> l.map { it.cle } })
        residence.badgesIllisibles = true
        assertEquals(BadgesDesBaux.Illisibles, service.badgesDuBailleur.badgesDesBaux())
    }

    /**
     * #681 : le bailleur remet et reprend par SES routes, sur un bail en cours ; chaque geste rend le nombre de badges qui ont
     * changé de main, un choix vide ne part pas, et le refus du serveur garde sa phrase.
     */
    @Test
    fun leBailleurRemetPuisReprendSesBadges() = runTest {
        val confies = service.badgesDuBailleur
        val baux = service.mesBaux().associateBy { it.id }
        assertEquals(listOf(true, false), listOf(3, 2).map { confies.decide(baux.getValue(it)) })
        val lus = confies.badges(3).associateBy { it.cle }
        assertEquals(listOf("vigik.11", "vigik.12"), lus.values.filter { it.recommande }.map { it.cle })
        assertTrue("d'un autre de ses lots, il se choisit", lus.getValue("telecommande.21").choisissable(baux.getValue(3)))
        assertEquals("Accès inactif", lus.getValue("vigik.13").motif)
        assertEquals(1, confies.remettre(3, listOf(lus.getValue("vigik.12"))))
        assertEquals("un badge qui n'est plus à lui est ignoré", 0, confies.remettre(3, listOf(lus.getValue("vigik.12").copy(id = 99))))
        assertEquals(1, confies.reprendre(3, listOf(lus.getValue("vigik.12"))))
        assertEquals("déjà revenu", 0, confies.reprendre(3, listOf(lus.getValue("vigik.12"))))
        assertTrue(runCatching { confies.reprendre(3, emptyList()) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals("« Auto » : les deux recommandés", 2, confies.affecterRecommandes(3))
        assertEquals("plus rien à remettre", 0, confies.affecterRecommandes(3))
        assertEquals(3, confies.historique(3).size)
        val gestes = residence.recues.filter { it.startsWith("POST") }
        assertEquals("POST /api/bailleur/baux/3/transferer-acces {\"vigik_ids\":[12],\"tc_ids\":[]}", gestes[0])
        assertEquals("POST /api/bailleur/baux/3/recuperer-acces {\"vigik_ids\":[12],\"tc_ids\":[]}", gestes[2])
        assertEquals(5, gestes.size)
        residence.refusAuBailleur = "Ce bail est terminé"
        val refus = runCatching { confies.remettre(3, listOf(lus.getValue("telecommande.21"))) }.exceptionOrNull()
        assertEquals("Ce bail est terminé", (refus as ErreurService.Refus).phraseServie)
    }

    /**
     * #632 (coprofirst#3777) : la personne extérieure se lit ; « Confier » ne s'offre
     * qu'à un badge que le serveur dit confiable, en main (ni perdu, ni
     * chez le locataire) ; confier part en PUT sans les champs vides, reprendre en DELETE.
     */
    @Test
    fun unBadgeSeConfiePuisSeReprend() = runTest {
        val lus = service.mesAcces(TypeAcces.Vigik).associateBy { it.id }
        assertEquals(PersonneExterieure("Infirmière", "Lucie EXEMPLE", "06 39 98 00 01", null), lus.getValue(11).personneExterieure)
        assertNull(lus.getValue(12).personneExterieure)
        assertEquals("le 13 est perdu, chez le locataire", listOf(11, 12), lus.values.filter { it.confiable }.map { it.id })
        service.confier(lus.getValue(12), PersonneExterieure(" Proche ", "Paul ESSAI", " ", "paul@exemple.test"))
        service.reprendre(lus.getValue(11))
        val gestes = residence.recues.filterNot { it.startsWith("GET") }
        assertEquals(
            "PUT /api/acces/vigik/12/personne-exterieure {\"fonction\":\"Proche\",\"nom\":\"Paul ESSAI\",\"courriel\":\"paul@exemple.test\"}",
            gestes[0],
        )
        assertEquals("DELETE /api/acces/vigik/11/personne-exterieure", gestes[1])
        val relus = service.mesAcces(TypeAcces.Vigik).associateBy { it.id }
        assertEquals("Paul ESSAI", relus.getValue(12).personneExterieure?.nom)
        assertNull(relus.getValue(11).personneExterieure)
    }

    /**
     * #748 (coprofirst#4181, contrat 4.29.0) : la fiche masquée garde son libellé servi et ne se corrige pas ; lisible, ou
     * servie sans le champ par une installation plus ancienne, elle se corrige.
     */
    @Test
    fun uneFicheMasqueeNeSeCorrigePas() = runTest {
        suspend fun servie(vigiks: String) = serveurDe(ResidenceSimulee(vigiksServis = vigiks))
            .use { ServiceMonLotApi(session(it)).mesAcces(TypeAcces.Vigik) }.first { it.id == 11 }
        val masquee = servie(FixturesPersonneMasquee.vigiks(FixturesPersonneMasquee.MASQUEE))
        assertEquals("Confié avant la vente", masquee.personneExterieure?.fonction)
        assertEquals("nom connu du conseil syndical", masquee.personneExterieure?.nom)
        assertNull(masquee.personneExterieure?.aCorriger)
        assertTrue("il se confie à un autre", masquee.confiable)
        val lucie = PersonneExterieure("Infirmière", "Lucie EXEMPLE", "06 39 98 00 01")
        assertEquals(lucie, servie(FixturesPersonneMasquee.vigiks(FixturesPersonneMasquee.LISIBLE)).personneExterieure?.aCorriger)
        assertFalse("le champ n'est pas servi", FixturesMonLot.MES_VIGIKS.contains("masquee"))
        assertEquals(lucie, servie(FixturesMonLot.MES_VIGIKS).personneExterieure?.aCorriger)
    }

    /**
     * coprofirst#3849 (coprofirst#3850) : la note du conseil pour l'occupant se lit sans ses blancs, une note
     * blanche n'en est pas une ; la date de modification et le lot se lisent ; non servis,
     * ils restent vides. Le commentaire du conseil, s'il était servi, n'entre jamais dans le modèle.
     */
    @Test
    fun laNoteDuConseilPourLOccupantSeLit() = runTest {
        val servis = FixturesMonLot.MES_VIGIKS.replace(
            "\"peut_confier\": true,\n",
            "\"peut_confier\": true, \"commentaire\": \"Voisin difficile\", \"exception_cs\": true,\n",
        )
        assertTrue("cette installation sert le commentaire", servis.contains("Voisin difficile"))
        val vigiks = serveurDe(ResidenceSimulee(vigiksServis = servis)).use { ServiceMonLotApi(session(it)).mesAcces(TypeAcces.Vigik) }
            .associateBy { it.id }
        assertEquals("Reprogrammé : il ouvre aussi le local vélos.", vigiks.getValue(11).noteOccupant)
        assertEquals("2026-12-20T16:45Z", vigiks.getValue(11).modifieLe)
        assertEquals("Logement 21 (lot 15)", vigiks.getValue(11).lotLibelle)
        assertNull("une note blanche ne se montre pas", vigiks.getValue(12).noteOccupant)
        assertNull(vigiks.getValue(12).modifieLe)
        assertNull("non servie", vigiks.getValue(13).noteOccupant)
        assertNull(vigiks.getValue(13).modifieLe)
        assertFalse("le commentaire reste au conseil", vigiks.values.any { it.toString().contains("Voisin difficile") })
        val telecommande = service.mesAcces(TypeAcces.Telecommande).single()
        assertEquals("À rapporter au gardien en fin de bail.", telecommande.noteOccupant)
        assertEquals("Place 5 & 6 (lot 450)", telecommande.lotLibelle)
    }

    /** « Chez le locataire » se dit au copropriétaire et au conseil, jamais au locataire lui-même. */
    @Test
    fun laRemiseAuLocataireNeSeDitPasAuLocataire() = runTest {
        assertTrue(DonneesMonLot.lire(service, DroitsOnglet(), relire).droits.montrerRemise)
        residence.moi = FixturesMonLot.moiBailleur
        assertTrue(DonneesMonLot.lire(service, DroitsOnglet(), relire).droits.montrerRemise)
        residence.moi = FixturesMonLot.moiLocataire
        assertFalse(DonneesMonLot.lire(service, DroitsOnglet(), relire).droits.montrerRemise)
    }

    /** Un refus du serveur s'affiche avec SA phrase. */
    @Test
    fun unRefusDitLaPhraseDuServeur() = runTest {
        val voisin = runCatching { service.demander(DemandeAcces(lotId = 999)) }.exceptionOrNull()
        assertEquals(ErreurService.Refus("Vous n'êtes pas associé à ce lot", 403), voisin)
        val deja = runCatching { service.declarer(TypeAcces.Vigik, "A4F21C07") }.exceptionOrNull()
        assertEquals(ErreurService.Refus("Vigik déjà enregistré sur votre compte", 409), deja)
    }

    /**
     * L'échec des lots ne bloque pas l'écran ; les baux suivent les droits. Le conseil ne lit ici que
     * SES baux de bailleur (`mes-baux`) — ceux de la résidence sont en Espace CS › Baux (coprofirst#3918, #656).
     */
    @Test
    fun lesDonneesSuiventCeQueLeCompteEst() = runTest {
        val conseil = DonneesMonLot.lire(service, DroitsOnglet(), relire)
        assertEquals(emptyList<Bail>(), conseil.baux)
        assertEquals(listOf("lots", "badges", "telecommandes", "fiche"), conseil.onglets.map { it.id })
        assertTrue(residence.recues.none { it.contains("/bailleur/") && it.contains("baux") })
        residence.moi = FixturesMonLot.moiConseilBailleur
        val conseilBailleur = DonneesMonLot.lire(service, DroitsOnglet(), relire)
        assertEquals(3, conseilBailleur.baux.size)
        assertEquals(listOf("lots", "badges", "telecommandes", "location", "fiche"), conseilBailleur.onglets.map { it.id })
        assertTrue(residence.recues.any { it.startsWith("GET /api/bailleur/mes-baux") })
        assertTrue(residence.recues.none { it.contains("baux-du-conseil") })
        residence.moi = FixturesMonLot.moiLocataire
        val locataire = DonneesMonLot.lire(service, DroitsOnglet(), relire)
        assertEquals(emptyList<Bail>(), locataire.baux)
        assertEquals(listOf(3, 5, 6), (locataire.locations as LocationsLues.Lues).enCours.map { it.bail.id })
        assertEquals(listOf("lots", "badges", "telecommandes", "fiche"), locataire.onglets.map { it.id })
        assertEquals(1, DonneesAcces.lire(service, locataire.droits).recus.size)
        assertEquals(0, DonneesAcces.lire(service, conseil.droits).recus.size)
        serveur.close()
        val horsLigne = DonneesMonLot.lire(service, DroitsOnglet(cs = true), relire)
        assertTrue(horsLigne.droits.conseil)
        assertEquals(ErreurService.Injoignable, horsLigne.erreurLots)
    }

    /** #712 : des baux refusés gardent leur erreur, et les lots se lisent quand même. */
    @Test
    fun desBauxRefusesNeSontPasAucunBail() = runTest {
        residence.moi = FixturesMonLot.moiBailleur
        assertNull(DonneesMonLot.lire(service, DroitsOnglet(), relire).erreurBaux)
        residence.mesBaux = null
        val lues = DonneesMonLot.lire(service, DroitsOnglet(), relire)
        assertNotNull(lues.erreurBaux)
        assertNull(lues.erreurLots)
        assertEquals(3, lues.lots.size)
        assertTrue("sans bail lu, aucun badge à demander", lues.badges is BadgesDesBaux.Lus)
    }

    /** Ce que l'écran donne d'un lot sans nom servi (`LotDuCompte.intitule()`), en français. */
    private fun parNumero(lot: LotDuCompte) = "Lot ${lot.numero}"
}
