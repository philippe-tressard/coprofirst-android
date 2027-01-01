// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/**
 * L'élément ouvert d'un accordéon (`ouvertOuSeul`, `accordeon.ts`) : celui qu'on a choisi, sinon le SEUL de sa liste, qui s'ouvre sans
 * geste. `choix` : `null` tant que personne n'a touché ; `replie` : la personne a replié — on ne rouvre pas ce qu'elle a fermé. Un
 * choix qui n'est plus dans la liste (filtrée, relue) vaut « pas de choix ».
 */
fun <E, C : Any> ouvertOuSeul(liste: List<E>, choix: C?, replie: Boolean, est: (E, C) -> Boolean): E? {
    if (replie) return null
    return choix?.let { retenu -> liste.firstOrNull { est(it, retenu) } } ?: liste.singleOrNull()
}

/** Ce qu'un accordéon retient : la clé choisie, une à la fois, et « replié à la main », qui vaut pour la liste qu'on regardait. */
@Stable
class EtatAccordeon(choisi: String? = null, replie: Boolean = false) {
    var choisi by mutableStateOf(choisi)
        private set
    var replie by mutableStateOf(replie)
        private set

    fun <E> ouvert(liste: List<E>, cle: (E) -> String): E? = ouvertOuSeul(liste, choisi, replie) { element, choix -> cle(element) == choix }

    /** Déplie cet élément et replie l'autre, ou le replie s'il était ouvert. */
    fun basculer(cle: String, ouvert: Boolean) {
        replie = ouvert
        choisi = cle.takeIf { !ouvert }
    }

    /** Un lien, un renvoi mène à cet élément : il s'ouvre, et l'autre se replie. */
    fun ouvrir(cle: String) = basculer(cle, ouvert = false)

    /** Une autre recherche, un autre filtre : le seul à répondre s'ouvre de nouveau. */
    fun autreListe() {
        replie = false
    }

    companion object {
        val Saver = listSaver<EtatAccordeon, Any?>(save = { listOf(it.choisi, it.replie) }, restore = { EtatAccordeon(it[0] as String?, it[1] as Boolean) })
    }
}

/**
 * Dans une liste paresseuse, un bloc déplié est fait de plusieurs éléments : replier le voisin du dessus les retire, et la liste, calée
 * sur l'un d'eux, sauterait plus bas que l'en-tête qu'on vient de toucher. Il reste sous le doigt — ou revient en haut, s'il dépassait.
 * À appeler dans le geste, avant le rendu ; `retires` : combien d'éléments quittent la liste AU-DESSUS de lui.
 */
fun LazyListState.garderSousLeDoigt(cle: Any, retires: Int) {
    val entete = layoutInfo.visibleItemsInfo.firstOrNull { it.key == cle } ?: return
    requestScrollToItem((entete.index - retires).coerceAtLeast(0), -entete.offset.coerceAtLeast(0))
}
