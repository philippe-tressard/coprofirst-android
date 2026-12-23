// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.TypeLien
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Espace CS › Fiches (coprofirst#3780, #661) : le service réel, par le client GÉNÉRÉ et greffé, contre la résidence
 * simulée — la porte de version, les filtres tels que le serveur les attend, et les deux fiches.
 */
class ServiceFichesTest {
    private val serveur = ServeurCS(contrat = VersionContrat.FICHES.toString())
    private val service = ServiceFichesApi(serveur.session)

    @After
    fun arreter() = serveur.close()

    /** 3.35 sert les fiches avec le seul `occupant` : l'app ne les lit pas, elle tairait un occupant. */
    @Test
    fun laPorteNeSOuvreQuAuContratQuiSertTousLesOccupants() {
        assertTrue(service.servies)
        listOf("3.35.0", "3.32.0", null).forEach { contrat ->
            ServeurCS(contrat).use { assertFalse("$contrat", ServiceFichesApi(it.session).servies) }
        }
    }

    @Test
    fun lesFiltresPartentTelsQueLeServeurLesAttend() = runTest {
        service.chercher(CriteresFiches())
        assertEquals("GET /api/admin/fiches/recherche?objet=personnes&a_verifier=false", serveur.residence.recues.last())
        service.chercher(
            CriteresFiches(lots = true, batiment = "1", etage = "0", nature = "cave", lien = TypeLien.BAILLEUR, bail = true, badge = false),
        )
        val requete = serveur.residence.recues.last()
        listOf("objet=lots", "batiment=1", "etage=0", "nature=cave", "lien=bailleur", "bail=true", "badge=false").forEach {
            assertTrue("$it absent de $requete", it in requete)
        }
    }

    /** Chaque lien que le site publie se demande au serveur : aucun ne se perd faute d'être connu du client (#677). */
    @Test
    fun leFiltreOffreChaqueLienPublie() {
        assertEquals(TablesEspaceCS.typesLien.map { it.second }, liens().map { it.second })
        assertEquals(listOf(TypeLien.PROPRIÉTAIRE, TypeLien.BAILLEUR, TypeLien.LOCATAIRE, TypeLien.MANDATAIRE), liens().map { it.first })
    }

    @Test
    fun toutEffacerGardeCeQuOnCherche() {
        val filtres = CriteresFiches(lots = true, batiment = "1", aVerifier = true)
        assertTrue(filtres.filtre)
        assertEquals(CriteresFiches(lots = true), filtres.effaces())
        assertFalse(filtres.effaces().filtre)
    }

    /** Le texte filtre la liste reçue ; une personne sans compte mène à sa fiche (#674), et sa pastille tient lieu de situation. */
    @Test
    fun laRechercheTapeeFiltreLaListeRecue() = runTest {
        val resultat = service.chercher(CriteresFiches())
        assertEquals(3, resultat.retenues("").size)
        assertEquals(listOf("Morgan FICTIF"), resultat.retenues("morgan locataire").map { it.servie.titre })
        val sansCompte = resultat.retenues("celeste").single()
        assertEquals(FicheVisee(TypeFiche.SansCompte, "bail-5"), sansCompte.fiche)
        assertNull(sansCompte.situation)
        val inscrite = resultat.retenues("morgan").single()
        assertEquals("Locataire", inscrite.situation)
        // Un type de fiche qu'une installation plus récente ajoute n'ouvre rien.
        assertNull(LigneTrouvee(0, inscrite.servie.copy(type = "immeuble")).fiche)
    }

    /** La réponse n'a pas d'`occupant`, dont le retrait est annoncé : la liste se lit seule, avec chacun de ses occupants. */
    @Test
    fun laFicheDUnePersonneNommeTousLesOccupants() = runTest {
        val fiche = (service.lire(FicheVisee(TypeFiche.Personne, 31)) as FicheLue.Personne).donnees
        assertEquals("Sacha EXEMPLE", fiche.compte.nomAffiche)
        val occupants = fiche.lots.orEmpty().first { it.id == 12 }.occupants.orEmpty()
        assertEquals(listOf("Morgan FICTIF" to 32, "Céleste MODÈLE" to null), occupants.map { it.nom to it.id })
        // Le lot est à deux : la fiche nomme les deux, la personne comprise (coprofirst#3954, #666).
        assertEquals(listOf(33, 31), fiche.lots.orEmpty().first { it.id == 12 }.coproprietaires.orEmpty().map { it.id })
        assertEquals(listOf(listOf(33, 31), emptyList()), fiche.acces.orEmpty().map { a -> a.porteurs.orEmpty().map { it.id } })
        assertEquals(33, fiche.affaires.orEmpty().single().auteur?.id)
        val badge = fiche.acces.orEmpty().first().lu()
        assertEquals("vigik-1", badge.id)
        assertEquals("Vigik", badge.typeLu)
        assertEquals("Remis à la livraison.", badge.commentaire)
    }

    /** La référence servie ouvre la fiche ; toutes ses coordonnées s'y lisent, et son propre nom ne mène nulle part (#674). */
    @Test
    fun laFicheDUnePersonneSansCompte() = runTest {
        val fiche = (service.lire(FicheVisee(TypeFiche.SansCompte, "bail-5")) as FicheLue.SansCompte).donnees
        assertEquals("GET /api/admin/fiches/sans-compte/bail-5", serveur.residence.recues.last())
        assertEquals("Céleste MODÈLE" to listOf("celeste@exemple.test", "c.modele@exemple.test"), fiche.nomAffiche to fiche.courriels)
        assertEquals(listOf(36), fiche.comptesDuMemeNom.orEmpty().map { it.id })
        assertNull(fiche.lots.orEmpty().single().occupants.orEmpty().single().ficheSansCompte)
        assertTrue(runCatching { service.lire(FicheVisee(TypeFiche.SansCompte, "bail-9")) }.exceptionOrNull() is ErreurService)
    }

    /**
     * Une installation 3.36 ou 3.37 ne sert ni `porteurs` ni `auteur` : la fiche se lit quand même, avec leurs noms (#666).
     * Avant la 4.2.0, aucune fiche sans compte : la ligne trouvée mène au lot, comme avant (#674).
     */
    @Test
    fun laFicheDUneInstallationPlusAncienneSeLit() = runTest {
        serveur.residence.fichesAnciennes = true
        val fiche = (service.lire(FicheVisee(TypeFiche.Personne, 31)) as FicheLue.Personne).donnees
        assertTrue(fiche.acces.orEmpty().first().let { it.porteurs.isNullOrEmpty() && it.porteurId == 31 })
        assertEquals(FicheVisee(TypeFiche.Lot, 12), service.chercher(CriteresFiches()).retenues("celeste").single().fiche)
        assertEquals("Claude FICTIF" to null, fiche.affaires.orEmpty().single().let { it.auteurNom to it.auteur })
    }

    @Test
    fun laFicheDUnLotEtUneFicheAbsente() = runTest {
        val fiche = (service.lire(FicheVisee(TypeFiche.Lot, 12)) as FicheLue.Lot).donnees
        assertEquals("Logement 31 (lot 12)", fiche.lot.nomDuLot)
        assertEquals(2, fiche.personnes.orEmpty().size)
        val refus = runCatching { service.lire(FicheVisee(TypeFiche.Lot, 999)) }.exceptionOrNull()
        assertTrue("$refus", refus is ErreurService)
    }

    @Test
    fun laFicheALaMemeAdresseQueSurLeSite() {
        assertEquals(
            "https://residence.test/espace-cs/fiches?personne=31",
            FicheVisee(TypeFiche.Personne, 31).auSite("https://residence.test"),
        )
        assertEquals(
            "https://residence.test/espace-cs/fiches?sans-compte=fichier-34",
            FicheVisee(TypeFiche.SansCompte, "fichier-34").auSite("https://residence.test"),
        )
        assertEquals("https://residence.test/espace-cs/fiches", FicheVisee.ongletAuSite("https://residence.test"))
    }
}
