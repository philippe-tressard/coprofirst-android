// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.fonctions.monlot.FixturesMonLot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Le parc simulé comme le serveur le tient (#821, #855) : un accès enregistré s'y ajoute, ce qu'un PATCH change s'y relit, un accès supprimé le quitte. */
class ParcSimule {
    private val corriges = mutableMapOf<String, JsonObject>()
    private val supprimes = mutableSetOf<String>()
    private val ajoutes = mutableMapOf<String, List<JsonObject>>()

    /** Une résidence dont aucun accès n'est enregistré. */
    var vide = false

    /** Le statut à rendre à l'export (`null` : le classeur). */
    var exportEnEchec: Int? = null

    /** La prochaine écriture est refusée, avec cette phrase. */
    var refus: String? = null

    /** La réponse à la lecture des baux (`null` : ceux d'ici). */
    var bauxEnEchec: Int? = null

    /** La liste servie d'un type, telle que les corrections l'ont laissée. */
    fun tel(type: String, servis: String): String = JsonArray(
        (Json.parseToJsonElement(servis).jsonArray.map { it.jsonObject }.filterNot { vide } + ajoutes[type].orEmpty()).filterNot { cle(type, it) in supprimes }.map { corriges[cle(type, it)] ?: it },
    ).toString()

    fun repondre(methode: String, route: String, requete: String, corps: String, lire: (type: String) -> String): Pair<Int, String>? {
        when ("$methode $route") {
            "GET /acces/admin/choix-acces" -> return 200 to """{"vigik": $CHOIX_VIGIK, "telecommande": $CHOIX_TELECOMMANDE}"""
            "GET /acces/admin/portes-proposees" -> return 200 to if ("lot_id=12" in requete) PORTES else "[]"
            "GET /lots/admin/tous" -> return 200 to LOTS
            "GET /bailleur/baux-du-conseil" -> return bauxEnEchec?.let { it to "{}" } ?: (200 to BAUX)
        }
        EXPORT.matchEntire(route)?.let { return exportEnEchec?.let { statut -> statut to "{}" } ?: (200 to "PK") }
        PARC.matchEntire(route)?.takeIf { methode == "POST" }?.let { m ->
            val type = m.groupValues[1]
            return 201 to ajouter(type, Json.parseToJsonElement(corps).jsonObject).also { ajoutes[type] = ajoutes[type].orEmpty() + it }.toString()
        }
        val (type, id) = ACCES.matchEntire(route)?.destructured ?: return null
        refus?.let {
            refus = null
            return 409 to JsonObject(mapOf("detail" to JsonPrimitive(it))).toString()
        }
        val acces = Json.parseToJsonElement(lire(type)).jsonArray.map { it.jsonObject }.firstOrNull { it.entier("id") == id.toInt() }
            ?: return 404 to FixturesMateriel.INCONNU
        return when (methode) {
            "DELETE" -> 204 to "".also { supprimes += cle(type, acces) }
            "PATCH" -> 200 to corriger(acces, Json.parseToJsonElement(corps).jsonObject).also { corriges[cle(type, acces)] = it }.toString()
            else -> null
        }
    }

    /** Un accès né de ce qui part : sans détenteur tant que le corps n'en dit pas un. */
    private fun ajouter(type: String, envoye: JsonObject): JsonObject {
        val rang = 1000 + ajoutes[type].orEmpty().size
        return corriger(JsonObject(Json.parseToJsonElement(NOUVEL).jsonObject + ("id" to JsonPrimitive(rang))), envoye)
    }

    /** `0` délie, une clé absente ne change rien ; le porteur affiché et sa clé suivent : le locataire du bail, le compte, ou « En stock ». */
    private fun corriger(acces: JsonObject, envoye: JsonObject): JsonObject {
        val change = envoye.filterKeys { it !in NON_SERVIS }.mapValues { (cle, valeur) -> if (cle.endsWith("_id") && envoye.entier(cle) == 0) JsonNull else valeur }
        val corrige = JsonObject(acces + change + if (envoye["sans_personne_exterieure"] == JsonPrimitive(true)) mapOf("personne_exterieure" to JsonNull) else emptyMap())
        val bail = corrige.entier("bail_id")
        val (nom, porteur) = when {
            bail != null -> "Basile FICTIF" to "compte:22"
            corrige.entier("lot_id") == null && corrige.entier("porteur_id") == null && corrige.entier("prestataire_id") == null -> "En stock" to "stock"
            corrige.entier("porteur_id") != acces.entier("porteur_id") -> "Camille EXEMPLE" to "compte:${corrige.entier("porteur_id")}"
            else -> acces.texte("porteur_nom") to acces.texte("porteur_cle")
        }
        return JsonObject(corrige + mapOf("porteur_nom" to JsonPrimitive(nom), "porteur_cle" to JsonPrimitive(porteur), "chez_locataire" to JsonPrimitive(bail != null)))
    }

    private fun cle(type: String, acces: JsonObject) = "$type-${acces.entier("id")}"
    private fun JsonObject.entier(cle: String) = (get(cle) as? JsonPrimitive)?.intOrNull
    private fun JsonObject.texte(cle: String) = (get(cle) as? JsonPrimitive)?.contentOrNull.orEmpty()

    private companion object {
        val PARC = Regex("""/acces/admin/(vigik|telecommande)""")
        val EXPORT = Regex("""/acces/admin/(vigik|telecommande)/export\.xlsx""")
        val ACCES = Regex("""/acces/admin/(vigik|telecommande)/(\d+)""")
        val NON_SERVIS = setOf("ticket_numero", "sans_personne_exterieure", "personne_exterieure")

        /** POST /acces/admin/{type} → `AccesAdminOut` : le socle d'un accès ajouté, au copropriétaire que le fichier des lots nomme. */
        const val NOUVEL = """{"id": 0, "code": "", "porteur_id": null, "porteur_nom": "Dominique DEMO", "porteur_cle": "nom:demo-dominique", "porteur_rang": 9,
            "porteur_sans_compte": true, "lot_id": null, "perimetre_cible": [], "perimetre_libelle": "", "statut": "actif", "chez_locataire": false, "cree_le": "2026-12-31T09:00:00Z"}"""

        /** GET /acces/admin/choix-acces, sous `vigik` → `ChoixAccesOut` : il suit son lot. */
        const val CHOIX_VIGIK = """{"codes": ["bat_b", "bat_a", "jardin"], "suit_le_lot": true}"""

        /** GET /acces/admin/choix-acces, sous `telecommande` → `ChoixAccesOut` : ses accès fixes. */
        const val CHOIX_TELECOMMANDE = """{"codes": ["parking"], "suit_le_lot": false}"""

        /** GET /acces/admin/portes-proposees → `[PorteProposee]` : ce que le lot 12 justifie. */
        const val PORTES = """[{"code": "bat_a", "raison": "Logement 12"}, {"code": "jardin", "raison": "ouvert à tous"}]"""

        /** GET /lots/admin/tous → `[LotRead]`. */
        const val LOTS = """[{"id": 12, "numero": "12", "type": "appartement"}, {"id": 21, "numero": "21", "type": "appartement"}, {"id": 45, "numero": "45", "type": "cave"}]"""

        /** GET /bailleur/baux-du-conseil → `[BailArrivantOut]` : le locataire inscrit du lot 21, et celui, sans compte, du lot 12. */
        val BAUX = "[" + listOf(
            FixturesMonLot.BAIL_SANS_BAILLEUR.replace("\"id\": 6, \"lot_id\": 417", "\"id\": 31, \"lot_id\": 21")
                .replace("\"locataire_id\": null", "\"locataire_id\": 22").replace("Camille EXEMPLE", "Basile FICTIF"),
            FixturesMonLot.BAIL_SANS_BAILLEUR.replace("\"id\": 6, \"lot_id\": 417", "\"id\": 32, \"lot_id\": 12"),
        ).joinToString(",") + "]"
    }
}
