// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import fr.coprofirst.app.commun.ouvertOuSeul

/**
 * Ce que la liste retient d'une relecture à l'autre : ses filtres, la carte ouverte, une à la fois, et le bandeau ouvert, un à la fois
 * aussi, les Archives comprises (arbitrages nᵒˢ 17 et 138 du site). Tous pliés à l'arrivée ; un type seul s'ouvre sans geste.
 */
@Stable
internal class EtatMateriel(
    filtres: FiltresMateriel = FiltresMateriel(),
    ouvert: Int? = null,
    bandeau: String? = null,
    replie: Boolean = false,
    /** La prochaine fiche à ajouter : du type et au lieu de la précédente, quand on vide un tiroir. */
    var prochaine: SaisieObjet = SaisieObjet(),
) {
    var filtres by mutableStateOf(filtres)
        private set
    var ouvert by mutableStateOf(ouvert)
        private set
    private var bandeau by mutableStateOf(bandeau)
    private var replie by mutableStateOf(replie)

    /** La carte à amener à l'écran, une fois dessinée. */
    var aMontrer by mutableStateOf<Int?>(null)

    fun basculer(objet: Int) {
        ouvert = if (ouvert == objet) null else objet
    }

    /** « Replié à la main » vaut pour la liste qu'on regardait : un autre filtre, et le seul type à répondre s'ouvre. */
    fun filtrer(voulus: FiltresMateriel) {
        if (voulus != filtres) replie = false
        filtres = voulus
    }

    fun archivesOuvertes(archives: List<Objet>): Boolean = bandeau == ARCHIVES && archives.isNotEmpty()

    fun ouverte(sections: List<SectionObjets>, archives: List<Objet>): SectionObjets? =
        if (archivesOuvertes(archives)) null else ouvertOuSeul(sections, bandeau, replie) { section, code -> section.code == code }

    /** Déplie ce bandeau et replie l'autre, ou le replie s'il était ouvert. */
    fun plier(code: String, ouvert: Boolean) {
        replie = ouvert
        bandeau = code.takeIf { !ouvert }
    }

    /** Une fiche visée ou qu'on vient d'ajouter : aucun filtre ni bandeau plié ne la cache, et elle s'ouvre. */
    fun montrer(objet: Objet) {
        filtres = FiltresMateriel()
        plier(SectionObjets(objet.type, emptyList()).code, ouvert = false)
        ouvert = objet.id
        aMontrer = objet.id
    }

    companion object {
        /** Le code du bandeau des Archives, à côté de ceux des types. */
        const val ARCHIVES = "archives"

        val Saver = listSaver<EtatMateriel, Any?>(
            save = { listOf(it.filtres, it.ouvert, it.bandeau, it.replie, it.prochaine) },
            restore = { EtatMateriel(it[0] as FiltresMateriel, it[1] as Int?, it[2] as String?, it[3] as Boolean, it[4] as SaisieObjet) },
        )
    }
}
