// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.charte.Palettes
import fr.coprofirst.app.commun.plan.ServicePlan
import fr.coprofirst.app.commun.plan.TeintesDuPlan
import fr.coprofirst.app.commun.plan.Vue
import fr.coprofirst.app.commun.plan.niveauxDe
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le plan des lots (coprofirst#3931, #660) : le service réel, par le client GÉNÉRÉ et greffé, contre la résidence simulée — la
 * porte de version, le dessin en mètres, et le choix de l'étage ouvert.
 */
class PlanDesLotsTest {
    private val serveur = ServeurCS(contrat = VersionContrat.PLAN_DES_LOTS.toString())
    private val service = checkNotNull(ServicePlan.de(serveur.session))

    @After
    fun arreter() = serveur.close()

    @Test
    fun uneInstallationQuiNeSertPasLePlanNEnMontreRien() {
        listOf("4.11.0", "3.16.0", null).forEach { contrat ->
            ServeurCS(contrat).use {
                assertNull("$contrat", ServicePlan.de(it.session))
                assertEquals("$contrat", setOf(ONGLET_PLAN_DES_LOTS), PageEspaceCS.absents(it.session.installation))
            }
        }
        assertTrue(PageEspaceCS.absents(serveur.session.installation).isEmpty())
    }

    @Test
    fun unEtageSeLitEnMetres() = runTest {
        val etage = service.niveau(3)
        assertEquals(Vue(0f, 0f, 20f, 12f), etage.cadre)
        assertEquals(listOf("Logement 31 (lot 12)", "Logement 32 (lot 13)", ""), etage.zones.map { it.nom })
        assertEquals(1, etage.zones.first().seuils.size)
        assertEquals(listOf("extincteur" to 0, "sortie_parking" to 90), etage.signes.map { it.nature to it.angle })
        assertFalse(etage.entrees.single().aCeNiveau)
        val sousSol = service.niveau(9)
        assertEquals(2, sousSol.portions.size)
        // Les numéros d'une pièce, tels que l'API les joint.
        assertEquals("46", sousSol.nommantSeuls(setOf(46)).zones.first().libelle)
    }

    /** Un signe et une teinte nés après cette version : l'étage se lit, la teinte se peint en partie commune, le signe ne se dessine pas. */
    @Test
    fun unPlanPlusRecentQueLAppSeLit() = runTest {
        serveur.residence.planPlusRecent = true
        val etage = service.niveau(3)
        val couleurs = Palettes.pour(null).clair
        assertEquals("teinte_a_venir", etage.zones.last().teinte)
        assertEquals(TeintesDuPlan.de("commune", couleurs), TeintesDuPlan.de("teinte_a_venir", couleurs))
        assertEquals(listOf(true, false), etage.signes.map { TeintesDuPlan.signe(it.nature, couleurs) != null })
    }

    @Test
    fun laFicheNeLitQueLesEtagesDeSesLots() = runTest {
        assertEquals(listOf(3), service.niveauxDe(setOf(12, 45)).map { it.id })
        assertEquals(listOf("GET /api/plan/niveaux", "GET /api/plan/niveaux/3"), serveur.residence.recues.toList())
        assertTrue(service.niveauxDe(emptySet()).isEmpty())
    }

    @Test
    fun laResidenceNeMontreQueSesBatiments() = runTest {
        val residence = checkNotNull(service.residence())
        assertEquals(listOf("Bât. A", "Bât. B"), residence.batiments.map { it.libelle })
        assertEquals(1, residence.parcelles.size)
    }

    @Test
    fun laCoupeRangeTousLesLotsEtSeCherche() = runTest {
        val coupe = service.coupe()
        assertEquals(9, coupe.lots.size)
        assertEquals(listOf(52), coupe.lots.filter { it.repondA("place 7") }.map { it.id })
        assertEquals(listOf(45), coupe.lots.filter { it.repondA("45") }.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), listOf(13, 21, 52, 99).map(coupe::rangDuBloc))
        assertEquals(1, coupe.sousSols.single().photos.size)
    }

    @Test
    fun lEtageOuvertSuitLeLotDemandeLaRechercheEtLeChoix() = runTest {
        val etages = EtagesOfferts(service.niveaux())
        assertEquals(listOf("Bât. A", "Bât. B"), etages.batiments)
        // De bas en haut, le sous-sol commun dans la rangée de chaque bâtiment.
        assertEquals(listOf(9, 1, 3), etages.etages("Bât. A").map { it.id })
        assertEquals(listOf(9, 4), etages.etages("Bât. B").map { it.id })

        val depart = etages.suivre(null, null, emptySet())
        assertEquals(EtageChoisi("Bât. A", 1), depart)
        assertEquals(EtageChoisi("Bât. A", 3), etages.suivre(null, 12, emptySet()))
        assertEquals(EtageChoisi("Bât. B", 4), etages.suivre(depart, 12, setOf(21)))
        // Rien de trouvé ici : on reste où l'on est.
        assertEquals(depart, etages.suivre(depart, null, setOf(45)))
        // Un sous-sol commun garde le bâtiment qu'on regardait.
        assertEquals(EtageChoisi("Bât. B", 9), etages.suivre(EtageChoisi("Bât. B", 4), null, setOf(46)))

        assertEquals(EtageChoisi("Bât. B", 4), etages.allerA("Bât. B", depart))
        assertEquals(EtageChoisi("Bât. B", 4), etages.allerA("Bât. B", EtageChoisi("Bât. A", 3)))
        assertEquals(EtageChoisi("Bât. B", 9), etages.allerA("Bât. B", EtageChoisi("Bât. A", 9)))
    }

    @Test
    fun uneFicheSeRetrouveParSaCle() {
        assertEquals(FicheVisee(TypeFiche.Lot, "34"), FicheVisee.deCle("lot.34"))
        assertNotNull(FicheVisee.deCle(FicheVisee(TypeFiche.SansCompte, "bail-5").cle))
        assertNull(FicheVisee.deCle("autre.3"))
    }
}
