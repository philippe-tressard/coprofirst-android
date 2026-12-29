// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import fr.coprofirst.app.commun.texte.ReplisServis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** Les règles des trois onglets, comme celles du site et de l'iOS (`AffairesTests`). */
class ReglesAffairesTest {
    private fun affaire(
        id: Int,
        statut: String = "ouvert",
        archivee: Boolean = false,
        le: String = "2026-11-10T10:00:00Z",
        natures: List<String> = listOf("activite"),
        meConcerne: Boolean? = null,
        colonne: String? = null,
        suivie: Boolean = false,
        epingle: Boolean = false,
    ) = Affaire(
        id = id, numero = "A-${id.toString().padStart(4, '0')}", titre = "Affaire $id", apercu = "",
        creeLe = Instant.parse(le), statut = statut, statutLibelle = statut, categorie = "panne", categorieLibelle = "Panne",
        archivee = archivee, natures = natures, meConcerne = meConcerne, colonne = colonne, suiviKanban = suivie, epingle = epingle,
    )

    private val servis = listOf(
        ReferentielsAffaires.Statut("ouvert", "Ouvert", false, "cs", true),
        ReferentielsAffaires.Statut("en_ag", "À l'AG", false, "ag", true),
        ReferentielsAffaires.Statut("en_cours", "Chez le syndic", false, "syndic", true),
        ReferentielsAffaires.Statut("résolu", "Résolu", true, "termine", true),
        ReferentielsAffaires.Statut("fermé", "Fermé", true, null, false),
    )

    @Test
    fun lesOptionsDeSuiviSontCellesDesStatutsPresentsDansLOrdreServi() {
        val options = OptionDeSuivi.presentes(listOf(affaire(1, "résolu"), affaire(2, "en_cours"), affaire(3, "en_ag"), affaire(4, "fermé")), servis)
        // Le groupe « En cours » réunit en_ag et en_cours ; « fermé » n'est pas proposable.
        assertEquals(listOf("en_cours", "résolu"), options.map { it.code })
        assertEquals("En cours", options.first().libelle)
    }

    /** #785 (coprofirst#4320) : « À confirmer » attend un constat, pas un traitement — sa pastille à lui, et « En cours » ne le compte plus. */
    @Test
    fun aConfirmerASaPastilleHorsDEnCours() {
        fun etat(code: String, clos: Boolean = false) = ReferentielsAffaires.Statut(code, "Libellé $code", clos, "cs", true)
        // Tout le cycle, dans l'ordre servi.
        val cycle = listOf(
            etat("ouvert"), etat("en_ag"), etat("en_cours"), etat("chez_prestataire"), etat("a_confirmer"), etat("résolu", true), etat("annulé", true),
        )
        // La liste arrive dans un autre ordre : celui des pastilles n'en dépend pas.
        val dossiers = cycle.mapIndexed { i, s -> affaire(i + 1, s.code) }.reversed()
        val options = OptionDeSuivi.presentes(dossiers, cycle)
        assertEquals(listOf("ouvert", "en_cours", "a_confirmer", "résolu", "annulé"), options.map { it.code })
        assertEquals("le libellé servi", "Libellé a_confirmer", options[2].libelle)

        fun retenus(code: String) = ReglesAffaires.liste(dossiers, FiltresAffaires(suivi = code), options, null, false).map { it.statut }.toSet()
        assertEquals(setOf("a_confirmer"), retenus("a_confirmer"))
        assertEquals(setOf("en_ag", "en_cours", "chez_prestataire"), retenus("en_cours"))
        assertEquals("chaque dossier se retrouve sous une pastille, et une seule", dossiers.size, options.sumOf { retenus(it.code).size })

        // Aucun dossier à confirmer : pas de pastille, les autres inchangées.
        val sans = OptionDeSuivi.presentes(dossiers.filterNot { it.statut == "a_confirmer" }, cycle)
        assertEquals(options.filterNot { it.code == "a_confirmer" }, sans)
        // Lui seul : sa pastille, sans « En cours ».
        assertEquals(listOf("a_confirmer"), OptionDeSuivi.presentes(dossiers.filter { it.statut == "a_confirmer" }, cycle).map { it.code })
    }

    @Test
    fun laListeSansRechercheTaitLesArchivesEtFiltre() {
        val affaires = listOf(
            affaire(1), affaire(2, archivee = true), affaire(3, "en_cours", natures = listOf("actualite")),
            affaire(4, meConcerne = false), affaire(5, meConcerne = true),
        )
        val options = OptionDeSuivi.presentes(affaires, servis)
        assertEquals(listOf(1, 3, 4, 5), ReglesAffaires.liste(affaires, FiltresAffaires(), options, null, false).map { it.id })
        assertEquals(listOf(3), ReglesAffaires.liste(affaires, FiltresAffaires(suivi = "en_cours"), options, null, false).map { it.id })
        assertEquals(listOf(3), ReglesAffaires.liste(affaires, FiltresAffaires(nature = "actualite"), options, null, false).map { it.id })
        // « Ce qui me concerne » garde ce que le serveur ne sait pas (`null`).
        assertEquals(listOf(1, 3, 5), ReglesAffaires.liste(affaires, FiltresAffaires(meConcerne = true), options, null, false).map { it.id })
    }

    @Test
    fun lesEpingleesPassentEnTeteParLOptionEtPasPendantUneRecherche() {
        // Le serveur les sert où il veut : l'option décide, chacune garde l'ordre reçu (coprofirst#3713).
        val liste = listOf(affaire(1), affaire(2, epingle = true), affaire(3), affaire(4, epingle = true))
        val (epinglees, autres) = ReglesAffaires.epingleesEnTete(liste, enRecherche = false)
        assertEquals(listOf(2, 4), epinglees.map { it.id })
        assertEquals(listOf(1, 3), autres.map { it.id })
        // Une recherche suit la pertinence : aucun regroupement.
        val (aucune, tout) = ReglesAffaires.epingleesEnTete(liste, enRecherche = true)
        assertEquals(emptyList<Int>(), aucune.map { it.id })
        assertEquals(listOf(1, 2, 3, 4), tout.map { it.id })
    }

    @Test
    fun laRechercheGardeLOrdreDuServeurEtNOffreLesArchivesQueSurDemande() {
        val affaires = listOf(affaire(1), affaire(2, archivee = true), affaire(3))
        assertEquals(listOf(3, 1), ReglesAffaires.liste(affaires, FiltresAffaires(), emptyList(), listOf(3, 2, 1, 99), false).map { it.id })
        assertEquals(listOf(3, 2, 1), ReglesAffaires.liste(affaires, FiltresAffaires(), emptyList(), listOf(3, 2, 1), true).map { it.id })
    }

    @Test
    fun lesArchivesSeRangentParAnneeSurTroisAns() {
        val au = Instant.parse("2026-11-15T12:00:00Z")
        val affaires = listOf(
            affaire(1, archivee = true, le = "2026-03-01T10:00:00Z"),
            affaire(2, archivee = true, le = "2025-12-31T23:30:00Z"), // 2026 à Paris
            affaire(3, archivee = true, le = "2024-06-01T10:00:00Z"),
            affaire(4, archivee = true, le = "2022-06-01T10:00:00Z"), // plus de trois ans
            affaire(5, archivee = false, le = "2026-01-01T10:00:00Z"),
        )
        val archives = ReglesAffaires.archives(affaires, au)
        assertEquals(listOf(2026, 2024), archives.map { it.annee })
        assertEquals(listOf(1, 2), archives.first().affaires.map { it.id })
    }

    @Test
    fun leKanbanPrendLesSuiviesNonArchiveesAvecUneColonne() {
        val affaires = listOf(
            affaire(1, colonne = "cs", suivie = true), affaire(2, colonne = "cs", suivie = false),
            affaire(3, colonne = null, suivie = true), affaire(4, colonne = "ag", suivie = true, archivee = true),
        )
        assertEquals(listOf(1), ReglesAffaires.auKanban(affaires).map { it.id })
    }

    @Test
    fun uneCarteVaOuUnEtatServiMeneSaufDansSaColonne() {
        val referentiels = ReferentielsAffaires(
            listOf(ColonneKanban("cs", "CS", "CS"), ColonneKanban("ag", "AG", "AG"), ColonneKanban("annule", "Annulé", "Annulé")),
            servis, emptyList(),
        )
        val destinations = ReglesAffaires.destinations(affaire(1, colonne = "cs", suivie = true), referentiels)
        assertEquals(listOf("ag"), destinations.map { it.id })
        assertEquals(emptyList<ColonneKanban>(), ReglesAffaires.destinations(affaire(1), null))
    }

    @Test
    fun unEtatSeDitServiPuisParLesReferentielsPuisParSonCode() {
        val r = ReferentielsAffaires(emptyList(), servis, emptyList())
        assertEquals("Chez le syndic !", r.libelle("en_cours", "Chez le syndic !"))
        assertEquals("Chez le syndic", r.libelle("en_cours", ""))
        assertEquals(ReplisServis.ETAT, r.libelle("inconnu"))
        assertNull(r.statutPourColonne("fournisseur"))
    }

    @Test
    fun lesCategoriesPermisesMettentLaTeteDAbord() {
        val r = ReferentielsAffaires(
            emptyList(), emptyList(),
            listOf(
                ReferentielsAffaires.Categorie("panne", "Panne", "🛠️", permise = true),
                ReferentielsAffaires.Categorie("actualite", "Actualité", "📰", permise = true, enTete = true, reservee = true),
                ReferentielsAffaires.Categorie("travaux", "Travaux", "🏗️", permise = false),
            ),
        )
        assertEquals(listOf("actualite", "panne"), r.permises.map { it.code })
        assertEquals(true, r.poseLesReservees)
    }
}
