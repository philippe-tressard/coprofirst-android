// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.ObjetCree
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.R
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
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

    /** La porte 4.54.0 ; un consommable déjà servi la prouve ouverte, la version retenue pouvant dater d'avant la mise à jour. */
    @Test
    fun leConsommableSeProposeOuLInstallationLeTient() = runTest {
        val sansStock = service.tout()
        val avecStock = sansStock + stock(2)
        fun offerts(contrat: VersionContrat, objets: List<Objet>) =
            TypeDObjet.offerts(Installation("https://residence.test", "Les Glycines", contrat.toString()), objets)
        val prets = listOf(TypeDObjet.Cle, TypeDObjet.Materiel)
        assertEquals("elle sert le contrat", TypeDObjet.entries, offerts(VersionContrat.CONSOMMABLES, sansStock))
        assertEquals("plus ancienne, elle le refuserait", prets, offerts(VersionContrat.MATERIEL_ET_CLES, sansStock))
        assertEquals("elle en sert déjà un", TypeDObjet.entries, offerts(VersionContrat.MATERIEL_ET_CLES, avecStock))
    }

    /** Le stock bouge pendant la correction : la même quantité, même écrite « 012 », ne repart pas. */
    @Test
    fun uneQuantiteInchangeeNeRepartPas() = runTest {
        val saisie = SaisieObjet.de(stock(12))
        assertNull(saisie.aCorriger().quantite)
        assertNull(saisie.copy(quantite = "012").aCorriger().quantite)
        assertEquals(13, saisie.copy(quantite = "13").aCorriger().quantite)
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
        assertNull("tous pliés à l'arrivée", etat.bandeauOuvert(sections, archives))
        assertEquals("un type seul s'ouvre sans geste", "cle", etat.bandeauOuvert(sections.take(1), archives))
        etat.bandeaux.basculer("cle", ouvert = false)
        assertEquals("cle", etat.bandeauOuvert(sections, archives))
        etat.bandeaux.basculer(EtatMateriel.ARCHIVES, ouvert = false)
        assertEquals("les Archives replient le type", EtatMateriel.ARCHIVES, etat.bandeauOuvert(sections, archives))
        assertEquals("sans Archives, un type seul s'ouvre", "cle", etat.bandeauOuvert(sections.take(1), emptyList()))
        etat.bandeaux.basculer(EtatMateriel.ARCHIVES, ouvert = true)
        assertNull("replié à la main", etat.bandeauOuvert(sections.take(1), archives))
        etat.filtrer(FiltresMateriel("ampoule"))
        assertEquals("une autre liste", "cle", etat.bandeauOuvert(sections.take(1), archives))
        etat.montrer(stock)
        assertEquals("consommable" to stock.id, etat.bandeauOuvert(sections, archives) to etat.ouvert)
        assertEquals("aucun filtre ne la cache", FiltresMateriel(), etat.filtres)
    }
}
