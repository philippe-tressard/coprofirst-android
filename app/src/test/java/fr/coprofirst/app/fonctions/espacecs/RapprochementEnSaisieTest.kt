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
