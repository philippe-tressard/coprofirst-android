// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Le côté SERVEUR des lots au seul nom de famille (coprofirst#4231, #771) pour les tests : lus, confirmés, ou refusés parce que la liste a changé. Tout est inventé. */
class LotsDuNomSimules {
    private val proposes = mutableMapOf<String, JsonObject>()

    /** Le statut à rendre aux lectures (`null` : la liste). */
    var lectureEnEchec: Int? = null

    /** La liste qui a remplacé celle qu'on confirme : la confirmation est refusée, et c'est elle qui se lit ensuite. */
    var remplacante: String? = null

    @Synchronized
    fun poser(compte: Int, liste: String) {
        proposes[compte.toString()] = Json.parseToJsonElement(liste).jsonObject
    }

    /** La réponse d'une route de ces lots, ou `null` si la route n'est pas la sienne. */
    @Synchronized
    fun repondre(route: String, corps: String): Pair<Int, String>? {
        val (compte, geste) = ROUTE.matchEntire(route)?.destructured ?: return null
        if (geste.isNotEmpty()) {
            remplacante?.let {
                poser(compte.toInt(), it)
                return 409 to """{"detail": "$REFUS"}"""
            }
            val confirmes = Json.parseToJsonElement(corps).jsonObject.getValue("import_ids").jsonArray.map { it.jsonPrimitive.int }
            val liste = proposes[compte] ?: VIDE
            val restent = liste.getValue("lignes").jsonArray.filter { it.jsonObject.getValue("import_id").jsonPrimitive.int !in confirmes }
            proposes[compte] = JsonObject(liste + ("lignes" to JsonArray(restent)))
        }
        return lectureEnEchec?.let { it to """{"detail": "Erreur interne"}""" } ?: (200 to (proposes[compte] ?: VIDE).toString())
    }

    companion object {
        private val ROUTE = Regex("""/admin/utilisateurs/(\d+)/lots-du-nom(/confirmer)?""")
        private val VIDE = Json.parseToJsonElement("""{"lignes": [], "porteurs": []}""").jsonObject
        const val REFUS = "Ces lots ne sont plus proposés pour ce nom : relisez-les"

        /** GET /admin/utilisateurs/{id}/lots-du-nom → `LotsDuNom`. Deux lots au seul nom de famille, que porte aussi une autre personne, sans le même prénom. */
        const val FAMILLE = """{"lignes": [{"import_id": 72, "nom_du_fichier": "FICTIF", "nom_du_lot": "Logement 32 (lot 13)"},
            {"import_id": 71, "nom_du_fichier": "FICTIF FAMILLE", "nom_du_lot": "Cave (lot 46)"}],
            "porteurs": [{"nom_affiche": "Dominique FICTIF", "lots": ["Logement 11 (lot 3)", "Cave (lot 40)"], "identique": false},
                         {"nom_affiche": "Alix FICTIF", "lots": [], "identique": false}]}"""

        /** GET /admin/utilisateurs/{id}/lots-du-nom → `LotsDuNom`. Une autre personne porte le même nom et le même prénom. */
        const val HOMONYME = """{"lignes": [{"import_id": 73, "nom_du_fichier": "FICTIF CLAUDE", "nom_du_lot": "Logement 33 (lot 14)"}],
            "porteurs": [{"nom_affiche": "Claude FICTIF", "lots": ["Logement 12 (lot 4)"], "identique": true}]}"""
    }
}
