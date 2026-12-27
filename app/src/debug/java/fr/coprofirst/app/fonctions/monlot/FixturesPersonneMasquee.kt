// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * La personne extérieure du badge 11 selon ce que le lecteur en lit (`masquee`, contrat 4.29.0, coprofirst#4181) : masquée,
 * lisible, et — `FixturesMonLot.MES_VIGIKS` telle quelle — servie par une installation qui ignore le champ.
 */
object FixturesPersonneMasquee {
    /** Le badge confié avant la vente, dans GET /acces/mes-vigiks → `PersonneExterieureOut`. */
    const val MASQUEE = """
        {"id": 4, "fonction": "Confié avant la vente", "nom": "nom connu du conseil syndical", "telephone": null,
         "courriel": null, "masquee": true}
    """

    /** Le même, servi à un lecteur en anglais → `PersonneExterieureOut`. */
    const val MASQUEE_EN_ANGLAIS = """
        {"id": 4, "fonction": "Handed over before the sale", "nom": "name known to the co-owners' council", "telephone": null,
         "courriel": null, "masquee": true}
    """

    /** La fiche ouverte au lecteur, qui le dit → `PersonneExterieureOut`. */
    const val LISIBLE = """
        {"id": 4, "fonction": "Infirmière", "nom": "Lucie EXEMPLE", "telephone": "06 39 98 00 01", "courriel": null, "masquee": false}
    """

    /** Les badges du compte, le premier confié à `personne`. */
    fun vigiks(personne: String): String {
        val badges = Json.parseToJsonElement(FixturesMonLot.MES_VIGIKS).jsonArray
        val confie = JsonObject(badges.first().jsonObject + ("personne_exterieure" to Json.parseToJsonElement(personne)))
        return JsonArray(listOf(confie) + badges.drop(1)).toString()
    }
}
