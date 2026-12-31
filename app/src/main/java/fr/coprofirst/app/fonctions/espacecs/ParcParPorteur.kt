// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.ouvertOuSeul

/**
 * Un porteur et ce qu'il détient (`GroupeParc`, `parc-acces.ts`, coprofirst#4423) : ses badges Vigik, puis ses télécommandes. `nom` : le
 * nom servi, « En stock » compris ; `null`, le serveur n'en connaît pas.
 */
data class PorteurDuParc(val nom: String?, val acces: List<AccesDuParc>) {
    val cle: String get() = nom.orEmpty()
}

/**
 * Les accès DÉJÀ RANGÉS (`filtrer`, au rang servi : sans personne, à la fin), sous leur porteur. Le nom AFFICHÉ fait le groupe : deux
 * conjoints sur un lot et l'un d'eux seul sur un autre sont deux porteurs ; deux homonymes n'en font qu'un, limite acceptée comme au site.
 * Un nom sans lettre ni chiffre — le tiret que le serveur sert faute de personne — n'en est pas un.
 */
fun List<AccesDuParc>.parPorteur(): List<PorteurDuParc> =
    groupBy { acces -> acces.porteurNom.takeIf { nom -> nom.any(Char::isLetterOrDigit) } }
        .map { (nom, siens) -> PorteurDuParc(nom, siens.sortedBy { it.type }) }

/** Ce que la liste des badges retient d'une relecture à l'autre : ses filtres, et le porteur déplié, un à la fois. */
@Stable
internal class EtatDuParc(recherche: String = "", type: TypeAcces? = null, enStock: Boolean = false, choisi: String? = null, replie: Boolean = false) {
    var recherche by mutableStateOf(recherche)
        private set
    var type by mutableStateOf(type)
        private set
    var enStock by mutableStateOf(enStock)
        private set
    private var choisi by mutableStateOf(choisi)
    private var replie by mutableStateOf(replie)

    /** « Replié à la main » vaut pour la liste qu'on regardait : une autre recherche, un autre filtre, et le seul porteur s'ouvre. */
    fun filtrer(recherche: String = this.recherche, type: TypeAcces? = this.type, enStock: Boolean = this.enStock) {
        if (recherche != this.recherche || type != this.type || enStock != this.enStock) replie = false
        this.recherche = recherche
        this.type = type
        this.enStock = enStock
    }

    /** Une ligne du stock montre les siens : dépliés, même repliés d'une visite précédente. */
    fun montrerLeStock(type: TypeAcces?) {
        filtrer(recherche = "", type = type, enStock = true)
        replie = false
    }

    fun ouvert(porteurs: List<PorteurDuParc>): PorteurDuParc? = ouvertOuSeul(porteurs, choisi, replie) { porteur, cle -> porteur.cle == cle }

    /** Déplie ce porteur et replie l'autre, ou le replie s'il était ouvert. */
    fun basculer(porteur: PorteurDuParc, ouvert: Boolean) {
        replie = ouvert
        choisi = porteur.cle.takeIf { !ouvert }
    }

    companion object {
        val Saver = listSaver<EtatDuParc, Any?>(
            save = { listOf(it.recherche, it.type, it.enStock, it.choisi, it.replie) },
            restore = { EtatDuParc(it[0] as String, it[1] as TypeAcces?, it[2] as Boolean, it[3] as String?, it[4] as Boolean) },
        )
    }
}
