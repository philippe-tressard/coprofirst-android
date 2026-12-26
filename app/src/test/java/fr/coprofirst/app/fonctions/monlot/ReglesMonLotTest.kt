// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.app.commun.LibelleTeinte
import fr.coprofirst.app.commun.acces.LibellesAcces
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.constats.ConstatServi
import fr.coprofirst.app.commun.constats.LibellesConstats
import fr.coprofirst.app.commun.constats.citation
import fr.coprofirst.app.commun.onglets.DescriptifsRelus
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.navigation.RegistreDesMenus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les règles de « Mes lots & accès » (#18), celles de l'iOS (`AccesTests`) : droits, libellés, regroupements. */
class ReglesMonLotTest {
    private fun droits(statut: String?, locataire: Boolean = false, cs: Boolean = false) =
        DroitsMonLot(statut, DroitsOnglet(locataire = locataire, cs = cs))

    @Test
    fun leMenuEstInscrit() = assertTrue("mon-lot" in RegistreDesMenus.ecrans)

    @Test
    fun leLocataireNeGerePasDeBaux() {
        val d = droits("locataire", locataire = true)
        assertTrue(d.locataire)
        assertFalse(d.lisSesBaux)
        assertFalse(d.voitLocation(bauxTermines = 3))
    }

    @Test
    fun leBailleurLitSesBauxEtVoitLaGestionLocative() {
        val d = droits("copropriétaire_bailleur")
        assertTrue(d.lisSesBaux)
        assertTrue(d.voitLocation(bauxTermines = 0))
    }

    @Test
    fun leResidentNeVoitLaGestionLocativeQuAvecDesBauxTermines() {
        val d = droits("copropriétaire_résident")
        assertFalse(d.voitLocation(0))
        assertTrue(d.voitLocation(1))
    }

    /**
     * coprofirst#3918 (#656) : Gestion locative ne montre au conseil que SES baux de bailleur — ceux de la
     * résidence sont en Espace CS › Baux. Un conseil qui ne loue rien ne la voit pas, ni ne lit de baux.
     */
    @Test
    fun leConseilNeLitQueSesBauxDeBailleur() {
        val conseil = droits("mandataire", cs = true)
        assertFalse(conseil.lisSesBaux)
        assertFalse(conseil.voitLocation(bauxTermines = 0))
        val conseilBailleur = droits("copropriétaire_bailleur", cs = true)
        assertTrue(conseilBailleur.lisSesBaux)
        assertTrue(conseilBailleur.voitLocation(bauxTermines = 0))
    }

    /** « Nouvel accès » n'est offert qu'à qui a un lot : la route exige qu'il soit le sien. */
    @Test
    fun nouvelAccesExigeUnLot() {
        assertFalse(droits(null).peutDemander(emptyList()))
        assertTrue(droits(null).peutDemander(listOf(LotDuCompte(1, "1"))))
    }

    /** « Gestion locative » : ouverte par le site à tous, masquée à qui ne gère pas de bail. */
    @Test
    fun laGestionLocativeSeMasqueSansBail() {
        assertEquals(listOf("lots", "badges", "telecommandes", "fiche"), droits("locataire", locataire = true).onglets(0).map { it.id })
        assertEquals(listOf("lots", "badges", "telecommandes", "location", "fiche"), droits("copropriétaire_bailleur").onglets(0).map { it.id })
    }

    /** #696 : « Ma fiche » est à tous les profils. */
    @Test
    fun maFicheEstAChacun() {
        listOf(droits("locataire", locataire = true), droits("copropriétaire_bailleur"), droits("mandataire", cs = true), droits(null))
            .forEach { assertEquals("fiche", it.onglets(0).last().id) }
    }

    /** Les onglets d'accès décrivent la page web : leur descriptif se tait, celui des lots reste (#418). */
    @Test
    fun lesDescriptifsDesAccesSeTaisent() {
        assertEquals(null, DescriptifsRelus.affiche(DroitsMonLot.PAGE, DroitsMonLot.ONGLET_BADGES))
        assertEquals(null, DescriptifsRelus.affiche(DroitsMonLot.PAGE, DroitsMonLot.ONGLET_TELECOMMANDES))
        assertEquals(OngletsDuSite.descriptifs.getValue(DroitsMonLot.PAGE)[DroitsMonLot.ONGLET_LOTS], DescriptifsRelus.affiche(DroitsMonLot.PAGE, DroitsMonLot.ONGLET_LOTS))
    }

    @Test
    fun lesLibellesViennentDesTablesGenerees() {
        assertEquals(LibelleTeinte("Perdu", "badge-red"), LibellesAcces.statutAcces("perdu"))
        assertEquals("En cours de sortie", LibellesMonLot.statutBail("en_cours_sortie").libelle)
        assertEquals("📡 Télécommande parking", LibellesAcces.typeAcces("telecommande"))
        // #430 : une valeur inconnue se dit par la phrase de sa nature, jamais par son code.
        assertEquals(LibelleTeinte(ReplisServis.ETAT, "badge-gray"), LibellesAcces.statutAcces("inconnu"))
        assertEquals(ReplisServis.TYPE, LibellesAcces.typeAcces("inconnu"))
        assertEquals(ReplisServis.TYPE, LibellesMonLot.typeObjet("inconnu"))
        assertEquals(LibelleTeinte.brut(ReplisServis.VALEUR), LibellesConstats.gravite("inconnue"))
    }

    /** `lotTypeLabel`, `etageLabel` ne sont pas recopiés : le libellé servi, sinon la donnée brute. */
    @Test
    fun leLotSAfficheCommeLApiLeSert() {
        val brut = LotDuCompte(417, "417", type = "cave", etage = -1, libelleTypeComplet = "", etageLibelle = "")
        assertEquals("cave", brut.typeLu)
        assertEquals("-1", brut.etageLu)
        assertEquals("sans bâtiment ni nom servi", "Lot 417", brut.intitule("Lot 417"))
        assertEquals("—", LotDuCompte(1, "1").typeLu)
    }

    @Test
    fun lesConstatsSeRangentDuPlusGrave() {
        val rangs = LibellesConstats.ordonner(
            listOf(ConstatServi("a", "information", ""), ConstatServi("b", "nouvelle", ""), ConstatServi("c", "bloquant", "")),
        ).map { it.code }
        assertEquals(listOf("c", "a", "b"), rangs)
    }

    /** #609, comme le site : « Lot » ne précède que des lots, les objets sans lot suivent, ou paraissent seuls. */
    @Test
    fun unConstatCiteSesLotsPuisSesObjets() {
        assertEquals("Lots 110, 112${Separateur.point}télécommande TC-0003, badge V-0001",
            citation("Lots 110, 112", listOf("télécommande TC-0003", "badge V-0001")))
        assertEquals("télécommande TC-0003", citation(null, listOf("télécommande TC-0003")))
        assertEquals("Lot 12", citation("Lot 12", emptyList()))
        assertNull("rien de cité, aucune ligne", citation(null, emptyList()))
    }

    @Test
    fun lesBauxSeGroupentParLocataire() {
        val baux = listOf(bail(3, locataire = 81), bail(4, locataire = null), bail(2, locataire = 81))
        assertEquals(listOf("81", "ext_4"), GroupesDeBaux.parLocataire(baux).map { it.cle })
        assertEquals(listOf(3, 2), GroupesDeBaux.parLocataire(baux)[0].baux.map { it.id })
    }

    /** #664 : la clé servie fait la personne — sans compte, le même nom sur trois lots est UNE carte. */
    /** #734 : l'arrivant enregistré avant le départ de l'ancien attend ; la carte du lot nomme qui est là, quel que soit l'ordre reçu. */
    @Test
    fun leLotNommeQuiEstLaPasLArrivantQuiAttend() {
        val attendu = bail(9, 56)
        val occupant = bail(7, 81).copy(statut = "en_cours_sortie", dateSortieReelle = "2099-03-31")
        val lot = occupant.lotId
        listOf(listOf(attendu, occupant), listOf(occupant, attendu)).forEach { assertEquals(7, GroupesDeBaux.enPlace(it, lot)?.id) }
        assertEquals("sans sortie enregistrée, le premier servi", 9, GroupesDeBaux.enPlace(listOf(attendu), lot)?.id)
        assertNull(GroupesDeBaux.enPlace(listOf(occupant), lot + 1))
        assertNull("terminé, sa date est une sortie réelle", occupant.copy(statut = "termine").sortieEnregistree)
    }

    @Test
    fun laPersonneServieReunitSesBaux() {
        val cle = "nom:camille exemple"
        val baux = listOf(bail(3, null).copy(personne = cle), bail(4, 81).copy(personne = "compte:81"), bail(5, null).copy(personne = cle))
        assertEquals(listOf(cle to listOf(3, 5), "compte:81" to listOf(4)), GroupesDeBaux.parLocataire(baux).map { g -> g.cle to g.baux.map { it.id } })
    }

    @Test
    fun laVueParLocataireRattacheLesObjetsConfies() {
        val b = bail(3, locataire = 81, email = " Locataire@Exemple.test ")
        val autre = bail(5, locataire = 82, email = "locataire@exemple.test")
        val confie = AccesDetenu(1, "X", "actif", "vigik", chezLocataire = true, bailId = 3)
        val garde = AccesDetenu(2, "Y", "actif", "vigik", chezLocataire = false, bailId = 3)
        val groupes = GroupeAcces.grouper(listOf(b, autre), listOf(confie, garde))
        assertEquals("un même courriel, un même locataire", 1, groupes.size)
        assertEquals(listOf(3, 5), groupes[0].bauxIds)
        assertEquals(listOf(confie), groupes[0].objets)
        // Chez le locataire du lot, sans qu'un bail l'ait remis (coprofirst#3955) : sien.
        val sansBail = AccesDetenu(4, "Z", "actif", "vigik", chezLocataire = true, lotId = b.lotId)
        assertEquals(listOf(sansBail), GroupeAcces.grouper(listOf(b), listOf(sansBail))[0].objets)
        assertTrue(GroupeAcces.grouper(listOf(b), listOf(sansBail.copy(lotId = b.lotId + 1)))[0].objets.isEmpty())
    }

    @Test
    fun unAccesPerduLeResteSansRelire() {
        val lues = DonneesAcces(listOf(AccesDetenu(12, "A", "actif", "vigik")), listOf(AccesDetenu(21, "T", "actif", "telecommande")), emptyList())
        val apres = lues.marquerPerdu(lues.vigiks[0])
        assertEquals("perdu", apres.vigiks[0].statut)
        assertEquals("actif", apres.telecommandes[0].statut)
    }

    /** #632 : le serveur efface la fiche de la personne extérieure d'un badge perdu ; l'écran aussi, sans relire. */
    @Test
    fun unAccesPerduNAPlusDePersonneExterieure() {
        val confie = AccesDetenu(11, "A", "actif", "vigik", personneExterieure = PersonneExterieure("Infirmière", "Lucie EXEMPLE"), peutConfier = true)
        val apres = DonneesAcces(listOf(confie), emptyList(), emptyList()).marquerPerdu(confie)
        assertNull(apres.vigiks[0].personneExterieure)
        assertFalse(apres.vigiks[0].confiable)
    }

    private fun bail(id: Int, locataire: Int?, email: String? = null) = Bail(
        id = id, lotId = 15, statut = "actif", locataireId = locataire, locatairePrenom = "Locataire",
        locataireNom = "du lot", locataireEmail = email, dateEntree = "2025-09-01",
    )
}
