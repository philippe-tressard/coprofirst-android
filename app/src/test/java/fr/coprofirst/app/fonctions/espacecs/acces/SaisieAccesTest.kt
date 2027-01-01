// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.acces

import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.espacecs.ServeurCS
import fr.coprofirst.app.fonctions.espacecs.ServiceBadgesApi
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** La correction d'un accès du parc (#821), sur le corps qui PART : c'est lui qui donne ou retire un droit d'accès. */
class SaisieAccesTest {
    private val serveur = ServeurCS()
    private val service = ServiceDuParcApi(serveur.session)

    @After
    fun fermer() = serveur.close()

    private suspend fun servi(type: TypeAcces, numero: Int) =
        requireNotNull(ServiceBadgesApi(serveur.session).parc().single { it.type == type && it.numero == numero }.servi)

    /** Ouvre l'accès, le change, l'enregistre, et rend ce qui est parti. */
    private suspend fun envoye(type: TypeAcces, numero: Int, changer: SaisieAcces.(PropositionsAcces) -> SaisieAcces = { this }): JsonObject {
        val propositions = service.propositions()
        service.corriger(type, numero, SaisieAcces.de(servi(type, numero), propositions.baux).changer(propositions))
        val partie = serveur.residence.recues.last { it.startsWith("PATCH /api/acces/admin/") }
        assertTrue(partie, partie.startsWith("PATCH /api/acces/admin/${type.code}/$numero "))
        return Json.parseToJsonElement(partie.substringAfter("/$numero ")).jsonObject
    }

    private fun JsonObject.dit(vararg attendu: Pair<String, Any?>) = attendu.forEach { (cle, valeur) ->
        assertEquals("$cle dans $this", valeur?.let { if (it is Number) JsonPrimitive(it) else if (it is Boolean) JsonPrimitive(it) else if (it is JsonElement) it else JsonPrimitive(it.toString()) }, get(cle))
    }

    private fun codes(vararg codes: String) = JsonArray(codes.map(::JsonPrimitive))

    /** Ouvrir puis enregistrer sans rien toucher ne reprend le badge à personne : pour chaque sorte de détenteur. */
    @Test
    fun enregistrerSansRienToucherNeDelieRien() = runTest {
        // Un compte.
        envoye(TypeAcces.Vigik, 1).dit(
            "code" to "4521", "porteur_id" to 21, "bail_id" to null, "lot_id" to 12, "prestataire_id" to 0, "statut" to "actif", "exception_cs" to true,
            "perimetre_cible" to codes("copropriete", "bat_a"), "commentaire" to "Ouvre aussi le bât. B : décision du conseil du 12 mars.", "note_occupant" to "",
            "sans_personne_exterieure" to false, "ticket_numero" to null,
        )
        // Le locataire, remis avant que le badge ne connaisse son bail : il y gagne le bail, et reste chez lui.
        envoye(TypeAcces.Vigik, 2).dit("bail_id" to 31, "porteur_id" to null, "lot_id" to 21, "statut" to "perdu")
        // Le copropriétaire que le fichier des lots nomme : son lot, sans compte.
        envoye(TypeAcces.Vigik, 6).dit("lot_id" to 31, "porteur_id" to 0, "bail_id" to null, "prestataire_id" to 0)
        // Un prestataire : ni lot ni porteur.
        envoye(TypeAcces.Vigik, 4).dit("prestataire_id" to 7, "lot_id" to 0, "porteur_id" to null, "statut" to "suspendu", "perimetre_cible" to codes())
        // Une personne extérieure, dans son lot.
        val confie = envoye(TypeAcces.Telecommande, 5)
        confie.dit("lot_id" to 105, "porteur_id" to null, "sans_personne_exterieure" to false)
        assertEquals("Firmin FICTIF", confie.getValue("personne_exterieure").jsonObject.getValue("nom").jsonPrimitive.content)
    }

    /** Le mettre en stock le reprend à tout le monde. */
    @Test
    fun enStockIlNEstPlusAPersonne() = runTest {
        envoye(TypeAcces.Vigik, 2) { copy(detenteur = Detenteur.Stock) }.dit("bail_id" to 0, "porteur_id" to 0, "lot_id" to 0, "prestataire_id" to 0)
        val rendu = envoye(TypeAcces.Telecommande, 5) { copy(detenteur = Detenteur.Stock) }
        rendu.dit("sans_personne_exterieure" to true, "lot_id" to 0)
        assertFalse("sa fiche s'efface, elle ne repart pas", "personne_exterieure" in rendu)
    }

    /** Vider un champ se dit : absent, le serveur garderait l'ancien. */
    @Test
    fun unChampVidePartVide() = runTest {
        envoye(TypeAcces.Vigik, 1) { copy(perimetres = emptySet(), commentaire = " ", exceptionCs = false, dossier = " TK-241422 ") }
            .dit("perimetre_cible" to codes(), "commentaire" to "", "exception_cs" to false, "ticket_numero" to "TK-241422")
    }

    @Test
    fun leLocataireDUnAutreLotNeLAPlus() = runTest {
        val propositions = service.propositions()
        val chezBasile = SaisieAcces.de(servi(TypeAcces.Vigik, 2), propositions.baux)
        assertEquals(31, chezBasile.bail)
        val ailleurs = chezBasile.changerDeLot(12, propositions.baux)
        assertEquals(null to 12, ailleurs.bail to ailleurs.lot)
        assertEquals("il lui est repris", 0, ailleurs.corps().bailId)
        // Un compte locataire du nouveau lot l'a par son bail.
        val compte = ailleurs.confierAuCompte(22).changerDeLot(21, propositions.baux)
        assertEquals(31 to null, compte.bail to compte.porteur)
        // Sans lot choisi, celui du locataire devient le sien.
        assertEquals(12, chezBasile.copy(lot = null).confierAuLocataire(propositions.baux.single { it.id == 32 }).lot)
        assertEquals(listOf(32), ailleurs.locatairesProposes(propositions.baux).map { it.id })
    }

    /** Les portes : au rang servi, celles déjà ouvertes en plus ; vidées, rien ne revient d'office. */
    @Test
    fun lesPortesSontCellesDuType() = runTest {
        val propositions = service.propositions()
        val depart = SaisieAcces.de(servi(TypeAcces.Vigik, 1), propositions.baux)
        assertEquals(listOf("bat_b", "bat_a", "jardin", "copropriete"), propositions.portes(TypeAcces.Vigik, depart.perimetres).map { it.code })
        assertEquals(listOf("parking"), propositions.portes(TypeAcces.Telecommande, emptySet()).map { it.code })
        assertEquals(setOf("bat_a"), depart.basculer("copropriete", propositions.arbre).perimetres)
        assertEquals(emptySet<String>(), depart.copy(perimetres = setOf("bat_a")).basculer("bat_a", propositions.arbre).perimetres)
        assertEquals(setOf("bat_a", "jardin"), depart.copy(perimetres = setOf("bat_a")).basculer("jardin", propositions.arbre).perimetres)
        assertTrue(propositions.suitLeLot(TypeAcces.Vigik))
        assertFalse(propositions.suitLeLot(TypeAcces.Telecommande))
        // Les lots de la nature du badge d'abord, le copropriétaire devant.
        assertEquals("Sacha EXEMPLE${Separateur.tiret}Logement 31 (lot 12)", propositions.lotsPour(TypeAcces.Vigik).first().libelle)
    }

    @Test
    fun ceQuiManqueSelonLeDetenteur() {
        val vide = SaisieAcces("4521", Detenteur.Lot, null, null, null, false, null, PersonneExterieure("", ""), false, emptySet(), "actif", false, "", "")
        assertTrue(vide.incomplete)
        assertFalse(vide.copy(porteur = 21).incomplete)
        assertFalse(vide.copy(detenteur = Detenteur.Stock).incomplete)
        assertTrue(vide.copy(detenteur = Detenteur.Stock, code = " ").incomplete)
        assertTrue(vide.copy(detenteur = Detenteur.Prestataire).incomplete)
        assertTrue(vide.copy(detenteur = Detenteur.Personne, personne = PersonneExterieure("Infirmière", "Lucie EXEMPLE")).incomplete)
        assertFalse(vide.copy(detenteur = Detenteur.Personne, lot = 12, personne = PersonneExterieure("Infirmière", "Lucie EXEMPLE")).incomplete)
    }

    @Test
    fun laLongueurEstCelleDuContrat() {
        val contrat = Json.parseToJsonElement(File("../contrat/openapi.json").readText()).jsonObject
        val corps = contrat.getValue("components").jsonObject.getValue("schemas").jsonObject.getValue("AccesAdminBody").jsonObject.getValue("properties").jsonObject
        listOf("commentaire", "note_occupant").forEach { champ ->
            val bornes = corps.getValue(champ).jsonObject["anyOf"]?.jsonArray.orEmpty().mapNotNull { it.jsonObject["maxLength"]?.jsonPrimitive?.int }
            assertEquals(champ, listOf(SaisieAcces.TEXTE_MAX), bornes)
        }
    }

    /** Ce qui part à l'enregistrement d'un accès (#855). */
    private suspend fun enregistre(type: TypeAcces, saisir: SaisieAcces.(PropositionsAcces) -> SaisieAcces): JsonObject {
        service.enregistrer(type, SaisieAcces.nouvelle().saisir(service.propositions()))
        return Json.parseToJsonElement(serveur.residence.recues.last { it.startsWith("POST /api/acces/admin/${type.code} ") }.substringAfter("/${type.code} ")).jsonObject
    }

    /** Rien à délier : « aucun » est une clé absente — un `0` y nommerait un lot, un compte ou un prestataire qui n'existe pas. */
    @Test
    fun unAccesNeufNeDelieRien() = runTest {
        val auLot = enregistre(TypeAcces.Vigik) { copy(code = " 9001 ", lot = 12) }
        auLot.dit(
            "code" to "9001", "lot_id" to 12, "porteur_id" to null, "bail_id" to null, "prestataire_id" to null, "personne_exterieure" to null,
            "sans_personne_exterieure" to false, "perimetre_cible" to codes(), "statut" to "actif", "exception_cs" to false, "ticket_numero" to null,
        )
        enregistre(TypeAcces.Telecommande) { copy(code = "TC 88", porteur = 21) }.dit("porteur_id" to 21, "lot_id" to null, "prestataire_id" to null)
        enregistre(TypeAcces.Vigik) { p -> copy(code = "9002").confierAuLocataire(p.baux.single { it.id == 31 }) }.dit("bail_id" to 31, "porteur_id" to null, "lot_id" to 21)
        enregistre(TypeAcces.Vigik) { copy(code = "9003", lot = 12, detenteur = Detenteur.Prestataire, prestataire = 7) }
            .dit("prestataire_id" to 7, "lot_id" to null, "porteur_id" to null)
        enregistre(TypeAcces.Vigik) { copy(code = "9004", lot = 12, detenteur = Detenteur.Personne, personne = PersonneExterieure("Infirmière", "Lucie EXEMPLE")) }
            .dit("lot_id" to 12, "porteur_id" to null, "prestataire_id" to null)
        assertEquals(listOf("TC 88"), ServiceBadgesApi(serveur.session).parc().filter { it.type == TypeAcces.Telecommande && it.numero >= 1000 }.map { it.code })
    }

    /** On entre au stock par « Ajouter au stock », pas d'ici ; un badge déjà connu, lui, peut y retourner. */
    @Test
    fun unAccesNeufADetenteur() = runTest {
        assertEquals(listOf(Detenteur.Lot, Detenteur.Personne, Detenteur.Prestataire), SaisieAcces.nouvelle().detenteurs)
        assertEquals(Detenteur.entries.toList(), SaisieAcces.de(servi(TypeAcces.Vigik, 1), emptyList()).detenteurs)
        assertTrue(SaisieAcces.nouvelle().copy(code = "9001").incomplete)
    }

    @Test
    fun lExportEstCeluiDUnType() = runTest {
        val classeur = serveur.session.appeler { base, client -> service.classeur(base, client, TypeAcces.Telecommande) }
        assertEquals("PK", classeur.readText().trim())
        classeur.delete()
        assertTrue(serveur.residence.recues.any { it.startsWith("GET /api/acces/admin/telecommande/export.xlsx") })
    }

    @Test
    fun supprimerNommeLAcces() = runTest {
        service.supprimer(TypeAcces.Telecommande, 3)
        assertTrue(serveur.residence.recues.any { it.startsWith("DELETE /api/acces/admin/telecommande/3") })
        assertEquals(listOf(5), ServiceBadgesApi(serveur.session).parc().filter { it.type == TypeAcces.Telecommande }.map { it.numero })
    }
}
