// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class InstallationTest {
    private val adresse = AdresseInstallation.normaliser("residence.exemple.test")!!
    private val plancher = VersionContrat.PLANCHER

    private fun refus(cles: Map<String, String?>): ErreurService = try {
        Installation.depuisConfig(adresse, cles)
        fail("acceptée : $cles")
        error("inaccessible")
    } catch (erreur: ErreurService) {
        erreur
    }

    @Test
    fun versionsSeComparentParLeursNombres() {
        assertTrue(VersionContrat.lire("1.10.0")!! > VersionContrat.lire("1.9.9")!!)
        assertEquals(VersionContrat(1, 27, 0), VersionContrat.lire(" 1.27.0 "))
        listOf(null, "", "1.27", "v1.27.0", "1.27.0-rc1").forEach { assertNull(VersionContrat.lire(it)) }
    }

    @Test
    fun configDUneResidence() {
        val installation = Installation.depuisConfig(
            adresse,
            mapOf("site_nom" to "Les Glycines", "version_contrat" to plancher.toString(), "autre" to "x"),
        )
        assertEquals(Installation("https://residence.exemple.test", "Les Glycines", plancher.toString()), installation)
    }

    @Test
    fun laPaletteServieEstGardee() {
        val avec = Installation.depuisConfig(adresse, mapOf("site_nom" to "Prune", "site_palette" to "prune"))
        assertEquals("prune", avec.codePalette)
        assertNull(Installation.depuisConfig(adresse, mapOf("site_nom" to "Sans", "site_palette" to " ")).codePalette)
    }

    @Test
    fun sansNomCeNEstPasCoproFirst() {
        assertSame(ErreurService.PasCoproFirst, refus(emptyMap()))
        assertSame(ErreurService.PasCoproFirst, refus(mapOf("site_nom" to "  ")))
    }

    @Test
    fun contratSousLePlancherRefuse() {
        // La version juste sous le plancher, quel qu'il soit (2.0.0 → 1.99.99).
        val dessous = when {
            plancher.correctif > 0 -> VersionContrat(plancher.majeure, plancher.mineure, plancher.correctif - 1)
            plancher.mineure > 0 -> VersionContrat(plancher.majeure, plancher.mineure - 1, 99)
            else -> VersionContrat(plancher.majeure - 1, 99, 99)
        }
        assertSame(
            ErreurService.ResidenceAMettreAJour,
            refus(mapOf("site_nom" to "Ancienne", "version_contrat" to dessous.toString())),
        )
    }

    @Test
    fun contratAbsentOuPlusRecentAccepte() {
        Installation.depuisConfig(adresse, mapOf("site_nom" to "Sans version"))
        Installation.depuisConfig(adresse, mapOf("site_nom" to "Récente", "version_contrat" to "99.0.0"))
    }

    private fun servi(v: String?) = Installation("https://glycines.exemple.test", "Les Glycines", versionContrat = v)

    /**
     * #282 : une porte au-dessus du plancher s'ouvre au contrat servi qui l'atteint, jamais sans
     * contrat lisible. Une porte fictive éprouve le mécanisme.
     */
    @Test
    fun unePorteSOuvreAuContratQuiLAtteint() {
        val porte = VersionContrat(plancher.majeure, plancher.mineure + 1, 0)
        assertTrue(servi(porte.toString()).sert(porte))
        assertTrue(servi(VersionContrat(plancher.majeure + 1, 0, 0).toString()).sert(porte))
        assertFalse(servi(plancher.toString()).sert(porte))
        assertFalse(servi(null).sert(porte))
    }

    /**
     * #311 : la modération (contrat 2.9.0, coprofirst#2861) et le relais des push (2.10.0,
     * coprofirst#2789) sont AU PLANCHER — offerts sans porte à toute installation qui dit son
     * contrat ; un contrat absent ou illisible n'ouvre rien, comme l'iOS.
     */
    @Test
    fun laModerationEtLeRelaisSontOffertsAuPlancher() {
        assertTrue("le plancher ne sert plus la modération : lui remettre une porte", plancher >= VersionContrat(2, 9, 0))
        assertTrue("le plancher ne relaie plus FCM : lui remettre une porte", plancher >= VersionContrat(2, 10, 0))
        assertTrue(servi(VERSION_CONTRAT_PLANCHER).sertLePlancher)
        assertTrue(servi("99.0.0").sertLePlancher)
        assertFalse("contrat absent", servi(null).sertLePlancher)
        assertFalse("contrat illisible", servi("2.10").sertLePlancher)
    }

    /**
     * #409 : l'agenda d'une affaire (contrat 2.15.0, #412) et le registre du Fil (2.17.0, #423)
     * sont AU PLANCHER v3.130.1 — leurs portes, leur greffe et la règle locale de l'urgence sont
     * retirées ; « Ajouter à mon agenda » ne suit que `agenda_propose`, l'urgence que le registre.
     */
    @Test
    fun lAgendaEtLeRegistreSontAuPlancher() {
        assertTrue("le plancher ne sert plus l'agenda : lui remettre une porte", plancher >= VersionContrat(2, 15, 0))
        assertTrue("le plancher ne sert plus le registre du Fil : lui remettre une porte et la règle locale", plancher >= VersionContrat(2, 17, 0))
    }

    /**
     * #447 : la TV du compte (contrat 2.18.0, #431) et la mesure par jeton de la montre (2.19.0,
     * #434) sont AU PLANCHER v3.133.14 — leurs portes et la greffe de /televisions sont retirées ;
     * Mes TV et la mesure de la montre suivent `sertLePlancher`.
     */
    @Test
    fun lesTVEtLaMesureParJetonSontAuPlancher() {
        assertTrue("le plancher ne sert plus les TV : leur remettre une porte et la greffe", plancher >= VersionContrat(2, 18, 0))
        assertTrue("le plancher ne sert plus la mesure par jeton : lui remettre une porte", plancher >= VersionContrat(2, 19, 0))
    }

    /**
     * #603 : le constat des télécommandes et les champs du parc (contrat 3.14.0, coprofirst#3702, #607),
     * puis les objets sans lot d'un constat (3.15.0, #609) sont AU PLANCHER v3.158.1 — la greffe et la
     * porte de `ServiceBadgesApi.constatsTelecommandes` sont retirées.
     */
    @Test
    fun lesConstatsDesTelecommandesSontAuPlancher() {
        assertTrue("le plancher ne sert plus le constat des télécommandes : lui remettre une porte et la greffe", plancher >= VersionContrat(3, 14, 0))
        assertTrue("le plancher ne sert plus les objets d'un constat : leur remettre la greffe", plancher >= VersionContrat(3, 15, 0))
    }

    /**
     * #639 : du reclassement d'un dossier (contrat 3.17.0) au plan des lots (4.12.0) et à « Ma fiche » (4.14.0), tout ce qui
     * était greffé est AU PLANCHER v4.38.0 — les portes et les écrans d'une installation plus ancienne sont retirés.
     */
    @Test
    fun duReclassementAMaFicheToutEstAuPlancher() {
        assertTrue("le plancher ne sert plus « Ma fiche » : lui remettre une porte et la greffe", plancher >= VersionContrat(4, 14, 0))
    }

    /**
     * #724 : de l'alerte détaillée (contrat 4.17.0) à l'arrivée déclarée (4.28.0), tout ce qui était greffé est AU PLANCHER
     * v4.52.1 — les portes et les écrans d'une installation plus ancienne sont retirés.
     */
    @Test
    fun deLAlerteDetailleeALArriveeToutEstAuPlancher() {
        assertTrue("le plancher ne sert plus l'arrivée déclarée : lui remettre une porte et la greffe", plancher >= VersionContrat(4, 28, 0))
    }

    /**
     * #747 : les départs (contrat 4.30.0) et l'accord à la mesure d'audience (4.32.0) sont AU PLANCHER v4.60.1 — leurs portes,
     * et le refus des statistiques d'avant la question, sont retirés.
     */
    @Test
    fun lesDepartsEtLAccordALaMesureSontAuPlancher() {
        assertTrue("le plancher ne sert plus l'accord à la mesure : lui remettre une porte et la greffe", plancher >= VersionContrat(4, 32, 0))
    }

    /**
     * #782 : des lots du nom (contrat 4.33.0) à « À confirmer » (4.41.0) — la question de la mesure (4.37.0), « Non, anonyme » (4.38.0),
     * l'effacement immédiat du compte (4.39.0) et le stand-by (4.40.0) compris —, tout est AU PLANCHER v4.69.3 : aucune porte ne reste.
     */
    @Test
    fun desLotsDuNomAAConfirmerToutEstAuPlancher() {
        assertTrue("le plancher ne sert plus « À confirmer » : lui remettre une porte et la greffe", plancher >= VersionContrat(4, 41, 0))
    }

    /**
     * #803 : du second locataire d'un lot (contrat 4.42.0, #788) aux demandes de badge (4.48.0, #812), tout ce qui était greffé
     * jusqu'au contrat 4.49.0 est AU PLANCHER v4.82.4 — les six portes et les écrans d'avant sont retirés.
     */
    @Test
    fun lesBadgesEtLeMaterielSontAuPlancher() {
        assertTrue("le plancher ne les sert plus : leur remettre une porte et la greffe", plancher >= VersionContrat(4, 49, 0))
    }

    /**
     * #863 : le stock d'un consommable (contrat 4.54.0, #831), la recherche des courriels (4.55.0, #833) et le périmètre du rangement
     * (4.56.0, #838) sont AU PLANCHER v4.92.3 : aucune porte ne reste.
     */
    @Test
    fun duStockAuPerimetreDuRangementToutEstAuPlancher() {
        assertTrue("le plancher ne les sert plus : leur remettre une porte et la greffe", plancher >= VersionContrat(4, 56, 0))
    }

    /** #724 : un contrat gardé sous le plancher se relit ; non dit ou illisible, il ne dit rien de tel. */
    @Test
    fun unContratGardeSousLePlancherEstARelire() {
        assertTrue(servi("1.0.0").sousLePlancher)
        for (contrat in listOf(VERSION_CONTRAT_PLANCHER, "99.0.0", "2.10", null)) assertFalse("$contrat", servi(contrat).sousLePlancher)
    }

    /** #485 : la version logicielle servie se lit ; une porte logicielle s'ouvre à celle qui l'atteint. */
    @Test
    fun laVersionLogicielleSeLitEtOuvreSaPorte() {
        fun logiciel(valeur: String?) =
            Installation.depuisConfig(adresse, mapOf("site_nom" to "Les Glycines", "version_logicielle" to valeur))
        val porte = VersionContrat(3, 147, 0)
        assertEquals("3.147.0", logiciel("3.147.0").versionLogicielle)
        assertTrue(logiciel("3.147.0").sertLeLogiciel(porte))
        assertTrue(logiciel("3.150.2").sertLeLogiciel(porte))
        assertFalse(logiciel("3.146.0").sertLeLogiciel(porte))
        assertFalse("absente", logiciel(null).sertLeLogiciel(porte))
        assertFalse("illisible", logiciel("v3.147.0").sertLeLogiciel(porte))
    }

    /** #233 : `installation_suspendue` est une CHAÎNE ; « 1 » seul suspend ; absente, rien. */
    @Test
    fun laSuspensionSeLitDansLaChaineServie() {
        fun suspendue(valeur: String?) =
            Installation.depuisConfig(adresse, mapOf("site_nom" to "Les Glycines", "installation_suspendue" to valeur)).suspendue
        assertTrue(suspendue("1"))
        assertTrue(suspendue(" 1 "))
        assertFalse(suspendue("0"))
        assertFalse(suspendue(null))
        assertFalse("un booléen JSON n'est pas la forme servie", suspendue("true"))
        assertFalse(Installation.depuisConfig(adresse, mapOf("site_nom" to "Les Glycines")).suspendue)
    }
}
