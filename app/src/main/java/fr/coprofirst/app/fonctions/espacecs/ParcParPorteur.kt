// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import fr.coprofirst.app.commun.EtatAccordeon
import fr.coprofirst.app.commun.acces.TypeAcces

/**
 * Un porteur et ce qu'il détient (`GroupeParc`, `parc-acces.ts`, coprofirst#4423) : ses badges Vigik, puis ses télécommandes. `nom` : le
 * nom servi, « En stock » compris ; `null`, le serveur n'en connaît pas. Le nom se lit, la clé reconnaît : elle ne s'affiche pas.
 */
data class PorteurDuParc(val nom: String?, val acces: List<AccesDuParc>, val cle: String = nom.orEmpty())

/**
 * Les accès DÉJÀ RANGÉS (`filtrer`, au rang servi : sans personne, à la fin), sous leur porteur : celui de la clé servie
 * (coprofirst#4424), et deux homonymes ont chacun leur ligne. Une installation qui ne la sert pas groupe sur le nom affiché. Un nom sans lettre ni chiffre — le tiret que le serveur sert faute de personne — n'en est pas un.
 */
fun List<AccesDuParc>.parPorteur(): List<PorteurDuParc> =
    groupBy { it.porteurCle ?: it.nomDuPorteur.orEmpty() }
        .map { (cle, siens) -> PorteurDuParc(siens.first().nomDuPorteur, siens.sortedBy { it.type }, cle) }

private val AccesDuParc.nomDuPorteur: String? get() = porteurNom.takeIf { it.any(Char::isLetterOrDigit) }

/** Ce que la liste des badges retient d'une relecture à l'autre : ses filtres, et le porteur déplié, un à la fois. */
@Stable
internal class EtatDuParc(recherche: String = "", type: TypeAcces? = null, enStock: Boolean = false, val accordeon: EtatAccordeon = EtatAccordeon()) {
    var recherche by mutableStateOf(recherche)
        private set
    var type by mutableStateOf(type)
        private set
    var enStock by mutableStateOf(enStock)
        private set

    fun filtrer(recherche: String = this.recherche, type: TypeAcces? = this.type, enStock: Boolean = this.enStock) {
        if (recherche != this.recherche || type != this.type || enStock != this.enStock) accordeon.autreListe()
        this.recherche = recherche
        this.type = type
        this.enStock = enStock
    }

    /** Une ligne du stock montre les siens : dépliés, même repliés d'une visite précédente. */
    fun montrerLeStock(type: TypeAcces?) {
        filtrer(recherche = "", type = type, enStock = true)
        accordeon.autreListe()
    }

    fun ouvert(porteurs: List<PorteurDuParc>): PorteurDuParc? = accordeon.ouvert(porteurs, PorteurDuParc::cle)

    companion object {
        val Saver = listSaver<EtatDuParc, Any?>(
            save = { listOf(it.recherche, it.type, it.enStock, it.accordeon.choisi, it.accordeon.replie) },
            restore = { EtatDuParc(it[0] as String, it[1] as TypeAcces?, it[2] as Boolean, EtatAccordeon(it[3] as String?, it[4] as Boolean)) },
        )
    }
}
