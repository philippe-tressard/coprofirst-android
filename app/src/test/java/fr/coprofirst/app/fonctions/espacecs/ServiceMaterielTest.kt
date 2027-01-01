// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.relireSiRefuse
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDate

/** « Matériel & clés » (coprofirst#4362, #814), par le client GÉNÉRÉ : ce qui se lit, ce que la carte en fait, et ce qui part au serveur. */
class ServiceMaterielTest {
    private val banc = ServeurCS(VersionContrat.PLANCHER.toString())
    private val service = ServiceMaterielApi(banc.session)

    private suspend fun objet(id: Int) = service.tout().first { it.id == id }

    private fun recue() = banc.residence.recues.last()

    @After
    fun arreter() = banc.close()

    /** L'app peut être tuée pendant que l'appareil photo est devant : ce qui est ouvert et saisi se garde en entier, imbriqué compris. */
    @Test
    fun ceQuiEstSaisiSurvitALAppareilPhoto() = runTest {
        val cle = objet(1)
        val saisie = SaisieObjet.de(cle).let { it.copy(ouvre = it.ouvre + "bat:1", photos = it.photos + "/uploads/materiel/nouvelle.jpg") }
        val garde = listOf(
            saisie, saisie.suivante(), FiltresMateriel("toit", ObjetRead.Nature.CLE, SuiviObjet.EnMain), RetourSaisi.propose(LocalDate.of(2026, 12, 30)),
            FeuilleMateriel.Ajouter, FeuilleMateriel.Corriger(4), FeuilleMateriel.Confier(4, null), FeuilleMateriel.ChangerDate(4, 9), FeuilleMateriel.Reapprovisionner(6),
        )
        val octets = ByteArrayOutputStream().also { flux -> ObjectOutputStream(flux).use { sortie -> garde.forEach(sortie::writeObject) } }.toByteArray()
        assertEquals(garde, ObjectInputStream(octets.inputStream()).use { lu -> garde.map { lu.readObject() } })
    }

    @Test
    fun laRechercheEtLesFiltresSeCumulent() = runTest {
        val tous = service.tout()
        fun retenus(f: FiltresMateriel) = tous.filter(f::retient).map { it.repere }
        assertEquals(listOf("C-04", "C-05", "M-02", "M-03", "C-01"), retenus(FiltresMateriel()))
        assertEquals("sans accent ni casse, sur le nom", listOf("M-03"), retenus(FiltresMateriel("echelle")))
        assertEquals("sur le rangement", listOf("M-02", "M-03"), retenus(FiltresMateriel("vélos")))
        assertEquals("sur qui l'a", listOf("C-05"), retenus(FiltresMateriel("ascenseurs")))
        assertEquals("sur ce qu'elle ouvre et sa note", listOf("C-04"), retenus(FiltresMateriel("batiment plate")))
        assertEquals(listOf("C-05"), retenus(FiltresMateriel(suivi = SuiviObjet.EnMain)))
        assertEquals(listOf("C-05"), retenus(FiltresMateriel(suivi = SuiviObjet.EnRetard)))
        assertEquals(listOf("M-03"), retenus(FiltresMateriel(suivi = SuiviObjet.AVerifier)))
        assertEquals(listOf("M-02"), retenus(FiltresMateriel(suivi = SuiviObjet.ARegler)))
        assertEquals(emptyList<String>(), retenus(FiltresMateriel(nature = ObjetRead.Nature.CLE, suivi = SuiviObjet.ARegler)))
        assertFalse(FiltresMateriel("  ").actifs)
        assertTrue(FiltresMateriel(suivi = SuiviObjet.EnMain).actifs)
    }

    @Test
    fun lesPastillesDisentLEtatServi() = runTest {
        assertEquals(listOf(PastilleObjet.Etat(R.string.materiel_a_sa_place, "badge-green"), PastilleObjet.Servie("Bâtiment 2")), objet(1).pastilles())
        val trousseau = objet(2)
        assertEquals(listOf(PastilleObjet.Place(2, 3, "badge-green"), PastilleObjet.Etat(R.string.materiel_en_retard, "badge-red")), trousseau.pastilles())
        assertEquals(PastilleObjet.Etat(R.string.materiel_en_panne, "badge-orange"), objet(3).pastilles().single())
        assertEquals(PastilleObjet.Etat(R.string.fiches_a_verifier, "badge-yellow"), objet(4).pastilles().last())
        assertEquals("une fiche archivée ne se vérifie plus", 1, objet(4).copy(archivee = true).pastilles().size)
        assertEquals(PastilleObjet.Place(2, 3, "badge-gray"), trousseau.copy(etat = ObjetRead.Etat.EN_PANNE).pastilles()[1])
        val inconnu = objet(1).copy(etat = ObjetRead.Etat.UNKNOWN_DEFAULT_OPEN_API).pastilles().first()
        assertTrue("un état né après cette version se dit sans son code", inconnu is PastilleObjet.Servie && inconnu.badge == PastilleObjet.GRIS)
    }

    /** #831 : un type et un état nés après cette version se lisent, sans les gestes du prêt, que le serveur refuserait. */
    @Test
    fun unTypeInconnuSeLitEtNeSePretePas() = runTest {
        banc.residence.materiel.poser(FixturesMateriel.AVEC_UN_TYPE_INCONNU)
        assertEquals("les autres fiches se lisent aussi", 6, service.tout().size)
        val inconnu = objet(6)
        assertEquals(ObjetRead.Nature.UNKNOWN_DEFAULT_OPEN_API to ObjetRead.Etat.UNKNOWN_DEFAULT_OPEN_API, inconnu.nature to inconnu.etat)
        assertEquals(200, inconnu.disponibles)
        assertFalse("ni « Je prends », ni « Confier à… », ni « Introuvable »", inconnu.sePrete)
        assertFalse(inconnu.aPrendre)
        assertTrue(objet(1).sePrete && objet(4).sePrete)
    }

    /** #831 : corriger la note d'un stock n'y remet pas ce qu'un autre a pris entre-temps. */
    @Test
    fun laQuantiteNePartQueSiElleAChange() = runTest {
        banc.residence.materiel.poser(FixturesMateriel.AVEC_UN_TYPE_INCONNU)
        val depart = SaisieObjet.de(objet(6))
        assertTrue("deux cents pièces : le serveur en est juge", depart.complete)
        assertTrue(depart.copy(quantite = "0").complete)
        service.corriger(6, depart.copy(note = "Culot E27").aCorriger())
        assertFalse(recue(), "quantite" in recue())
        service.corriger(6, depart.copy(quantite = "12").aCorriger())
        assertTrue(recue(), "\"quantite\":12" in recue())
        val cle = SaisieObjet.de(objet(1))
        assertFalse("une clé garde ses bornes", cle.copy(quantite = "0").complete || cle.copy(quantite = "100").complete)
    }

    @Test
    fun unSeulGestePleinParCarte() = runTest {
        val trousseau = objet(2)
        assertNull("il en reste à sa place : on prend", trousseau.enTete)
        assertEquals("plus rien à sa place : on rend celui qui est sorti", 51, trousseau.copy(disponibles = 0).enTete?.id)
        val pris = service.prendre(2, null)
        assertEquals("le mien passe avant", pris.lemien?.id, pris.enTete?.id)
        assertTrue(objet(1).aPrendre)
        assertFalse("en panne, il ne se prend pas d'un appui", objet(3).aPrendre)
    }

    @Test
    fun onPrendOnRendEtLObjetRevientTelQuIlEstDevenu() = runTest {
        val pris = service.prendre(1, null)
        assertEquals("POST /api/materiel/1/prendre {\"sans_retour\":false}", recue())
        assertEquals(ObjetRead.Etat.SORTI to true, pris.etat to pris.enMain.single().moi)
        val mien = requireNotNull(pris.lemien)
        assertEquals(LocalDate.parse(MaterielSimule.RETOUR), mien.retourPrevu)
        assertNull("une garde permanente part à null, écrit", service.changerRetour(mien.id, null).lemien?.retourPrevu)
        assertEquals("PATCH /api/materiel/prets/${mien.id} {\"retour_prevu\":null}", recue())
        assertEquals(ObjetRead.Etat.DISPONIBLE, service.rendre(mien.id).etat)
        assertEquals(listOf("Alix DEMO"), service.historique(1).map { it.nom })
    }

    /** #839 : qui a enregistré la fin d'un emprunt ne se dit que si c'est un autre, et si son compte existe encore. */
    @Test
    fun leRetourNeNommeQuUnAutreQueLEmprunteur() = runTest {
        val mien = requireNotNull(service.prendre(1, null).lemien)
        service.rendre(mien.id)
        val rendu = service.historique(1).single()
        assertNull("rendu par l'emprunteur", rendu.renduParUnAutre)
        assertEquals("rendu par un autre", "Alix DEMO", rendu.copy(nom = "Camille EXEMPLE").renduParUnAutre)
        assertNull("le compte n'existe plus", rendu.copy(nom = "Camille EXEMPLE", renduParNom = null).renduParUnAutre)
        service.perdre(2, 51)
        assertEquals("perdu, noté par un autre", listOf(true to "Alix DEMO"), service.historique(2).map { it.perdu to it.renduParUnAutre })
    }

    @Test
    fun onConfieAUneSeuleDesTrois() = runTest {
        val retour = RetourSaisi(LocalDate.of(2027, 1, 9))
        val personne = PersonneExterieure("Gardien", "Paul ESSAI", "01 99 00 00 02", null)
        fun saisie(genre: GenreDeDetenteur, quand: RetourSaisi = retour) = SaisieRemise(genre, compte = 11, prestataire = 21, personne, quand)
        service.confier(1, saisie(GenreDeDetenteur.Personne).aEnvoyer(null))
        assertEquals(
            "POST /api/materiel/1/confier {\"retour_prevu\":\"2027-01-09\",\"sans_retour\":false," +
                "\"personne_exterieure\":{\"fonction\":\"Gardien\",\"nom\":\"Paul ESSAI\",\"telephone\":\"01 99 00 00 02\"}}",
            recue(),
        )
        service.confier(2, saisie(GenreDeDetenteur.Compte, RetourSaisi(permanent = true)).aEnvoyer(51))
        assertEquals("POST /api/materiel/2/confier {\"sans_retour\":true,\"detention_id\":51,\"utilisateur_id\":11}", recue())
        service.confier(2, saisie(GenreDeDetenteur.Prestataire).aEnvoyer(null))
        assertTrue(recue(), recue().endsWith("\"prestataire_id\":21}"))

        assertFalse("sans date ni garde permanente", saisie(GenreDeDetenteur.Compte, RetourSaisi()).complete)
        assertFalse(saisie(GenreDeDetenteur.Compte).copy(compte = null).complete)
        assertFalse(saisie(GenreDeDetenteur.Prestataire).copy(prestataire = null).complete)
        assertFalse(saisie(GenreDeDetenteur.Personne).copy(personne = personne.copy(fonction = "")).complete)
        assertTrue(saisie(GenreDeDetenteur.Personne).copy(compte = null, prestataire = null).complete)
    }

    @Test
    fun laDateProposeePartDeCelleEnCours() = runTest {
        val jour = LocalDate.of(2026, 12, 30)
        val tardif = objet(2).enMain.single()
        assertEquals("en retard : la suivante", LocalDate.of(2027, 1, 6), RetourSaisi.de(tardif, jour).jour)
        assertEquals(LocalDate.of(2026, 12, 10), RetourSaisi.de(tardif.copy(enRetard = false), jour).jour)
        assertEquals(RetourSaisi(LocalDate.of(2027, 1, 6), permanent = true), RetourSaisi.de(tardif.copy(retourPrevu = null), jour))
        assertNull(RetourSaisi.de(tardif.copy(retourPrevu = null), jour).aEnvoyer)
    }

    @Test
    fun seulsLesComptesActifsEtLesPrestatairesDuCarnetSeProposent() = runTest {
        val lus = service.detenteurs()
        assertEquals(listOf("Camille EXEMPLE"), lus.comptes.map { it.texte })
        assertEquals(listOf("Ascenseurs du Parc (fictif)"), lus.prestataires.map { it.texte })
    }

    @Test
    fun unNomEtUnRangementSuffisent() = runTest {
        assertFalse(SaisieObjet(libelle = "Cave").complete)
        val saisie = SaisieObjet(libelle = " Cave ", rangement = " Tiroir ")
        assertTrue(saisie.complete)
        listOf("", "0").forEach { assertFalse("quantité « $it »", saisie.copy(quantite = it).complete) }
        assertFalse("une fiche qui existe garde un repère", saisie.copy(corrige = 1).complete)
        val cree = service.ajouter(saisie.copy(ouvre = setOf("bat:2", "bat:1"), photos = listOf("/uploads/a.jpg")).aCreer())
        assertEquals(
            "POST /api/materiel {\"nature\":\"cle\",\"libelle\":\"Cave\",\"rangement\":\"Tiroir\",\"quantite\":1," +
                "\"perimetre_cible\":[\"bat:1\",\"bat:2\"],\"photos\":[\"/uploads/a.jpg\"]}",
            recue(),
        )
        assertEquals("C-09", cree.repere)
        assertEquals("la suivante est du même type, au même endroit", SaisieObjet(rangement = " Tiroir "), saisie.suivante())
        assertNull("un matériel n'ouvre rien", saisie.copy(nature = ObjetRead.Nature.MATERIEL, ouvre = setOf("bat:1")).aCreer().perimetreCible)
    }

    /** #838 : le périmètre s'ajoute au lieu exact, pour les trois types, et la recherche le lit. */
    @Test
    fun leRangementDitSonPerimetre() = runTest {
        banc.residence.materiel.perimetreDuRangement = true
        assertEquals("non précisé, le lieu exact seul", "Tiroir", service.ajouter(SaisieObjet(libelle = "Cave", rangement = "Tiroir").aCreer()).ouSeRange)
        assertFalse(recue(), "rangement_perimetre" in recue())
        TypeDObjet.entries.forEach { type ->
            val saisie = SaisieObjet(libelle = "Essai", rangement = "Local eau", lieux = setOf("bat_a/toit")).de(type)
            val range = service.ajouter(saisie.aCreer())
            assertTrue(recue(), "\"rangement_perimetre\":[\"bat_a/toit\"]" in recue())
            assertEquals("Bâtiment A › Toit${Separateur.tiret}Local eau", range.ouSeRange)
            assertTrue(FiltresMateriel("batiment toit").retient(range))
            assertEquals("la suivante est au même endroit", setOf("bat_a/toit"), saisie.suivante().lieux)

            val fiche = SaisieObjet.de(range)
            assertNull("inchangé, il ne repart pas", fiche.copy(note = "x").aCorriger().rangementPerimetre)
            assertEquals("une liste vide l'efface", "", service.corriger(range.id, fiche.copy(lieux = emptySet()).aCorriger()).rangementLieu)
            assertTrue(recue(), "\"rangement_perimetre\":[]" in recue())
        }
    }

    /** La porte 4.56.0 : une installation plus ancienne ne propose pas le champ, et ne reçoit rien d'elle qui le nomme. */
    @Test
    fun lePerimetreDuRangementSeProposeOuLInstallationLeTient() = runTest {
        fun installation(contrat: VersionContrat) = Installation("https://residence.test", "Les Glycines", contrat.toString())
        val anciennes = service.tout()
        assertTrue(anciennes.perimetreDuRangement(installation(VersionContrat.PERIMETRE_DU_RANGEMENT)))
        assertFalse(anciennes.perimetreDuRangement(installation(VersionContrat.CONSOMMABLES)))
        service.corriger(1, SaisieObjet.de(objet(1)).copy(note = "x").aCorriger())
        assertFalse(recue(), "rangement_perimetre" in recue())
        banc.residence.materiel.perimetreDuRangement = true
        assertTrue("le lieu servi, même vide, le prouve", service.tout().perimetreDuRangement(installation(VersionContrat.CONSOMMABLES)))
    }

    @Test
    fun corrigerEffaceUneNoteVideEtNeTouchePasAuxPhotos() = runTest {
        val depart = SaisieObjet.de(objet(1))
        service.corriger(1, depart.copy(note = "  ").aCorriger())
        assertTrue(recue(), "\"note\":null" in recue())
        assertFalse(recue(), "photos" in recue())
        assertEquals(listOf("/uploads/a.jpg"), service.retoucherPhotos(1, ajouter = listOf("/uploads/a.jpg")).photosUrls)
        assertEquals(emptyList<String>(), service.retoucherPhotos(1, retirer = listOf("/uploads/a.jpg")).photosUrls)
        assertEquals("POST /api/materiel/1/photos {\"ajouter\":[],\"retirer\":[\"/uploads/a.jpg\"]}", recue())
    }

    @Test
    fun laTourneeEtLesArchives() = runTest {
        assertFalse(service.vu(4).aVerifier)
        assertEquals("POST /api/materiel/4/vu", recue())
        assertEquals(ObjetRead.Etat.INTROUVABLE, service.perdre(1, null).etat)
        assertEquals(ObjetRead.Etat.DISPONIBLE, service.retrouver(1).etat)
        assertFalse(service.panne(3, enPanne = false).enPanne)
        assertEquals("PATCH /api/materiel/3 {\"en_panne\":false}", recue())
        service.archiver(1, archivee = true)
        assertTrue(objet(1).archivee)
        service.supprimer(5)
        assertFalse(service.tout().any { it.id == 5 })
    }

    @Test
    fun lesEtiquettesSeDemandentParNatureOuParObjet() = runTest {
        suspend fun demande(nature: ObjetRead.Nature?, objet: Int?): String {
            banc.session.appeler { base, client -> service.pdf(base, client, nature, objet) }
            return recue()
        }
        assertEquals("GET /api/materiel/etiquettes.pdf?nature=cle", demande(ObjetRead.Nature.CLE, null))
        assertEquals("GET /api/materiel/etiquettes.pdf?objet_id=4", demande(null, 4))
        assertEquals("GET /api/materiel/etiquettes.pdf", demande(null, null))
    }

    /** Un autre membre du conseil est passé avant : le refus remonte avec sa phrase, et la liste est déjà relue. */
    @Test
    fun unRefusOuUneFicheDisparueRelitLaListe() = runTest {
        val chargeur = Chargeur<List<ObjetRead>>()
        suspend fun refuse(attendu: (ErreurService) -> Boolean, geste: suspend () -> Unit) {
            chargeur.etat = EtatChargement.EnCours
            try {
                chargeur.relireSiRefuse(service::tout) { geste() }
                fail("le serveur devait refuser")
            } catch (e: ErreurService) {
                assertTrue(e.toString(), attendu(e))
            }
        }
        banc.residence.materiel.prisAilleurs(1)
        refuse({ (it as? ErreurService.Refus)?.phraseServie == "Il n'en reste plus à sa place" }) { service.prendre(1, null) }
        val relue = (chargeur.etat as EtatChargement.Pret).valeur.first { it.id == 1 }
        assertEquals("Sacha EXEMPLE", relue.enMain.single().nom)

        banc.residence.materiel.supprimeAilleurs(4)
        refuse({ (it as? ErreurService.Refus)?.statut == 404 }) { service.vu(4) }
        assertFalse((chargeur.etat as EtatChargement.Pret).valeur.any { it.id == 4 })
    }

    /** Une release qui change une longueur se voit ici. */
    @Test
    fun lesLongueursSontCellesDuContrat() {
        // Le contrat d'au-dessus d'abord, tant qu'il est là : la quantité y va jusqu'au stock d'un consommable (#831).
        val champs = listOf("../contrat/au-dessus/openapi.json", "../contrat/openapi.json").map(::File).filter { it.exists() }
            .map { Json.parseToJsonElement(it.readText()).jsonObject["components"]!!.jsonObject["schemas"]!!.jsonObject }
            .firstNotNullOf { it["ObjetCree"]?.jsonObject }["properties"]!!.jsonObject
        fun borne(champ: String, cle: String): Int {
            val noeud: JsonObject = champs[champ]!!.jsonObject
            return (noeud["anyOf"]?.jsonArray?.map { it.jsonObject }?.first { cle in it } ?: noeud)[cle]!!.jsonPrimitive.double.toInt()
        }
        assertEquals(SaisieObjet.LIBELLE_MAX, borne("libelle", "maxLength"))
        assertEquals(SaisieObjet.RANGEMENT_MAX, borne("rangement", "maxLength"))
        assertEquals(SaisieObjet.REPERE_MAX, borne("repere", "maxLength"))
        assertEquals(SaisieObjet.NOTE_MAX, borne("note", "maxLength"))
        assertEquals("le plus large : celui d'un stock", STOCK_MAX, borne("quantite", "maximum"))
        assertEquals(SaisieObjet.PHOTOS_MAX, borne("photos", "maxItems"))
    }
}
