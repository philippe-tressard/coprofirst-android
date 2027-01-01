// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.api

import fr.coprofirst.api.modeles.ObjetCree
import fr.coprofirst.api.modeles.ObjetRead
import greffe.memeSchema
import greffe.valeursGreffees
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** `VALEURS` (#779) : la greffe n'ajoute à une énumération du plancher que les valeurs nommées — rien d'autre. */
class ValeursGreffeesTest {
    private fun etat(vararg valeurs: String, type: String = "string") = mapOf("type" to type, "enum" to valeurs.toList(), "description" to valeurs.joinToString())

    private fun greffer(haute: Map<String, Any?>, bas: Map<String, Any?> = etat("ouvert", "clos"), neuves: List<String> = listOf("neuf"), schema: String = "Etat") =
        valeursGreffees(schema, neuves, mapOf("Etat" to bas), mapOf("Etat" to haute))

    @Test
    fun uneValeurNommeeSAjouteALaSuite() {
        assertEquals("où qu'elle soit servie", listOf("ouvert", "clos", "neuf"), greffer(etat("ouvert", "neuf", "clos"))["enum"])
        assertTrue("citée par une autre greffe, elle se juge la même", memeSchema(greffer(etat("ouvert", "neuf", "clos")), etat("ouvert", "neuf", "clos")))
    }

    @Test
    fun toutAutreEcartEstRefuse() {
        mapOf(
            "déjà au plancher" to { greffer(etat("ouvert", "clos", "neuf"), etat("ouvert", "clos", "neuf")) },
            "absente d'au-dessus" to { greffer(etat("ouvert", "clos")) },
            "une autre valeur neuve" to { greffer(etat("ouvert", "clos", "neuf", "autre")) },
            "une valeur du plancher retirée" to { greffer(etat("ouvert", "neuf")) },
            "le type changé" to { greffer(etat("ouvert", "clos", "neuf", type = "integer")) },
            "un schéma sans valeurs" to { greffer(etat("ouvert", "clos", "neuf"), mapOf("type" to "string")) },
            "un schéma absent du plancher" to { greffer(etat("neuf"), schema = "Absent") },
        ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
    }

    /** L'énumération écrite dans un champ (#803) : elle seule change, et le même refus vaut pour elle. */
    @Test
    fun uneEnumerationDeChampSeGreffeDeMeme() {
        fun objet(etat: Map<String, Any?>) = mapOf("type" to "object", "properties" to mapOf("nom" to mapOf("type" to "string"), "etat" to etat))
        fun champ(haute: Map<String, Any?>, cible: String = "Objet.etat") =
            valeursGreffees(cible, listOf("neuf"), mapOf("Objet" to objet(etat("ouvert", "clos"))), mapOf("Objet" to objet(haute)))
        assertTrue(memeSchema(champ(etat("neuf", "ouvert", "clos")), objet(etat("ouvert", "clos", "neuf"))))
        mapOf(
            "une autre valeur neuve" to { champ(etat("ouvert", "clos", "neuf", "autre")) },
            "un champ absent" to { champ(etat("ouvert", "clos", "neuf"), "Objet.absent") },
            "un champ sans valeurs" to { champ(etat("ouvert", "clos", "neuf"), "Objet.nom") },
        ).forEach { (ecart, greffer) -> assertThrows(ecart, IllegalArgumentException::class.java) { greffer() } }
    }

    /** Ce que la greffe donne au client : la nature d'un consommable s'envoie, son état se lit. */
    @Test
    fun leClientSaitEnvoyerLaValeurGreffee() {
        assertEquals("consommable", ObjetCree.Nature.CONSOMMABLE.value)
        assertEquals("epuise", ObjetRead.Etat.EPUISE.value)
    }
}
