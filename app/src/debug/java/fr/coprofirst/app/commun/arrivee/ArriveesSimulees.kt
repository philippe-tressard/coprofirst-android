// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Le côté SERVEUR de l'arrivée déclarée (coprofirst#4130, #737) pour les tests : la personne remplace ses réponses, le conseil
 * complète (refusé si la version a bougé), traite un bien et confirme les lots d'une société. Tout est inventé.
 */
class ArriveesSimulees {
    private val declarees = mutableMapOf<String, JsonObject>()
    private var version = 1

    /** Les lots qui ont remplacé ceux qu'on confirme pour la société : une confirmation est refusée, et ce sont eux qui se lisent ensuite. */
    var lotsRemplacants: String? = null

    /** Le statut à rendre aux lectures (`null` : les réponses). */
    var lectureEnEchec: Int? = null

    /** Pose les réponses d'un compte, comme si la personne venait de répondre : la version change. */
    @Synchronized
    fun poser(compte: Int, reponses: String) = garder(compte.toString(), Json.parseToJsonElement(reponses).jsonObject)

    /** La réponse d'une route de l'arrivée, ou `null` si la route n'est pas la sienne. */
    @Synchronized
    fun repondre(methode: String, route: String, corps: String): Pair<Int, String>? {
        if (route == MIENNE) return if (methode == "PUT") remplacer(MIENNE, lire(corps)) else servie(MIENNE)
        val (compte, geste) = duConseil.matchEntire(route)?.destructured ?: return null
        return when ("$methode $geste") {
            "GET arrivee" -> servie(compte)
            "PUT arrivee" -> {
                val saisie = lire(corps)
                if (saisie["version"]?.jsonPrimitive?.contentOrNull != declaree(compte)["version"]?.jsonPrimitive?.contentOrNull) {
                    409 to """{"detail": "$REFUS_VERSION"}"""
                } else {
                    remplacer(compte, saisie)
                }
            }
            "POST arrivee/traiter" -> traiter(compte, lire(corps)["bien_id"])
            "POST societe/confirmer" -> lotsRemplacants?.let { remplacerLesLots(compte, it) } ?: confirmer(compte, lire(corps))
            else -> 404 to """{"detail": "Not Found"}"""
        }
    }

    private fun lire(corps: String) = Json.parseToJsonElement(corps).jsonObject

    private fun declaree(cle: String) = declarees[cle] ?: JsonObject(mapOf("renseignee" to JsonPrimitive(false), "version" to JsonPrimitive("")))

    private fun servie(cle: String) = lectureEnEchec?.let { it to """{"detail": "Erreur interne"}""" } ?: (200 to declaree(cle).toString())

    private fun garder(cle: String, reponses: JsonObject) {
        declarees[cle] = JsonObject(reponses + mapOf("version" to JsonPrimitive("v${version++}")))
    }

    /** Une saisie remplace TOUT ; la société, absente, ne change pas. */
    private fun remplacer(cle: String, saisie: JsonObject): Pair<Int, String> {
        val biens = saisie["biens"]?.jsonArray.orEmpty().mapIndexed { i, bien ->
            JsonObject(bien.jsonObject + mapOf("id" to JsonPrimitive(i + 1), "traite" to JsonPrimitive(false)))
        }
        val gardees = declaree(cle).filterKeys { it == "societe" || it == "lignes_de_la_societe" }
        val donnees = saisie.filter { (nom, valeur) -> nom !in setOf("biens", "version") && valeur != JsonNull }
        garder(cle, JsonObject(gardees + donnees + mapOf("biens" to JsonArray(biens), "renseignee" to JsonPrimitive(donnees.isNotEmpty() || biens.isNotEmpty()))))
        return servie(cle)
    }

    private fun traiter(cle: String, bien: JsonElement?): Pair<Int, String> {
        val avant = declaree(cle)
        val tout = bien == null || bien == JsonNull
        val biens = avant["biens"]?.jsonArray.orEmpty().map {
            if (tout || it.jsonObject["id"] == bien) JsonObject(it.jsonObject + ("traite" to JsonPrimitive(true))) else it
        }
        val reste = biens.any { it.jsonObject["traite"] == JsonPrimitive(false) }
        garder(cle, JsonObject(avant + mapOf("biens" to JsonArray(biens), "traitee" to JsonPrimitive(!reste))))
        return servie(cle)
    }

    private fun remplacerLesLots(cle: String, lots: String): Pair<Int, String> {
        garder(cle, JsonObject(declaree(cle) + ("lignes_de_la_societe" to Json.parseToJsonElement(lots))))
        lotsRemplacants = null
        return 409 to """{"detail": "$REFUS_SOCIETE"}"""
    }

    private fun confirmer(cle: String, saisie: JsonObject): Pair<Int, String> {
        val retenues = saisie["import_ids"]?.jsonArray.orEmpty().map { it.jsonPrimitive.int }
        val lignes = declaree(cle)["lignes_de_la_societe"]?.jsonArray.orEmpty().filter { it.jsonObject["import_id"]?.jsonPrimitive?.int !in retenues }
        garder(cle, JsonObject(declaree(cle) + ("lignes_de_la_societe" to JsonArray(lignes))))
        return servie(cle)
    }

    companion object {
        private const val MIENNE = "/auth/mon-arrivee"
        private val duConseil = Regex("""/admin/utilisateurs/(\d+)/(arrivee|arrivee/traiter|societe/confirmer)""")
        const val REFUS_VERSION = "La personne a répondu entre-temps : relisez ses réponses."
        const val REFUS_SOCIETE = "Ces lots ne sont plus proposés pour cette société : relisez-les"

        /** GET /admin/utilisateurs/{id}/arrivee → `ArriveeDuConseil`. Un achat au nom d'une société : une cave dont le numéro désigne un lot, un parking sans numéro. */
        const val ACHAT = """{"renseignee": true, "traitee": false, "emmenage": true, "achat": true, "date_arrivee": "2026-12-01",
            "ancien_coproprietaire": "Claude FICTIF", "achat_a_plusieurs": false, "societe": "SCI Exemple",
            "biens": [{"id": 1, "nature": "cave", "numero": "45", "traite": false, "lots": [{"id": 45, "nom_du_lot": "Cave (lot 45)"}]},
                      {"id": 2, "nature": "parking", "traite": false, "lots": []}],
            "lignes_de_la_societe": [{"import_id": 81, "nom_du_fichier": "SCI EXEMPLE", "nom_du_lot": "Logement 31 (lot 12)"}]}"""

        /** GET /admin/utilisateurs/{id}/arrivee → `ArriveeDuConseil`. Un locataire qui emménage dans un logement que son numéro désigne. */
        const val BAIL = """{"renseignee": true, "traitee": false, "emmenage": true, "date_arrivee": "2026-12-15",
            "biens": [{"id": 1, "nature": "logement", "numero": "15", "traite": false, "lots": [{"id": 15, "nom_du_lot": "Logement 21 (lot 15)"}]}]}"""
    }
}
