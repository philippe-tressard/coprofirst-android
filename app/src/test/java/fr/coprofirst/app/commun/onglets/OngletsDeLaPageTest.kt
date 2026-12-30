// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import fr.coprofirst.app.fonctions.admin.OngletsAdmin
import fr.coprofirst.app.fonctions.admin.ServiceAbsent
import fr.coprofirst.app.fonctions.espacecs.PageEspaceCS
import fr.coprofirst.app.fonctions.profil.AccesSimules
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletDuSite
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.navigation.PagesOuvertes
import fr.coprofirst.app.navigation.ouverts
import fr.coprofirst.app.session.Installation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La barre d'une page à onglets, comme l'iOS (`CadreAOnglets`, `AdminTests`). */
class OngletsDeLaPageTest {
    private val surLeSite = OngletDuSite(OngletsSurLeSite.ID, "Sur le site", null, true)
    private val conseil = DroitsOnglet.depuis(listOf("conseil_syndical"), null, "copropriétaire_résident", estModerateur = true, accesMenu = AccesSimules.CONSEIL)
    private val admin = DroitsOnglet.depuis(listOf("propriétaire", "admin"), null, "copropriétaire_résident", estModerateur = true, accesMenu = AccesSimules.ADMINISTRATEUR)
    private val operateur = DroitsOnglet.depuis(listOf("operateur"), null, "admin_technique", estModerateur = false, accesMenu = AccesSimules.TECHNIQUE)

    private fun page(id: String, portes: Set<String>, droits: DroitsOnglet, renvoieAuSite: Boolean = false) =
        OngletsDeLaPage(id, portes, renvoieAuSite, droits, surLeSite)

    /**
     * L'Espace CS sert ces onglets, dans cet ordre : « Écrans du hall » n'en est plus depuis la
     * coupure des écrans de hall (coprofirst#3183, plancher v3.134.0, #454), comme sur l'iPhone
     * (coprofirst-ios#464) — la TV s'appaire depuis Profil › Mes TV. L'ordre est celui des rubriques
     * (tables de la v4.81.0, #809).
     */
    @Test
    fun lEspaceCSNeSertPlusLesEcransDuHall() {
        assertEquals(
            listOf("validations", "courriels", "fiches", "baux", "plan-lots", "badges", "materiel", "reporting", "annonces-hall", "annuaire"),
            OngletsDuSite.ouverts("espace-cs", conseil).map { it.id },
        )
    }

    @Test
    fun lesOngletsOuvertsDansLOrdreDuSite() {
        val onglets = page("espace-cs", setOf("badges"), conseil)
        assertEquals(OngletsDuSite.ouverts("espace-cs", conseil).map { it.id }, onglets.barre.map { it.id })
        // Un onglet non inscrit reste dans la barre : il dira « Bientôt ».
        assertTrue(onglets.barre.size > 1)
        assertEquals(emptyList<OngletDuSite>(), onglets.ailleurs)
    }

    /** Un onglet que l'installation ne sert pas (`PageAOnglets.depuis`, #660, #814) n'est ni dans la barre, ni « Bientôt ». */
    @Test
    fun unOngletAbsentNEstPasDansLaBarre() {
        val onglets = OngletsDeLaPage("espace-cs", setOf("badges", "materiel"), false, conseil, surLeSite, absents = setOf("materiel"))
        assertEquals(OngletsDuSite.ouverts("espace-cs", conseil).map { it.id } - "materiel", onglets.barre.map { it.id })
        assertTrue(onglets.ailleurs.isEmpty())
    }

    /** « Matériel & clés » (coprofirst#4362, #814) : une installation d'avant le contrat 4.47.0 n'en montre rien. */
    @Test
    fun leMaterielAttendSonContrat() {
        fun absents(contrat: String) = PageEspaceCS.absents(Installation("https://residence.example.test", "Résidence", versionContrat = contrat))
        assertEquals(setOf("materiel"), absents("4.46.9"))
        assertEquals(emptySet<String>(), absents("4.47.0"))
    }

    /** Le réglage « Badges et télécommandes », resté au site : avant le contrat 4.48.0, son adresse y ouvrirait « À traiter » (#809). */
    @Test
    fun leReglageDesBadgesAttendSonContrat() {
        fun ailleurs(contrat: String): List<String> {
            val page = OngletsAdmin.page(ServiceAbsent)
            val absents = page.absents(Installation("https://residence.example.test", "Résidence", versionContrat = contrat))
            return OngletsDeLaPage(page.id, page.ecrans.keys, page.renvoieAuSite, admin, surLeSite, absents).ailleurs.map { it.id }
        }
        assertFalse("badges" in ailleurs("4.47.0"))
        assertTrue("lots" in ailleurs("4.47.0"))
        assertTrue("badges" in ailleurs("4.48.0"))
    }

    @Test
    fun leChoixSuitLaBarre() {
        val onglets = page("espace-cs", emptySet(), conseil)
        assertEquals(onglets.barre.first(), onglets.actif(null))
        assertEquals(onglets.barre[1], onglets.actif(onglets.barre[1].id))
        // Un onglet que le compte n'ouvre plus (droits relus) : le premier.
        assertEquals(onglets.barre.first(), onglets.actif("disparu"))
    }

    @Test
    fun unePageReserveeNOffreAucunOnglet() {
        val resident = DroitsOnglet.depuis(listOf("résident"), null, "locataire", estModerateur = false, accesMenu = AccesSimules.RESIDENT)
        assertNull(page("espace-cs", setOf("validations"), resident).actif(null))
        assertNull(page("admin", setOf("utilisateurs"), conseil).actif(null))
    }

    @Test
    fun unePageQuiRenvoieAuSiteFinitParSurLeSite() {
        val onglets = page("admin", setOf("a_traiter", "utilisateurs", "telemetry", "maintenance"), admin, renvoieAuSite = true)
        assertEquals(listOf("a_traiter", "utilisateurs", "telemetry", "maintenance", OngletsSurLeSite.ID), onglets.barre.map { it.id })
        assertTrue(onglets.ailleurs.map { it.id }.containsAll(listOf("imports", "audit_lots")))
        assertTrue(onglets.ailleurs.none { it.id in setOf("a_traiter", "maintenance") })
    }

    /**
     * #697 (coprofirst#4032) : « Mes lots » n'a plus de lien vers les baux de la résidence. L'administrateur hors du conseil
     * n'a pas l'Espace CS à son menu : son chemin est sous « Audit lots », et le mène à la page du site.
     */
    @Test
    fun lAdministrateurSeulGardeUnCheminVersLesBaux() {
        val page = OngletsAdmin.page(ServiceAbsent)
        val (onglet, chemin) = page.chemins.entries.single()
        assertFalse("sans Espace CS dans l'app", PagesOuvertes.ouverte(chemin.vise.id, admin))
        assertTrue("son chemin se lit", page("admin", page.ecrans.keys, admin, renvoieAuSite = true).ailleurs.any { it.id == onglet })
        assertEquals("https://residence.test/espace-cs/baux", chemin.auSite("https://residence.test"))
        assertNull("jamais en clair", chemin.auSite("http://residence.test"))
        assertTrue("au conseil, l'onglet est dans l'app", OngletsDuSite.ouverts(chemin.vise.id, conseil).any { it.id == chemin.vise.onglet })
    }

    @Test
    fun lOperateurNOuvreQueLExploitation() {
        val onglets = page("admin", setOf("a_traiter", "utilisateurs", "telemetry", "maintenance"), operateur, renvoieAuSite = true)
        assertEquals(listOf("maintenance", OngletsSurLeSite.ID), onglets.barre.map { it.id })
        assertEquals(listOf("installation", "installations"), onglets.ailleurs.map { it.id })
    }

    @Test
    fun sansOngletAilleursPasDeSurLeSite() {
        val tous = OngletsDuSite.ouverts("admin", operateur).map { it.id }.toSet()
        assertEquals(listOf("installation", "maintenance", "installations"), page("admin", tous, operateur, renvoieAuSite = true).barre.map { it.id })
    }

    @Test
    fun chaqueOngletDuSiteASonAdresseEtSonDescriptif() {
        OngletsDuSite.parPage.forEach { (page, onglets) ->
            onglets.forEach { onglet ->
                assertTrue("$page/${onglet.id} sans adresse", OngletsDuSite.routes[page]?.get(onglet.id)?.startsWith("/") == true)
                assertTrue("$page/${onglet.id} sans descriptif", !OngletsDuSite.descriptifs[page]?.get(onglet.id).isNullOrBlank())
            }
        }
    }

    @Test
    fun unOngletDuSiteSOuvreSousLAdresseDeLaResidence() {
        val route = "/admin?onglet=imports"
        assertEquals("https://residence.example.test/admin?onglet=imports", OngletsSurLeSite.lien(route, "https://residence.example.test"))
        assertEquals("https://residence.example.test/admin?onglet=imports", OngletsSurLeSite.lien(route, "https://residence.example.test/"))
        assertEquals("https://example.com/copro/admin?onglet=imports", OngletsSurLeSite.lien(route, "https://example.com/copro"))
        // L'ancre d'un lien servi mène à l'élément dans la page (#661).
        assertEquals("https://residence.example.test/idees#idee-7", OngletsSurLeSite.lien("/idees#idee-7", "https://residence.example.test"))
        assertEquals("https://residence.example.test:8443/residence/carnet", OngletsSurLeSite.lien("/residence/carnet", "https://residence.example.test:8443"))
    }

    @Test
    fun uneRouteQuiNEstPasUnCheminNeMeneNullePart() {
        val base = "https://residence.example.test"
        assertNull(OngletsSurLeSite.lien("https://ailleurs.example.test/admin", base))
        assertNull(OngletsSurLeSite.lien("//ailleurs.example.test/admin", base))
        assertNull(OngletsSurLeSite.lien("javascript:alert(1)", base))
        assertNull(OngletsSurLeSite.lien("admin", base))
        assertNull(OngletsSurLeSite.lien("/admin", "http://residence.example.test"))
        assertNull(OngletsSurLeSite.lien("/admin", "pas une adresse"))
    }
}
