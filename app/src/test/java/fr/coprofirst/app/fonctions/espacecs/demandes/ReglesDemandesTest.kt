// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.compose.runtime.saveable.SaverScope
import fr.coprofirst.api.modeles.DemandeLigne
import fr.coprofirst.api.modeles.LigneStockOut
import fr.coprofirst.api.modeles.StatutCommande
import fr.coprofirst.api.modeles.StockOut
import fr.coprofirst.app.commun.texte.lignesDuCourriel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

/** Les règles d'écran des demandes et du stock (#812), sans serveur : les codes, les montants, les cases, et le rang d'une carte. */
class ReglesDemandesTest {
    @Test
    fun lesCodesSeSeparentParLigneVirgulePointVirguleOuTabulation() {
        assertEquals(listOf("V-1", "V-2", "V-3", "V-4", "V-5"), decouperCodes(" V-1\nV-2,V-3 ; V-4\tV-5\n\n,"))
        assertEquals("un code peut porter une espace", listOf("417D 5927"), decouperCodes("417D   5927"))
        assertEquals(emptyList<String>(), decouperCodes(" , \n"))
    }

    @Test
    fun unCodeDePlusChasseLePremierChoisi() {
        val deux = ChoixDeCodes(2, listOf("A", "B"))
        assertTrue(deux.complet)
        assertEquals(listOf("B", "C"), deux.basculer("C").choisis)
        assertEquals(listOf("B"), deux.basculer("A").choisis)
        assertEquals("un seul demandé : le nouveau remplace", listOf("B"), ChoixDeCodes(1, listOf("A")).basculer("B").choisis)
    }

    @Test
    fun unCodeEcritPrendLaPlaceDUnCodeDuStock() {
        val ecrit = ChoixDeCodes(2, listOf("A", "B")).ecrire("X")
        assertEquals(listOf("A", "X"), ecrit.retenus)
        assertEquals(listOf("C", "X"), ecrit.basculer("C").retenus)
        val trop = ecrit.ecrire("X, Y, Z")
        assertEquals(emptyList<String>(), trop.choisis)
        assertFalse("trois codes pour deux badges", trop.complet)
    }

    @Test
    fun leMontantSeSaisitEnEurosEtPartEnCentimes() {
        assertEquals(listOf(2500, 2550, 2550, 1999, 0), listOf("25", "25,5", " 25.50 ", "19,99", "0").map(::centimesLus))
        listOf("", "  ", "vingt", "-3", "1e9").forEach { assertNull(it, centimesLus(it)) }
        assertEquals(listOf("25", "25,50", "25,05", ""), listOf(2500, 2550, 2505, null).map(::eurosSaisis))
    }

    private fun ligne(type: String = "vigik", nombre: Int = 5, compte: Boolean = true, sansBatiment: Boolean = false, bas: Boolean = false, batiment: Int? = null) =
        LigneStockOut(type, "Badges", nombre, compte, sansBatiment, enAttente = 0, bas = bas, batimentId = batiment)

    @Test
    fun aInitialiserNEstPasZero() {
        assertNull(ligne().etatDuStock)
        assertEquals(EtatDeStock.Epuise, ligne(nombre = 0, bas = true).etatDuStock)
        assertEquals(EtatDeStock.ACommander, ligne(nombre = 2, bas = true).etatDuStock)
        assertEquals(EtatDeStock.AInitialiser, ligne(nombre = 0, compte = false).etatDuStock)
        assertEquals("ce qui n'a pas de bâtiment se corrige", EtatDeStock.ACorriger, ligne(nombre = 1, sansBatiment = true).etatDuStock)
        assertNull(ligne(nombre = 0, sansBatiment = true).etatDuStock)
    }

    @Test
    fun lesCasesDUneInitialisationSontCellesQuiRestentACompter() {
        val stock = StockOut(listOf(ligne(batiment = 1), ligne(batiment = 2, compte = false), ligne("telecommande"), ligne(sansBatiment = true)), totalVigik = 5, aInitialiser = true)
        val tout = CasesDeStock(stock, "")
        assertTrue(tout.initiale)
        assertEquals(listOf("vigik-2"), tout.montrees.map { it.cle })
        val telecommandes = CasesDeStock(stock, "telecommande")
        assertFalse("ce type est déjà compté", telecommandes.initiale)
        assertEquals(listOf("telecommande-tous"), telecommandes.montrees.map { it.cle })
    }

    /** Un type né depuis : l'app ne sait pas l'entrer, elle ne propose pas sa case (#424). */
    @Test
    fun unTypeInconnuNAPasDeCase() {
        val stock = StockOut(listOf(ligne("bip_a_venir", compte = false), ligne()), totalVigik = 5, aInitialiser = true)
        val tout = CasesDeStock(stock, "")
        assertEquals(listOf("vigik-tous"), tout.montrees.map { it.cle })
        assertFalse("ce que l'app ne sait pas compter ne fait pas une initialisation", tout.initiale)
        assertEquals(emptyList<String>(), CasesDeStock(stock, "bip_a_venir").montrees.map { it.cle })
    }

    /** L'écran recréé après une mise à jour de l'app : ce qu'une autre version a gardé se lit, ou se relit au serveur ; jamais une chute. */
    @Test
    fun leStockGardeDUneAutreVersionNeFaitRienTomber() {
        val cinquante = StockOut(
            (1..50).flatMap { listOf(ligne(batiment = it), ligne("telecommande", batiment = it)) }, totalVigik = 250, aInitialiser = false,
            dernierEnvoiLe = OffsetDateTime.parse("2026-12-20T09:00:00Z"),
        )
        val garde = with(STOCK_GARDE) { SaverScope { true }.save(cinquante) }!!
        assertEquals(cinquante, STOCK_GARDE.restore(garde))
        assertTrue("des compteurs, pas les codes : ${garde.length} caractères pour 50 bâtiments", garde.length < 20_000)
        assertEquals("un champ né depuis s'ignore", cinquante, STOCK_GARDE.restore(garde.replaceFirst("{", """{"a_venir": 1, """)))
        assertNull("un champ qui manque", STOCK_GARDE.restore("""{"lignes": []}"""))
        assertNull("une date illisible", STOCK_GARDE.restore(garde.replace("2026-12-20", "hier")))
    }

    private fun demandes(vararg ids: Int) = ids.map {
        DemandeLigne(it, "vigik", "Badge Vigik", 1, StatutCommande.EN_ATTENTE, OffsetDateTime.parse("2026-12-20T09:00:00Z"), "Camille EXEMPLE", "Lot 1", 1, 5)
    }

    @Test
    fun leRangDUneCarteCompteCeQuiLaPrecede() {
        val rangs = RangsDesDemandes(1, demandes(40, 41), demandes(12, 13), closesVues = true)
        assertEquals("la barre d'onglets, le titre, puis les cartes", listOf(2, 3), listOf(40, 41).map(rangs::de))
        assertEquals("après l'en-tête des closes", listOf(5, 6), listOf(12, 13).map(rangs::de))
        assertNull(rangs.de(99))
        assertEquals(7, rangs.stock)
        assertEquals("closes repliées : leur en-tête seul", 5, RangsDesDemandes(1, demandes(40, 41), demandes(12, 13), closesVues = false).stock)
        assertEquals("une liste vide le dit en un bloc", 3, RangsDesDemandes(0, emptyList(), null, closesVues = false).stock)
        assertEquals("pas lues : leur bloc, sans les closes", 2, RangsDesDemandes(0, null, null, closesVues = false).stock)
    }

    @Test
    fun uneRangeeDuCourrielDevientUneLigne() {
        assertEquals("<table><div><td>Vigik</td><td>3</td></div><div class=x></div></table>".replace(" class=x", ""), lignesDuCourriel("<table><tr class=\"a\"><td>Vigik</td><td>3</td></tr><TR></TR></table>"))
        assertEquals("un mot qui commence de même reste", "<track><p>a</p>", lignesDuCourriel("<track><p>a</p>"))
    }
}
