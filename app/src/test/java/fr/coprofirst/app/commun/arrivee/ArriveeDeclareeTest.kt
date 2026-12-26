// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import fr.coprofirst.api.modeles.ArriveeSaisie
import fr.coprofirst.api.modeles.BienSaisi
import fr.coprofirst.api.modeles.NatureBien
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.ReplisServis
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les règles de l'arrivée déclarée (#737) : qui répond à quoi, ce qui se relit, ce qui part. */
class ArriveeDeclareeTest {
    private val resident = QuestionsDArrivee.de("copropriétaire_résident")
    private val bailleur = QuestionsDArrivee.de("copropriétaire_bailleur")
    private val locataire = QuestionsDArrivee.de("locataire")

    /** Les ressources dites par leur numéro : le test compare des libellés, jamais des traductions. */
    private fun ArriveeDeclaree.relue(questions: QuestionsDArrivee, conseil: Boolean) = lignes(questions, conseil) { "$it" }.map { it.libelle to it.valeur }

    @Test
    fun lesQuestionsSuiventLeProfil() {
        assertEquals(QuestionsDArrivee(emmenage = true, achat = true), resident)
        assertEquals(QuestionsDArrivee(emmenage = false, achat = true), bailleur)
        assertEquals(QuestionsDArrivee(emmenage = true, achat = false), locataire)
        assertEquals(listOf(false, false, true), listOf(resident, bailleur, locataire).map { it.bail })
        listOf("syndic", "mandataire", "aidant", "admin_technique", "un_statut_a_venir").forEach { assertTrue(it, QuestionsDArrivee.de(it).aucune) }
    }

    /** Emménager sans acheter ne demande ni date ni bien à un copropriétaire ; à un locataire, si. */
    @Test
    fun laDateSeDemandeAQuiAcheteOuAuLocataireQuiEmmenage() {
        assertFalse(resident.concerneUnBien(emmenage = true, achat = false))
        assertTrue(resident.concerneUnBien(emmenage = false, achat = true))
        assertTrue(locataire.concerneUnBien(emmenage = true, achat = null))
        assertFalse(locataire.concerneUnBien(emmenage = null, achat = null))
    }

    /** Une réponse masquée par une autre ne part pas, et la société n'est envoyée que par le conseil. */
    @Test
    fun seulesLesReponsesAuxQuestionsPoseesPartent() {
        val saisie = SaisieArrivee(
            emmenage = false, achat = true, date = LocalDate.of(2026, 12, 1), ancien = " Claude FICTIF ", aPlusieurs = true, interphone = "Exemple",
            enSociete = true, societe = " SCI Exemple ", biens = mapOf(NatureBien.CAVE to " 12, 13,", NatureBien.LOGEMENT to ""),
        )
        val biens = listOf(BienSaisi(NatureBien.LOGEMENT, null), BienSaisi(NatureBien.CAVE, "12"), BienSaisi(NatureBien.CAVE, "13"))
        val attendue = ArriveeSaisie(false, true, LocalDate.of(2026, 12, 1), "Claude FICTIF", true, null, biens, null)
        assertEquals(attendue, saisie.envoyee(resident, avecSociete = false))
        assertEquals("SCI Exemple", saisie.envoyee(resident, avecSociete = true).societe)
        assertEquals("", saisie.copy(enSociete = false).envoyee(resident, avecSociete = true).societe)
        assertEquals(ArriveeSaisie(emmenage = false, achat = false, biens = emptyList()), saisie.copy(achat = false).envoyee(resident, avecSociete = false))
        assertEquals(ArriveeSaisie(emmenage = false, biens = emptyList()), saisie.envoyee(locataire, avecSociete = true))
    }

    @Test
    fun auPlusDixBiensPartent() {
        val saisie = SaisieArrivee(achat = true, biens = mapOf(NatureBien.CAVE to (1..12).joinToString(",")))
        assertEquals(SaisieArrivee.BIENS_MAX, saisie.envoyee(bailleur, avecSociete = false).biens?.size)
    }

    /** Ce qui a été répondu se retrouve dans la feuille, et repart tel quel. */
    @Test
    fun laSaisieReprendCeQuiAEteRepondu() {
        val lue = ArriveeDeclaree(
            renseignee = true, achat = true, ancien = "Claude FICTIF",
            biens = listOf(BienDeclare(1, "cave", "12"), BienDeclare(2, "cave", "13"), BienDeclare(3, "parking")),
        )
        val saisie = SaisieArrivee.de(lue)
        assertEquals(mapOf(NatureBien.CAVE to "12, 13", NatureBien.PARKING to ""), saisie.biens)
        assertEquals(
            listOf(BienSaisi(NatureBien.CAVE, "12"), BienSaisi(NatureBien.CAVE, "13"), BienSaisi(NatureBien.PARKING, null)),
            saisie.envoyee(bailleur, avecSociete = false).biens,
        )
    }

    /** La personne ne lit que ce qu'elle a dit ; le conseil lit aussi ce qui manque. */
    @Test
    fun leConseilLitAussiCeQuiNEstPasPrecise() {
        val lue = ArriveeDeclaree(renseignee = true, achat = true, date = LocalDate.of(2026, 12, 1), biens = listOf(BienDeclare(1, "cave", "12")))
        val oui = "${R.string.avis_oui}"
        val manque = "${R.string.arrivee_non_precise}"
        val cave = "${R.string.arrivee_cave} 12"
        assertEquals(
            listOf(R.string.arrivee_achat_recent to oui, R.string.arrivee_date_achat to FormatsDuSite.date("2026-12-01"), R.string.arrivee_biens to cave),
            lue.relue(bailleur, conseil = false),
        )
        assertEquals(
            listOf(
                R.string.arrivee_achat_recent to oui, R.string.arrivee_date_achat to FormatsDuSite.date("2026-12-01"), R.string.arrivee_ancien to manque,
                R.string.arrivee_achat_a_plusieurs to manque, R.string.arrivee_biens to cave, R.string.arrivee_societe_proprietaire to manque,
            ),
            lue.relue(bailleur, conseil = true),
        )
        assertTrue(lue.copy(ancienInutile = true).relue(bailleur, conseil = true).none { it.first == R.string.arrivee_ancien })
    }

    /** Traitée, la déclaration ne garde que ses « oui » et ses « non ». */
    @Test
    fun uneDeclarationTraiteeNeGardeQueSesReponsesFermees() {
        val lue = ArriveeDeclaree(renseignee = true, traitee = true, emmenage = false, achat = true)
        assertEquals(
            listOf(R.string.arrivee_emmenagement_recent to "${R.string.avis_non}", R.string.arrivee_achat_recent to "${R.string.avis_oui}"),
            lue.relue(resident, conseil = false),
        )
    }

    /** Une nature née après cette version se dit par son repli, jamais par son code. */
    @Test
    fun uneNatureInconnueSeDitParSonRepli() {
        assertEquals("${ReplisServis.TYPE} 7", BienDeclare(1, "jardin", "7").nom { "$it" })
    }
}
