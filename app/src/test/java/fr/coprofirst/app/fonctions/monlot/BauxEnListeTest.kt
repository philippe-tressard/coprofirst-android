// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La liste des baux (coprofirst#4364) : ce qu'elle cherche, comment elle nomme le bailleur, ce qu'elle ouvre. */
class BauxEnListeTest {
    private fun bail(id: Int, lot: Int, nom: String, bailleur: String? = null, courriel: String? = null, telephone: String? = null) = Bail(
        id = id, lotId = lot, statut = "actif", dateEntree = "2026-01-05", locataireNomServi = nom, bailleurNom = bailleur,
        locataireEmail = courriel, locataireTelephone = telephone, personne = "nom:${nom.lowercase()}",
    )

    private val lieux = mapOf(1 to "Bât. A / Logement 21 (lot 15)", 2 to "Bât. B / Parking 12 (lot 450)", 3 to "Cave 7 (lot 77)")

    /** Camille sur deux lots et deux bailleurs ; Céleste sur un, dont personne ne connaît le bailleur. */
    private val groupes = GroupesDeBaux.parLocataire(
        listOf(
            bail(1, 1, "Camille EXEMPLE", "Dominique FICTIF", "camille@exemple.test", "06 39 98 00 22"),
            bail(2, 2, "Camille EXEMPLE", "Marc FICTIF"),
            bail(3, 3, "Céleste ESSAI", ""),
        ),
    )

    private fun trouvees(recherche: String) = BauxEnListe.chercher(groupes, lieux, recherche).map { it.baux.map(Bail::id) }

    @Test
    fun laRechercheTrouveSansAccentsEtGardeTousLesLots() {
        assertEquals(listOf(listOf(3)), trouvees("celeste"))
        // Chaque champ d'une personne : le bailleur, le lot, le courriel, le téléphone écrit ou d'un seul tenant.
        listOf("dominique", "marc fictif", "parking 12", "lot 450", "camille@exemple", "06 39 98", "0639980022").forEach {
            assertEquals(it, listOf(listOf(1, 2)), trouvees(it))
        }
        // Tous les mots, dans n'importe quel ordre et sur des champs différents.
        assertEquals(listOf(listOf(1, 2)), trouvees("parking EXEMPLE"))
        assertEquals(emptyList<List<Int>>(), trouvees("camille cave"))
        assertEquals(listOf(listOf(1, 2), listOf(3)), trouvees("  "))
    }

    @Test
    fun leBailleurSeNommeOuSeTait() {
        assertNull("un serveur plus ancien n'en sert aucun", BauxEnListe.bailleurs(listOf(bail(1, 1, "A"))))
        assertEquals(BauxEnListe.Bailleurs(emptyList(), parLot = false), BauxEnListe.bailleurs(listOf(bail(1, 1, "A", ""), bail(2, 2, "A", ""))))
        assertEquals(BauxEnListe.Bailleurs(listOf("B"), parLot = false), BauxEnListe.bailleurs(listOf(bail(1, 1, "A", "B"), bail(2, 2, "A", "B"))))
        assertEquals(BauxEnListe.Bailleurs(listOf("B", "C"), parLot = true), BauxEnListe.bailleurs(listOf(bail(1, 1, "A", "B"), bail(2, 2, "A", "C"))))
        // Un nom sur un lot, inconnu sur l'autre : chaque lot dit ce qu'il en sait.
        assertEquals(BauxEnListe.Bailleurs(listOf("B"), parLot = true), BauxEnListe.bailleurs(listOf(bail(1, 1, "A", "B"), bail(2, 2, "A", ""))))
    }

    @Test
    fun unSeulOuvertEtLeSeulSOuvreSansGeste() {
        val est = { e: Int, choix: Int -> e == choix }
        assertNull("plusieurs : tout est replié à l'arrivée", ouvertOuSeul(listOf(1, 2), null, est))
        assertEquals(2, ouvertOuSeul(listOf(1, 2), 2, est))
        assertEquals("le seul s'ouvre", 7, ouvertOuSeul(listOf(7), null, est))
        assertNull("replié à la main, il ne se rouvre pas", ouvertOuSeul(listOf(7), REPLIE, est))
        assertEquals("un choix disparu vaut pas de choix", 7, ouvertOuSeul(listOf(7), 3, est))
    }

    @Test
    fun laSectionOuverteSurvitAuNomCorrigeEtAuBailTermine() {
        val etat = EtatDesBaux(archives = false)
        val celeste = groupes.last()
        etat.basculer(celeste, ouverte = false)
        assertEquals(celeste, etat.ouverte(groupes))
        // Nom corrigé : la clé change, le bail reste.
        val corrige = GroupesDeBaux.parLocataire(listOf(groupes.first().baux.first(), bail(3, 3, "Céleste INVENTE", "")))
        assertEquals(listOf(3), etat.ouverte(corrige)?.baux?.map { it.id })
        // Le bail ouvert s'en va : la personne se retrouve par sa clé.
        etat.basculer(groupes.first(), ouverte = false)
        val restant = GroupesDeBaux.parLocataire(listOf(groupes.first().baux.last(), celeste.baux.first()))
        assertEquals(listOf(2), etat.ouverte(restant)?.baux?.map { it.id })
    }

    @Test
    fun uneAutreRechercheRouvreLaSeulePersonne() {
        val etat = EtatDesBaux(archives = false)
        val seule = listOf(groupes.last())
        etat.basculer(seule.first(), ouverte = true)
        assertNull(etat.ouverte(seule))
        etat.chercher("celeste")
        assertEquals(seule.first(), etat.ouverte(seule))
    }

    @Test
    fun leNouveauLocataireSeMontre() {
        val etat = EtatDesBaux(archives = false, recherche = "camille")
        etat.montrer(groupes.last().baux.first())
        assertEquals("", etat.recherche)
        assertEquals(groupes.last(), etat.ouverte(groupes))
    }
}
