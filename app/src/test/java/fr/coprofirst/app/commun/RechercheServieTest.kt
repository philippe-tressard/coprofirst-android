// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La recherche servie, à la frappe : le seuil, la dernière réponse seule, un refus qui se dit. */
class RechercheServieTest {
    @Test
    fun sousLeSeuilRienNePart() = runTest {
        val recherche = RechercheServie<List<Int>> { error("aucune requête sous le seuil") }
        recherche.chercher(" f ")
        assertNull(recherche.reponse)
        assertFalse(recherche.enCours)
    }

    @Test
    fun laReponseDitLeTermeDemande() = runTest {
        val recherche = RechercheServie { terme -> listOf(terme.length) }
        recherche.chercher(" fuite ")
        assertEquals(RechercheServie.Reponse("fuite", listOf(5)), recherche.reponse)
        recherche.chercher("f")
        assertNull("effacer la frappe rend la liste", recherche.reponse)
    }

    /** Une réponse lente à « fui » n'écrase pas celle de « fuite » ; en attendant, la précédente reste. */
    @Test
    fun uneFrappeNeuveAnnuleLaPrecedente() = runTest {
        val lente = CompletableDeferred<String>()
        val recherche = RechercheServie { terme -> if (terme == "fui") lente.await() else terme }
        recherche.chercher("fu")
        val premiere = launch { recherche.chercher("fui") }
        testScheduler.advanceUntilIdle()
        assertTrue(recherche.enCours)
        assertEquals("fu", recherche.reponse?.resultats)
        premiere.cancelAndJoin()
        recherche.chercher("fuite")
        lente.complete("fui")
        assertEquals("fuite", recherche.reponse?.resultats)
        assertFalse(recherche.enCours)
    }

    /** Un refus n'est pas « rien trouvé » : aucun résultat, et la raison. */
    @Test
    fun unRefusSeDitEtNeRendAucunResultat() = runTest {
        val recherche = RechercheServie<List<Int>> { throw ErreurService.Injoignable }
        recherche.chercher("fuite")
        assertNull(recherche.reponse?.resultats)
        assertEquals(ErreurService.Injoignable, recherche.reponse?.echec)
        assertFalse(recherche.enCours)
    }
}
