// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.acces

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** La personne extérieure à qui un badge du lot est confié (coprofirst#3777, #632). */
class PersonneExterieureTest {
    /** La fonction et le nom sont requis ; un blanc n'en est pas un. */
    @Test
    fun laFonctionEtLeNomSontRequis() {
        assertFalse(PersonneExterieure("Infirmière", "Odile MERCIER").incomplete)
        assertTrue("sans fonction", PersonneExterieure("  ", "Odile MERCIER").incomplete)
        assertTrue("sans nom", PersonneExterieure("Infirmière", "").incomplete)
    }

    /** Ce qui part : sans blancs, un téléphone ou un courriel vide n'est pas envoyé. */
    @Test
    fun laSaisieSeNettoie() {
        assertEquals(
            PersonneExterieure("Proche", "Jean MARTIN", null, "jean@exemple.test"),
            PersonneExterieure(" Proche ", "Jean MARTIN  ", "   ", " jean@exemple.test").saisie(),
        )
    }

    /**
     * Les longueurs de la saisie sont celles du contrat (`maxLength` de `PersonneExterieureBody`) :
     * une release qui les change se voit ici. Le schéma se lit au plancher, ou au-dessus tant que la
     * greffe le porte.
     */
    @Test
    fun lesLongueursSontCellesDuContrat() {
        val corps = listOf("../contrat/openapi.json", "../contrat/au-dessus/openapi.json").map(::File).filter { it.exists() }
            .map { Json.parseToJsonElement(it.readText()).jsonObject["components"]!!.jsonObject["schemas"]!!.jsonObject }
            .firstNotNullOf { it["PersonneExterieureBody"]?.jsonObject }["properties"]!!.jsonObject
        fun borne(champ: String): Int {
            val noeud = corps[champ]!!.jsonObject
            // Un champ facultatif s'écrit `anyOf: [{type: string, maxLength}, {type: null}]`.
            val branche = noeud["anyOf"]?.jsonArray?.map { it.jsonObject }?.first { "maxLength" in it } ?: noeud
            return (branche as JsonObject)["maxLength"]!!.jsonPrimitive.int
        }
        assertEquals(PersonneExterieure.FONCTION_MAX, borne("fonction"))
        assertEquals(PersonneExterieure.NOM_MAX, borne("nom"))
        assertEquals(PersonneExterieure.TELEPHONE_MAX, borne("telephone"))
        assertEquals(PersonneExterieure.COURRIEL_MAX, borne("courriel"))
    }
}
