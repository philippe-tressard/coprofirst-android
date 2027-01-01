// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le lien d'une fiche de l'annuaire à la frappe (#811, coprofirst#4368) : ce qui se demande, ce qui se garde, ce qui se dit. */
class RapprochementEnSaisieTest {
    private fun fiche(prenom: String = "", nom: String = "", lien: Int? = null, parPrenom: Boolean = true) =
        RapprochementEnSaisie(prenom, nom, parPrenom, lien)

    @Test
    fun lOuvertureNeDemandeRien() {
        assertNull(fiche("Alix", "Inventé", lien = 31).question)
        assertNull("la même saisie non plus", fiche("Alix", "Inventé").saisir("Alix", "Inventé").question)
    }

    @Test
    fun lePrenomPartAvecLeNomSansRelocaliser() {
        val nommee = fiche().saisir("Alix", "").also { assertNull("le prénom seul", it.question) }.saisir("Alix", " Inventé ")
        assertEquals(QuestionRapprochement("Alix", "Inventé", localiser = true), nommee.question)
        assertNull("sous deux lettres", nommee.saisir("Alix", "I").question)
        val repondue = nommee.repondre(Rapprochement(userId = 31))
        assertNull(repondue.question)
        assertEquals(QuestionRapprochement("Sacha", "Inventé", localiser = false), repondue.saisir("Sacha", " Inventé ").question)
    }

    /** Le prénom corrigé avant la réponse au nom : la fiche attend encore son logement. */
    @Test
    fun leLogementAttenduSeRedemandeAvecLePrenom() {
        assertEquals(QuestionRapprochement("Alix", "Inventé", localiser = true), fiche().saisir("", "Inventé").saisir("Alix", "Inventé").question)
    }

    @Test
    fun leLienTrouveSeRetireALaFrappeSuivanteLEnregistreReste() {
        val trouvee = fiche().saisir("Alix", "Inventé").repondre(Rapprochement(userId = 31))
        assertEquals(31, trouvee.lien)
        assertNull("« Alixe » n'est pas « Alix »", trouvee.saisir("Alixe", "Inventé").lien)

        val enregistree = fiche("Camille", "Exemple", lien = 21).saisir("Camille", "Exempl")
        assertEquals(21, enregistree.lien)
        assertEquals("la réponse ne l'écrase pas", 21, enregistree.repondre(Rapprochement(userId = 31)).lien)
        assertNull(enregistree.delier().lien)
    }

    @Test
    fun aucunInscritNeSeDitQuUneFoisLaReponseRecue() {
        val posee = fiche().saisir("Sacha", "Inventé")
        assertFalse("la question est partie", posee.sansInscrit)
        assertTrue(posee.repondre(Rapprochement()).sansInscrit)
        assertFalse(posee.repondre(Rapprochement(userId = 31)).sansInscrit)
        assertFalse("sans prénom", fiche(nom = "Inventé").sansInscrit)
        assertTrue("à l'ouverture d'une fiche sans lien", fiche("Basile", "Fictif").sansInscrit)
    }

    private fun suivie(lien: Int? = 21, aRevoir: Boolean = false) =
        RapprochementEnSaisie("Camille", "Exemple", parPrenom = true, enregistre = null, suivi = true)
            .enregistree(Identite(userId = lien, inscrit = "Camille EXEMPLE", lienARevoir = aRevoir))

    /** « Délier » vaut pour le nom affiché : le serveur ne relie pas la fiche, et une réponse en route non plus ; retapé, il se cherche. */
    @Test
    fun delierTientJusquAuProchainNom() {
        val deliee = suivie().saisir("Alix", "Inventé").delier()
        assertTrue(deliee.retire)
        assertTrue("il se dit sans attendre la réponse", deliee.sansInscrit)
        assertNull(deliee.repondre(Rapprochement(userId = 31, inscrit = "Alix INVENTÉ")).lien)
        val retapee = deliee.saisir("Alix", "Inventée").saisir("Alix", "Inventé")
        assertFalse(retapee.retire)
        val trouvee = retapee.repondre(Rapprochement(userId = 31, inscrit = "Alix INVENTÉ"))
        assertEquals(31 to "Alix INVENTÉ", trouvee.lien to trouvee.inscrit)
        assertNull("le nom part avec le lien trouvé", trouvee.saisir("Alixe", "Inventé").inscrit)
    }

    /** La fiche liée demande si elle est encore celle de son inscrit ; « Garder » ne se redemande qu'au prochain changement de nom. */
    @Test
    fun uneFicheDevenueCelleDUnAutreSeConfirme() {
        val changee = suivie().saisir("Alix", "Inventé")
        assertEquals(QuestionRapprochement("Alix", "Inventé", localiser = true, lie = 21), changee.questionDuLien)
        val aRevoir = changee.repondre(Rapprochement(userId = 31, inscrit = "Alix INVENTÉ", lienARevoir = true))
        assertEquals("le lien enregistré ne bouge pas", 21 to "Camille EXEMPLE", aRevoir.lien to aRevoir.inscrit)
        assertTrue(aRevoir.aConfirmer)
        assertFalse(aRevoir.garder().aConfirmer)
        assertTrue(aRevoir.garder().saisir("Alix", "Inventée").repondre(Rapprochement(lienARevoir = true)).aConfirmer)
        assertFalse(aRevoir.delier().aConfirmer)
        assertFalse("un écart déjà enregistré ne se redemande pas à l'ouverture", suivie(aRevoir = true).garder().aConfirmer)
    }

    /** Une installation d'avant ne sait pas qu'on a délié : la phrase et la question restent celles d'avant. */
    @Test
    fun avantLaPorteDuLienRienNeChange() {
        val changee = fiche("Camille", "Exemple", lien = 21).saisir("Alix", "Inventé")
        assertNull(changee.question?.lie)
        assertNull(changee.questionDuLien)
        assertFalse(changee.repondre(Rapprochement(lienARevoir = true)).aConfirmer)
        assertFalse(changee.delier().retire)
    }

    /** Une résidence qui relie par le nom seul : le prénom ne demande rien, et rien ne se dit de lui. */
    @Test
    fun avantLaPorteLeNomSeul() {
        val nommee = fiche(parPrenom = false).saisir("Alix", "Inventé")
        assertEquals(QuestionRapprochement(null, "Inventé", localiser = true), nommee.question)
        val liee = nommee.repondre(Rapprochement(userId = 31)).saisir("Sacha", "Inventé")
        assertNull(liee.question)
        assertEquals(31, liee.lien)
        assertFalse(liee.delier().sansInscrit)
    }
}
