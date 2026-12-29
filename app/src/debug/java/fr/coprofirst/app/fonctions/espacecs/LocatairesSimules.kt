// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Le côté SERVEUR de deux locataires sur un même lot (coprofirst#4323, #788) pour les tests : lus, confirmés du même foyer, ou l'un
 * parti ; chaque geste rend la liste à jour, ou un refus quand la situation a changé. Tout est inventé.
 */
class LocatairesSimules {
    private var cas: List<JsonObject> = emptyList()

    /** Les locataires successifs, servis tels quels. */
    var successifs: String = "[]"

    /** Le statut à rendre aux lectures (`null` : la liste). */
    var lectureEnEchec: Int? = null

    /** La liste qui a remplacé celle qu'on voit : le geste est refusé, et c'est elle qui se lit ensuite. */
    var remplacante: String? = null

    @Synchronized
    fun poser(liste: String) {
        cas = lire(liste)
    }

    /** Le conseil a validé le compte qui attendait : ses gestes s'ouvrent. */
    @Synchronized
    fun compteValide() {
        cas = cas.map { c ->
            JsonObject(c.mapValues { (cle, v) -> if (cle in DEUX) JsonObject(v.jsonObject + ("a_valider" to JsonPrimitive(false))) else v })
        }
    }

    /** La réponse d'une de ces routes, ou `null` si la route n'est pas la sienne. */
    @Synchronized
    fun repondre(methode: String, route: String, corps: String): Pair<Int, String>? = when ("$methode $route") {
        "GET /admin/seconds-locataires" -> lue(JsonArray(cas).toString())
        "GET /admin/locataires-successifs" -> lue(successifs)
        "POST /admin/seconds-locataires/meme-foyer" -> geste(corps) { it + CONFIRME }
        "POST /admin/seconds-locataires/depart" -> geste(corps) { null }
        else -> null
    }

    private fun lue(servie: String) = lectureEnEchec?.let { it to """{"detail": "Erreur interne"}""" } ?: (200 to servie)

    private fun geste(corps: String, devenir: (JsonObject) -> Map<String, JsonElement>?): Pair<Int, String> {
        val envoye = Json.parseToJsonElement(corps).jsonObject
        val vise = cas.firstOrNull { c -> DEUX.all { c.ref(it) == envoye[it]?.jsonPrimitive?.content } }
        remplacante?.let { poser(it) }
        if (vise == null || remplacante != null) return 409 to """{"detail": "$REFUS"}"""
        cas = cas.mapNotNull { if (it == vise) devenir(it)?.let(::JsonObject) else it }
        return 200 to JsonArray(cas).toString()
    }

    companion object {
        private val DEUX = listOf("ancien", "nouveau")
        private val CONFIRME = mapOf(
            "hypothese" to JsonPrimitive("meme_foyer"), "a_decider" to JsonPrimitive(false),
            "decide_le" to JsonPrimitive("2026-12-29T09:00:00Z"), "decide_par" to JsonNull,
        )

        private fun lire(liste: String) = Json.parseToJsonElement(liste).jsonArray.map { it.jsonObject }
        private fun JsonObject.ref(qui: String) = getValue(qui).jsonObject.getValue("ref").jsonPrimitive.content

        const val REFUS = "Cette situation a changé depuis : relisez la liste"

        /** GET /admin/seconds-locataires → `[SecondLocataireLu]`. Un nouveau locataire, l'ancien resté enregistré ; chacun rendrait d'autres lots. */
        const val REMPLACEMENT = """[{"ancien": {"ref": "bail:41", "nom_affiche": "Dominique FICTIF", "arrive_le": "2022-03-01", "inscrit_le": null,
            "a_valider": false, "lots": ["Logement 32 (lot 13)", "Cave (lot 46)"]},
            "nouveau": {"ref": "compte:62", "nom_affiche": "Alix EXEMPLE", "arrive_le": "2026-12-01", "inscrit_le": "2026-12-03",
            "a_valider": false, "lots": ["Logement 32 (lot 13)"]},
            "hypothese": "remplacement", "lots": ["Logement 32 (lot 13)"], "proprietaire": "Claude ESSAI", "rattache": true, "a_decider": true}]"""

        /** GET /admin/seconds-locataires → `[SecondLocataireLu]`. L'inscrit désigne un logement déjà loué : il ne quitterait rien. */
        const val A_VALIDER = """[{"ancien": {"ref": "bail:41", "nom_affiche": "Dominique FICTIF", "lots": ["Logement 32 (lot 13)"]},
            "nouveau": {"ref": "compte:501", "nom_affiche": "Camille EXEMPLE", "inscrit_le": "2026-11-06", "a_valider": true, "lots": []},
            "hypothese": "a_confirmer", "lots": ["Logement 32 (lot 13)"], "proprietaire": null, "rattache": false, "a_decider": true}]"""

        /** GET /admin/seconds-locataires → `[SecondLocataireLu]`. Un foyer déjà confirmé : son départ reste possible. */
        const val FOYER = """[{"ancien": {"ref": "bail:43", "nom_affiche": "Sacha FICTIF", "lots": ["Logement 21 (lot 9)"]},
            "nouveau": {"ref": "compte:64", "nom_affiche": "Morgan FICTIF", "inscrit_le": "2026-10-02", "lots": ["Logement 21 (lot 9)"]},
            "hypothese": "meme_foyer", "lots": ["Logement 21 (lot 9)"], "proprietaire": "Claude ESSAI", "rattache": true, "a_decider": false,
            "decide_le": "2026-12-20T09:00:00Z", "decide_par": "Lucie ESSAI"}]"""

        /** GET /admin/locataires-successifs → `[LocatairesDuLot]`. Toutes les dates qu'on peut savoir d'un locataire. */
        const val SUCCESSIFS = """[{"lot_id": 13, "lot_nom": "Logement 32 (lot 13)", "locataires": [
            {"nom_affiche": "Alix EXEMPLE", "depuis": "2026-12-01", "jusqu_au": null, "en_place": true},
            {"nom_affiche": "Dominique FICTIF", "depuis": "2022-03-01", "jusqu_au": "2026-11-30", "en_place": false},
            {"nom_affiche": "Sacha FICTIF", "depuis": null, "jusqu_au": "2022-02-15", "en_place": false},
            {"nom_affiche": "Morgan FICTIF", "depuis": null, "jusqu_au": null, "en_place": false}]},
            {"lot_id": 9, "lot_nom": "Logement 21 (lot 9)", "locataires": [
            {"nom_affiche": "Lucie ESSAI", "depuis": null, "jusqu_au": null, "en_place": true}]}]"""
    }
}
