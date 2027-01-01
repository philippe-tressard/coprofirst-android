// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.acces.TypeAcces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Le parc plié par porteur (coprofirst#4423, `badges-par-porteur.spec.ts` du site) : les groupes, et celui qui s'ouvre. */
class ParcParPorteurTest {
    private fun acces(type: TypeAcces, numero: Int, nom: String, rang: Int, enStock: Boolean = false, cle: String? = null) =
        AccesDuParc(type, numero, "C-$numero", nom, rang, cle, statut = "actif", enStock = enStock)

    /** Dans l'ordre servi : les Vigik, puis les télécommandes. */
    private val parc = listOf(
        acces(TypeAcces.Vigik, 1, "Alix EXEMPLE", 1),
        acces(TypeAcces.Vigik, 2, "Céleste ESSAI", 0),
        acces(TypeAcces.Vigik, 3, "Alix EXEMPLE", 1),
        acces(TypeAcces.Vigik, 4, "En stock", 9, enStock = true),
        acces(TypeAcces.Vigik, 5, "—", 9),
        acces(TypeAcces.Telecommande, 1, "Alix EXEMPLE", 1),
        acces(TypeAcces.Telecommande, 6, "", 9),
    )

    private fun lignes(etat: EtatDuParc = EtatDuParc(), de: List<AccesDuParc> = parc) =
        de.filtrer(etat.type, etat.recherche, etat.enStock).parPorteur()

    private fun List<PorteurDuParc>.dits() = map { it.nom to it.acces.map(AccesDuParc::id) }

    @Test
    fun uneLigneParPorteurAuRangServiLesAccesSansPersonneALaFin() {
        assertEquals(
            listOf(
                "Céleste ESSAI" to listOf("vigik-2"),
                "Alix EXEMPLE" to listOf("vigik-1", "vigik-3", "telecommande-1"),
                "En stock" to listOf("vigik-4"),
                // Le tiret servi et un nom vide disent la même chose : personne de connu.
                null to listOf("vigik-5", "telecommande-6"),
            ),
            lignes().dits(),
        )
        assertEquals(emptyList<PorteurDuParc>(), emptyList<AccesDuParc>().parPorteur())
    }

    /** #841 : la clé fait le groupe — deux homonymes, deux lignes, chacune dépliable seule ; une même clé, une seule ligne. */
    @Test
    fun laCleServieSepareDeuxHomonymes() {
        val homonymes = listOf(
            acces(TypeAcces.Vigik, 1, "Alix EXEMPLE", 1, cle = "k1"), acces(TypeAcces.Vigik, 2, "Alix EXEMPLE", 1, cle = "k2"),
            acces(TypeAcces.Vigik, 5, "—", 9, cle = "k9"), acces(TypeAcces.Telecommande, 1, "Alix EXEMPLE", 1, cle = "k1"),
        )
        val lignes = lignes(de = homonymes)
        assertEquals(
            listOf("Alix EXEMPLE" to listOf("vigik-1", "telecommande-1"), "Alix EXEMPLE" to listOf("vigik-2"), null to listOf("vigik-5")), lignes.dits(),
        )
        val etat = EtatDuParc()
        etat.accordeon.basculer(lignes[1].cle, ouvert = false)
        assertEquals(lignes[1], etat.ouvert(lignes))
    }

    /** Une installation d'avant ne sert pas la clé : deux homonymes, à deux rangs, partagent une ligne, ses badges devant ses télécommandes. */
    @Test
    fun sansCleDeuxHomonymesPartagentUneLigne() {
        val homonymes = listOf(
            acces(TypeAcces.Vigik, 1, "Alix EXEMPLE", 1), acces(TypeAcces.Vigik, 2, "Alix EXEMPLE", 3), acces(TypeAcces.Vigik, 3, "Céleste ESSAI", 2),
            acces(TypeAcces.Telecommande, 1, "Alix EXEMPLE", 1),
        )
        assertEquals(
            listOf("Alix EXEMPLE" to listOf("vigik-1", "vigik-2", "telecommande-1"), "Céleste ESSAI" to listOf("vigik-3")),
            lignes(de = homonymes).dits(),
        )
    }

    @Test
    fun unSeulPorteurOuvertEtRetoucheIlSeReplie() {
        val etat = EtatDuParc()
        val (celeste, alix) = lignes()
        assertNull("toutes repliées à l'arrivée", etat.ouvert(lignes()))
        etat.accordeon.basculer(alix.cle, ouvert = false)
        assertEquals(alix, etat.ouvert(lignes()))
        etat.accordeon.basculer(celeste.cle, ouvert = false)
        assertEquals(celeste, etat.ouvert(lignes()))
        etat.accordeon.basculer(celeste.cle, ouvert = true)
        assertNull(etat.ouvert(lignes()))
        // Le porteur que personne ne connaît s'ouvre comme un autre.
        etat.accordeon.basculer(lignes().last().cle, ouvert = false)
        assertEquals(lignes().last(), etat.ouvert(lignes()))
    }

    @Test
    fun seulARepondreIlSOuvreEtRevientALaListeSuivante() {
        val etat = EtatDuParc()
        etat.filtrer(recherche = "celeste")
        assertEquals("Céleste ESSAI", etat.ouvert(lignes(etat))?.nom)
        etat.accordeon.basculer(lignes(etat).single().cle, ouvert = true)
        etat.filtrer(recherche = "celeste")
        assertNull("la même recherche ne rouvre rien", etat.ouvert(lignes(etat)))
        etat.filtrer(recherche = "essai")
        assertEquals("Céleste ESSAI", etat.ouvert(lignes(etat))?.nom)
        etat.accordeon.basculer(lignes(etat).single().cle, ouvert = true)
        etat.filtrer(type = TypeAcces.Vigik)
        assertEquals("un filtre aussi", "Céleste ESSAI", etat.ouvert(lignes(etat))?.nom)
    }

    @Test
    fun uneLigneDuStockMontreLesSiensMemeReplies() {
        val etat = EtatDuParc(recherche = "alix")
        repeat(2) {
            etat.montrerLeStock(TypeAcces.Vigik)
            assertEquals(listOf("En stock" to listOf("vigik-4")), lignes(etat).dits())
            assertEquals("En stock", etat.ouvert(lignes(etat))?.nom)
            etat.accordeon.basculer(lignes(etat).single().cle, ouvert = true)
        }
    }
}
