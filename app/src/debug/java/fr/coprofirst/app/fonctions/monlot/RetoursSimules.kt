// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Le côté SERVEUR des lots rendus (coprofirst#4055, #716), pour `ResidenceSimulee` : un lot rendu quitte les lots du
 * locataire et son bail se termine, un locataire retiré n'est plus rattaché, et le commentaire entre dans l'historique.
 */
class RetoursSimules(private val residence: ResidenceSimulee) {
    /** Ce que le locataire peut rendre, qui loue sans bail, ce qui a été rendu ; `null` : la lecture échoue. */
    var aRendre: String? = FixturesRetours.A_RENDRE
    var sansBail: String? = FixturesRetours.SANS_BAIL
    var rendus: String? = "[]"

    /** Le refus d'un retour arrivé trop tard (409) : le lot affiché comme rendable ne l'est plus. */
    var refusDeRendre: String? = null

    /** `null` : ce n'est pas une de ses routes. */
    fun repondre(methode: String, route: String, corps: String): Pair<Int, String>? {
        if (methode == "GET") {
            return when (route) {
                "/bailleur/mes-lots-a-rendre" -> residence.lue(aRendre)
                "/bailleur/locataires-sans-bail" -> residence.lue(sansBail)
                "/bailleur/lots-rendus", "/bailleur/lots-rendus-du-conseil", "/bailleur/mes-lots-rendus" -> residence.lue(rendus)
                else -> null
            }
        }
        rendre.matchEntire(route)?.let { return rendre(it.groupValues[1].toInt(), corps) }
        retirer.matchEntire(route)?.let { return retirer(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
        if (commenter.matches(route)) return commenter(corps)
        return null
    }

    private fun rendre(lot: Int, corps: String): Pair<Int, String> {
        refusDeRendre?.let { return 409 to """{"detail": "$it"}""" }
        val servi = lire(aRendre).firstOrNull { it.entier("lot_id") == lot } ?: return 404 to """{"detail": "Lot introuvable"}"""
        if (!servi.jsonObject.getValue("peut_rendre").jsonPrimitive.boolean) return 409 to """{"detail": "Ce lot ne se rend pas"}"""
        aRendre = sans(aRendre, "lot_id", lot)
        residence.mesLots = sans(residence.mesLots, "id", lot)
        residence.locations = residence.locations?.let { servies ->
            JsonArray(lire(servies).map { if (it.entier("lot_id") == lot) JsonObject(it.jsonObject + ("statut" to JsonPrimitive("termine"))) else it }).toString()
        }
        if (servi.jsonObject["bail_id"] is JsonNull) rendus = avecCommentaire(FixturesRetours.RENDUS, corps)
        return 204 to ""
    }

    private fun retirer(lot: Int, locataire: Int): Pair<Int, String> {
        if (lire(sansBail).none { it.entier("lot_id") == lot && it.entier("locataire_id") == locataire }) {
            return 404 to """{"detail": "Locataire introuvable"}"""
        }
        sansBail = "[]"
        return 204 to ""
    }

    private fun commenter(corps: String): Pair<Int, String> {
        val mots = Json.parseToJsonElement(corps).jsonObject["commentaire"]?.jsonPrimitive?.contentOrNull
        if (mots.isNullOrBlank()) return 422 to """{"detail": "Le commentaire est vide"}"""
        val geste = JsonObject(
            mapOf(
                "texte" to JsonPrimitive("Commentaire"), "precisions" to JsonArray(emptyList()), "auteur" to JsonPrimitive("Compte EXEMPLE"),
                "le" to JsonPrimitive("2026-12-25T20:00:00Z"), "commentaire" to JsonPrimitive(mots),
            ),
        )
        residence.gestesDuBail = JsonArray(listOf(geste) + lire(residence.gestesDuBail)).toString()
        return 204 to ""
    }

    /** Le lot rendu, avec ce que le locataire vient d'écrire. */
    private fun avecCommentaire(servis: String, corps: String): String {
        val mots = Json.parseToJsonElement(corps).jsonObject["commentaire"] ?: JsonNull
        return JsonArray(
            lire(servis).map { rendu ->
                val gestes = rendu.jsonObject.getValue("historique").jsonArray.map { JsonObject(it.jsonObject + ("commentaire" to mots)) }
                JsonObject(rendu.jsonObject + ("historique" to JsonArray(gestes)) + ("locataire" to JsonNull))
            },
        ).toString()
    }

    companion object {
        private val rendre = Regex("""/bailleur/mes-lots-loues/(\d+)/rendre""")
        private val retirer = Regex("""/bailleur/lots/(\d+)/locataires/(\d+)/retirer""")
        private val commenter = Regex("""/bailleur/(baux|arrivants|mes-locations)/\d+/commentaires""")

        private fun lire(json: String?): List<JsonElement> = Json.parseToJsonElement(json ?: "[]").jsonArray

        private fun JsonElement.entier(champ: String) = jsonObject.getValue(champ).jsonPrimitive.int

        /** La liste servie, sans l'élément dont ce champ vaut `valeur`. */
        fun sans(json: String?, champ: String, valeur: Int): String = JsonArray(lire(json).filter { it.entier(champ) != valeur }).toString()

        /** Un locataire à trois lots loués : le logement et la place par un bail, la cave sans bail. */
        fun locataire() = ResidenceSimulee(
            moi = FixturesMonLot.moiLocataire,
            mesLots = FixturesMonLot.MES_LOTS.replace("\"type_lien\": \"propriétaire\"", "\"type_lien\": \"locataire\""),
        ).apply { locations = sans(FixturesHistorique.LOCATIONS, "lot_id", 417) }
    }
}
