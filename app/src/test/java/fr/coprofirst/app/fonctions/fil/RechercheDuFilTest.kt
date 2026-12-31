// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.fil

import fr.coprofirst.api.modeles.FluxItem
import fr.coprofirst.app.commun.RechercheServie
import fr.coprofirst.app.commun.fil.CibleDuFil
import fr.coprofirst.app.commun.fil.DossierTrouve
import fr.coprofirst.app.commun.fil.ElementDuFil
import fr.coprofirst.app.commun.fil.MetaDuFil
import fr.coprofirst.app.session.ErreurService
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #835 : un dossier suit le serveur, toute autre carte ce qu'elle montre — les cas du site (`recherche-fil.spec.ts`). */
class RechercheDuFilTest {
    @Test
    fun unDossierSuitLeServeurUneAutreCarteCeQuElleMontre() {
        // Le dossier 1 par sa suite, que sa carte ne montre pas ; l'annonce par son texte ; l'urgence, comme les autres.
        assertEquals(listOf("tk1", "an3", "an5", "tk6"), trouvees("fuite", 1, 6))
    }

    /** Le serveur décide seul d'un dossier : son titre porte le mot, il ne l'a pas trouvé, la carte ne paraît pas. */
    @Test
    fun leTitreDUnDossierNeSuffitPas() {
        assertEquals(emptyList<String>(), trouvees("hall"))
    }

    @Test
    fun sansAccentsNiMajusculesTousLesMots() {
        assertEquals(listOf("an4"), trouvees("ETAGERE metal"))
        assertEquals("la rubrique et l'urgence se lisent sur la carte", listOf("pc7"), trouvees("urgent toiture"))
        assertEquals("le nom du fichier d'un document", listOf("dc8"), trouvees("pv-2026"))
        assertEquals("une balise n'est pas un mot", emptyList<String>(), trouvees("strong"))
    }

    @Test
    fun sansReponseOuSurUnRefusLeFilResteEntier() {
        assertEquals(FIL, RechercheDuFil.trouvees(FIL, null, URGENT))
        assertEquals(FIL, RechercheDuFil.trouvees(FIL, RechercheServie.Reponse("fuite", null, ErreurService.Injoignable), URGENT))
    }

    /** Une actualité est un dossier : la carte dit où le mot est trouvé ; une annonce n'a rien à en dire. */
    @Test
    fun laCorrespondanceVaALaCarteDeSonDossier() {
        val reponse = RechercheServie.Reponse("fuite", listOf(DossierTrouve(1, DossierTrouve.Endroit.Suite)))
        assertEquals(DossierTrouve.Endroit.Suite, RechercheDuFil.pour(FIL.first(), reponse)?.ou)
        assertNull(RechercheDuFil.pour(FIL[2], reponse))
        assertNull(RechercheDuFil.pour(FIL.first(), null))
    }

    private fun trouvees(terme: String, vararg dossiers: Int) =
        RechercheDuFil.trouvees(FIL, RechercheServie.Reponse(terme, dossiers.map { DossierTrouve(it, null) }), URGENT).map { it.id }

    private companion object {
        const val URGENT = "Urgent"

        fun carte(id: String, titre: String, detail: String? = null, dossier: Int? = null, fichier: String? = null, urgent: Boolean = false) = ElementDuFil(
            id = id, type = if (dossier != null) "ticket_ouvert" else "annonce", date = Instant.parse("2026-12-31T10:00:00Z"), titre = titre, detail = detail,
            cible = CibleDuFil.Resume(null), meta = MetaDuFil(ticketId = dossier, fichierNom = fichier),
            registre = if (urgent) FluxItem.Registre.URGENT else FluxItem.Registre.FIL,
        )

        val FIL = listOf(
            carte("tk1", "Tache au plafond", dossier = 1),
            carte("tk2", "Porte du hall", dossier = 2),
            carte("an3", "Vélo d'enfant à céder", "<p>Très bon état, <strong>côté fuité</strong> réparé</p>"),
            carte("an4", "Étagère métallique"),
            carte("an5", "Plombier : la fuite de mars"),
            carte("tk6", "Eau dans la cage d'escalier", dossier = 6, urgent = true),
            carte("pc7", "Toiture", urgent = true),
            carte("dc8", "Assemblée générale", fichier = "pv-2026.pdf"),
        )
    }
}
