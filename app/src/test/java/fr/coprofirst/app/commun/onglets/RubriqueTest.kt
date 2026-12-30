// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import fr.coprofirst.app.fonctions.profil.AccesSimules
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletDuSite
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.navigation.ouverts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Les rubriques d'une page à onglets, celles du site (#809, coprofirst#4363). */
class RubriqueTest {
    private val conseil = DroitsOnglet.depuis(listOf("conseil_syndical"), null, "copropriétaire_résident", estModerateur = true, accesMenu = AccesSimules.CONSEIL)

    private fun onglet(id: String, rubrique: String?) = OngletDuSite(id, "Onglet $id", null, false, rubrique)
    private fun noms(rubriques: List<Rubrique>) = rubriques.map { r -> r.nom to r.onglets.map { it.id } }

    @Test
    fun lEspaceCSEnQuatreRubriques() {
        assertEquals(
            listOf(
                "À traiter" to listOf("validations", "courriels"),
                "Lots & occupants" to listOf("fiches", "baux", "plan-lots"),
                "Accès & matériel" to listOf("badges", "materiel"),
                "Conseil" to listOf("reporting", "annonces-hall", "annuaire"),
            ),
            noms(Rubrique.de(OngletsDuSite.ouverts("espace-cs", conseil))),
        )
    }

    /** Une page que le site ne range pas garde sa seule rangée. */
    @Test
    fun unePageSansGroupeNAPasDeRubrique() {
        assertEquals(emptyList<Rubrique>(), Rubrique.de(OngletsDuSite.ouverts("residence", conseil)))
    }

    /** L'opérateur n'ouvre que la Maintenance : une rubrique seule n'a rien à choisir. */
    @Test
    fun uneSeuleRubriqueNeSeMontrePas() {
        assertEquals(emptyList<Rubrique>(), Rubrique.de(listOf(onglet("a", "Exploitation"), onglet("b", "Exploitation"))))
    }

    /** « Sur le site », sans groupe, tient lieu de rubrique et ne redit pas son nom dessous. */
    @Test
    fun unOngletSansGroupeEstSaRubrique() {
        val rubriques = Rubrique.de(listOf(onglet("a", "Personnes"), onglet("b", "Personnes"), onglet("c", null)))
        assertEquals(listOf("Personnes" to listOf("a", "b"), "Onglet c" to listOf("c")), noms(rubriques))
        assertEquals(true, rubriques.first().deplie)
        assertFalse(rubriques.last().deplie)
    }
}
