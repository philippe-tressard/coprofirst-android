// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Le thème de l'APPAREIL, comme l'iOS (Profil › Apparence) : « Automatique », « Clair »
 * ou « Sombre » (`OPTIONS_THEME`, générées). Le Profil le choisit ; la racine l'applique.
 * Il se garde sur l'appareil seul (`ReglagesPreferences(…, "appareil").chaine(CLE_THEME)`).
 */
class Apparence(private val stockage: ChaineGardee) {
    private val _choix = MutableStateFlow(valide(stockage.lire()))
    val choix: StateFlow<String> = _choix.asStateFlow()

    val options: List<OptionTheme> get() = TablesCommunes.optionsTheme

    fun choisir(valeur: String) {
        val v = valide(valeur)
        stockage.ecrire(v)
        _choix.value = v
    }

    /** Sombre ou non, pour ce choix — `auto` suit l'appareil (`systemeSombre`). */
    fun sombre(choix: String, systemeSombre: Boolean): Boolean = when (choix) {
        CLAIR -> false
        SOMBRE -> true
        else -> systemeSombre
    }

    private fun valide(valeur: String?): String =
        valeur?.takeIf { v -> options.any { it.valeur == v } } ?: TablesCommunes.THEME_PAR_DEFAUT

    companion object {
        const val CLAIR = "clair"
        const val SOMBRE = "sombre"
    }
}
