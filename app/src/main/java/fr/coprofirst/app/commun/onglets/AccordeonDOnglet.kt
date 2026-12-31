// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import fr.coprofirst.app.commun.EtatAccordeon
import fr.coprofirst.app.commun.garderSousLeDoigt

/** Un bloc qui se plie : sa clé, ses lignes, et son en-tête, à qui l'on dit s'il est ouvert et le geste qui le bascule. */
class BlocPliable<T>(val cle: String, val lignes: List<T>, val entete: @Composable (ouvert: Boolean, basculer: () -> Unit) -> Unit)

/**
 * L'accordéon d'un onglet, en éléments de liste : les en-têtes et, sous celui de clé `ouvert`, ses lignes — les porteurs du parc (#832),
 * les types de matériel et les Archives (#831). L'en-tête qu'on touche reste sous le doigt quand le bloc du dessus se replie.
 */
fun <T> LazyListScope.accordeonDOnglet(
    blocs: List<BlocPliable<T>>,
    ouvert: String?,
    etat: EtatAccordeon,
    liste: LazyListState,
    cleDeLigne: (T) -> Any,
    ligne: @Composable (T) -> Unit,
) {
    val rangOuvert = blocs.indexOfFirst { it.cle == ouvert }
    blocs.forEachIndexed { rang, bloc ->
        val deplie = rang == rangOuvert
        val cle = "bloc-${bloc.cle}"
        blocDOnglet(cle) {
            bloc.entete(deplie) {
                if (!deplie) liste.garderSousLeDoigt(cle, retires = if (rangOuvert in 0..<rang) blocs[rangOuvert].lignes.size else 0)
                etat.basculer(bloc.cle, deplie)
            }
        }
        if (deplie) lignesDOnglet(bloc.lignes, cleDeLigne, ligne)
    }
}
