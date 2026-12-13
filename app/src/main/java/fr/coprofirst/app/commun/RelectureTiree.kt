// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Tirée du haut d'une liste (le fil, la cloche ; #541) : la relecture se voit — `enCours(true)`
 * tant qu'elle dure —, son échec se dit (`relire` le pose dans l'état).
 */
internal fun <E> ViewModel.relireEnVue(etat: MutableStateFlow<E>, enCours: E.(Boolean) -> E, relire: suspend () -> Unit) {
    viewModelScope.launch {
        etat.update { it.enCours(true) }
        relire()
        etat.update { it.enCours(false) }
    }
}
