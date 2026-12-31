// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.ObjetCree
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.R
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Le stock d'un consommable (coprofirst#4415, #831), par le client GÉNÉRÉ, et les bandeaux de la liste. */
class StockTest {
    private val banc = ServeurCS(VersionContrat.CONSOMMABLES.toString())
    private val service = ServiceMaterielApi(banc.session)

    private suspend fun stock(reste: Int): Objet {
        banc.residence.materiel.poser(FixturesMateriel.avecUnStock(reste))
        return service.tout().first { it.stock }
    }

    @After
    fun arreter() = banc.close()

    @Test
    fun onEnPrendUnEtOnEnAjoute() = runTest {
        val stock = stock(1)
        assertTrue(stock.aPrendre)
        assertFalse(stock.sePrete)
        val vide = service.consommer(stock.id)
        assertEquals("POST /api/materiel/6/consommer", banc.residence.recues.last().trim())
        assertEquals(0 to ObjetRead.Etat.EPUISE, vide.quantite to vide.etat)
        assertFalse("épuisé, on n'en prend plus", vide.aPrendre)
        assertNull("qui l'a pris ne se note pas", vide.vuParNom)
        assertTrue(SuiviObjet.Epuise.retient(vide))
        assertFalse(SuiviObjet.Epuise.retient(stock))
        try {
            service.consommer(stock.id)
            fail("le serveur devait refuser")
        } catch (e: ErreurService.Refus) {
            assertEquals("Le stock est épuisé : rafraîchissez la page.", e.phraseServie)
        }
        assertEquals("ce qu'on ajoute s'additionne", 12, service.reapprovisionner(stock.id, 12).quantite)
        assertEquals("POST /api/materiel/6/reapprovisionner {\"nombre\":12}", banc.residence.recues.last())
    }

    @Test
    fun laPastilleDitCeQuIlReste() = runTest {
        val stock = stock(12).copy(aVerifier = false)
        assertEquals(listOf(PastilleObjet.Stock(12, "badge-green")), stock.pastilles())
        assertEquals(listOf(PastilleObjet.Etat(R.string.stock_epuise, "badge-red")), stock.copy(quantite = 0, etat = ObjetRead.Etat.EPUISE).pastilles())
    }

    @Test
    fun lEpuiseNeSeFiltreQueLaOuUnStockExiste() {
        assertEquals(SuiviObjet.entries, SuiviObjet.offerts(TypeDObjet.entries))
        assertFalse(SuiviObjet.Epuise in SuiviObjet.offerts(listOf(TypeDObjet.Cle, TypeDObjet.Materiel)))
    }

    @Test
    fun laQuantiteSuitLesBornesDuType() {
        val ampoules = SaisieObjet(libelle = "Pile AA", rangement = "Loge").de(TypeDObjet.Consommable).copy(quantite = "0")
        assertTrue("un stock vide se saisit", ampoules.complete)
        assertEquals(ObjetCree.Nature.CONSOMMABLE to 0, ampoules.aCreer().let { it.nature to it.quantite })
        assertTrue(ampoules.copy(quantite = "999").complete)
        assertFalse(ampoules.copy(quantite = "1000").complete)
        assertEquals("zéro ne se dit pas d'une clé", "1", ampoules.de(TypeDObjet.Cle).quantite)
        assertEquals("trois se disent des deux", "3", ampoules.copy(quantite = "3").de(TypeDObjet.Materiel).quantite)
    }

    @Test
    fun unBandeauParTypePresentEtLInconnuFermeLaMarche() = runTest {
        val stock = stock(2)
        val tous = service.tout().filterNot { it.archivee }
        assertEquals(listOf("cle", "materiel", "consommable"), tous.parType().map { it.code })
        val inconnu = stock.copy(id = 7, nature = ObjetRead.Nature.UNKNOWN_DEFAULT_OPEN_API)
        assertEquals(listOf("cle", "materiel", "consommable", "inconnu"), (listOf(inconnu) + tous).parType().map { it.code })
        assertEquals("rien n'y manque", tous.size + 1, (tous + inconnu).parType().sumOf { it.objets.size })
    }

    @Test
    fun unSeulBandeauSOuvre() = runTest {
        val stock = stock(2)
        val sections = service.tout().filterNot { it.archivee }.parType()
        val archives = service.tout().filter { it.archivee }
        val etat = EtatMateriel()
        assertNull("tous pliés à l'arrivée", etat.ouverte(sections, archives))
        assertEquals("un type seul s'ouvre sans geste", sections.take(1).single(), etat.ouverte(sections.take(1), archives))
        etat.plier("cle", ouvert = false)
        assertEquals("cle", etat.ouverte(sections, archives)?.code)
        etat.plier(EtatMateriel.ARCHIVES, ouvert = false)
        assertTrue(etat.archivesOuvertes(archives))
        assertNull("les Archives replient le type", etat.ouverte(sections, archives))
        etat.plier(EtatMateriel.ARCHIVES, ouvert = true)
        assertNull("replié à la main", etat.ouverte(sections.take(1), archives))
        etat.filtrer(FiltresMateriel("ampoule"))
        assertEquals("une autre liste", "cle", etat.ouverte(sections.take(1), archives)?.code)
        etat.montrer(stock)
        assertEquals("consommable" to stock.id, etat.ouverte(sections, archives)?.code to etat.ouvert)
        assertEquals("aucun filtre ne la cache", FiltresMateriel(), etat.filtres)
    }
}
