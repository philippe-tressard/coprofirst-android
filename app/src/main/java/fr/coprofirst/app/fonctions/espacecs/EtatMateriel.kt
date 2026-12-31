// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import fr.coprofirst.app.commun.EtatAccordeon

/**
 * Ce que la liste retient d'une relecture à l'autre : ses filtres, la carte ouverte, une à la fois, et le bandeau ouvert, un à la fois
 * aussi, les Archives comprises (arbitrages nᵒˢ 17 et 138 du site). Tous pliés à l'arrivée ; un type seul s'ouvre sans geste.
 */
@Stable
internal class EtatMateriel(
    filtres: FiltresMateriel = FiltresMateriel(),
    ouvert: Int? = null,
    val bandeaux: EtatAccordeon = EtatAccordeon(),
    /** La prochaine fiche à ajouter : du type et au lieu de la précédente, quand on vide un tiroir. */
    var prochaine: SaisieObjet = SaisieObjet(),
) {
    var filtres by mutableStateOf(filtres)
        private set
    var ouvert by mutableStateOf(ouvert)
        private set

    /** La carte à amener à l'écran, une fois dessinée. */
    var aMontrer by mutableStateOf<Int?>(null)

    fun basculer(objet: Int) {
        ouvert = if (ouvert == objet) null else objet
    }

    fun filtrer(voulus: FiltresMateriel) {
        if (voulus != filtres) bandeaux.autreListe()
        filtres = voulus
    }

    /** Le code du bandeau ouvert : les Archives, qu'il faut avoir touchées, ou un type — choisi, sinon le seul. */
    fun bandeauOuvert(sections: List<SectionObjets>, archives: List<Objet>): String? =
        ARCHIVES.takeIf { bandeaux.choisi == it && archives.isNotEmpty() } ?: bandeaux.ouvert(sections, SectionObjets::code)?.code

    /** Une fiche visée ou qu'on vient d'ajouter : aucun filtre ni bandeau plié ne la cache, et elle s'ouvre. */
    fun montrer(objet: Objet) {
        filtres = FiltresMateriel()
        bandeaux.basculer(SectionObjets(objet.type, emptyList()).code, ouvert = false)
        ouvert = objet.id
        aMontrer = objet.id
    }

    companion object {
        /** Le code du bandeau des Archives, à côté de ceux des types. */
        const val ARCHIVES = "archives"

        val Saver = listSaver<EtatMateriel, Any?>(
            save = { listOf(it.filtres, it.ouvert, it.bandeaux.choisi, it.bandeaux.replie, it.prochaine) },
            restore = { EtatMateriel(it[0] as FiltresMateriel, it[1] as Int?, EtatAccordeon(it[2] as String?, it[3] as Boolean), it[4] as SaisieObjet) },
        )
    }
}
