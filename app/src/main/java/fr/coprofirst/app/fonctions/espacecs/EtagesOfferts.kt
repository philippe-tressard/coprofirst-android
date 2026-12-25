// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.plan.NiveauOffert
import java.io.Serializable
import kotlin.math.abs

/** Ce que montre la vue « Plan » : un bâtiment (son nom) et l'un de ses étages ; `batiment` nul : la résidence vue d'en haut. */
data class EtageChoisi(val batiment: String?, val niveau: Int) : Serializable

/**
 * Les étages dessinés, rangés pour s'y déplacer (`PlanNiveaux.svelte`, #660) : un bâtiment, puis un étage, de bas en haut. Un
 * sous-sol commun est dans la rangée de chaque bâtiment.
 */
class EtagesOfferts(private val niveaux: List<NiveauOffert>) {
    private val propres = niveaux.filter { it.batimentId != null }

    /** Les bâtiments dessinés ; « Commun » n'en est un que s'il n'y en a pas d'autre. */
    val batiments: List<String> = propres.ifEmpty { niveaux }.map { it.batiment }.distinct()

    val lots: Set<Int> = niveaux.flatMap { it.lots }.toSet()

    fun niveau(id: Int): NiveauOffert? = niveaux.firstOrNull { it.id == id }

    /** Du plus bas au plus haut. */
    fun etages(batiment: String): List<NiveauOffert> = niveaux.filter { it.batiment == batiment || it.batimentId == null }.sortedBy { it.etage }

    /** Par où un bâtiment s'ouvre : son rez-de-chaussée, sinon son étage le plus proche du sol. */
    private fun depart(batiment: String): NiveauOffert = etages(batiment).minBy { abs(it.etage) }

    /** Un autre bâtiment s'ouvre au même étage s'il en a un. */
    fun allerA(batiment: String, choisi: EtageChoisi): EtageChoisi {
        val siens = etages(batiment)
        if (siens.any { it.id == choisi.niveau }) return EtageChoisi(batiment, choisi.niveau)
        val etage = niveau(choisi.niveau)?.etage
        return EtageChoisi(batiment, (siens.firstOrNull { it.etage == etage } ?: depart(batiment)).id)
    }

    /**
     * L'étage qui porte le premier lot retrouvé (`trouves`), sinon le lot demandé (`vise`) : celui qu'on regarde s'il en porte un,
     * sinon le premier. Aucun ne le porte : on reste où l'on est, ou l'on ouvre le premier bâtiment.
     */
    fun suivre(choisi: EtageChoisi?, vise: Int?, trouves: Set<Int>): EtageChoisi {
        fun porte(n: NiveauOffert) = if (trouves.isEmpty()) vise in n.lots else n.lots.any { it in trouves }
        val cible = choisi?.let { niveau(it.niveau) }?.takeIf(::porte) ?: niveaux.firstOrNull(::porte)
        if (cible == null) return choisi ?: EtageChoisi(batiments.first(), depart(batiments.first()).id)
        val batiment = if (cible.batimentId != null) cible.batiment else choisi?.batiment ?: batiments.first()
        return EtageChoisi(batiment, cible.id)
    }
}
