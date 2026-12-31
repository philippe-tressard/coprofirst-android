// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.ComposeTestRule

/**
 * La reconstruction de l'écran, comme Android la fait quand la langue change (la rotation, le pli, le thème et la taille du
 * texte ne la font plus, #817 : `EcranGardeInterfaceTest`) : l'état
 * `rememberSaveable` est SAUVÉ, la composition détruite puis recréée depuis lui ; le ViewModel
 * survit (même `ViewModelStore`). Ce que fait `StateRestorationTester`, expérimental et lié à
 * l'ancienne règle de test. Une feuille ou un dialogue, qui a sa propre fenêtre, se sauve ailleurs :
 * ce qu'il contient se reconstruit posé directement dans `Contenu`.
 */
class Reconstruction(private val ecran: ComposeTestRule) {
    /** L'écran affiché ; `false` le temps d'une reconstruction. */
    private var affiche by mutableStateOf(true)

    /** Ce que l'écran a sauvé (`rememberSaveable`) avant sa reconstruction. */
    private var sauve: Map<String, List<Any?>>? = null
    private var registre: SaveableStateRegistry? = null

    @Composable
    fun Contenu(contenu: @Composable () -> Unit) {
        if (!affiche) return
        val actuel = remember { SaveableStateRegistry(sauve) { true }.also { registre = it } }
        CompositionLocalProvider(LocalSaveableStateRegistry provides actuel, content = contenu)
    }

    /** `entreTemps` : ce qui arrive pendant que l'écran n'existe plus (l'app arrêtée, puis relancée). */
    fun reconstruire(entreTemps: () -> Unit = {}) {
        ecran.runOnUiThread {
            sauve = registre?.performSave()
            affiche = false
        }
        ecran.waitForIdle()
        ecran.runOnUiThread {
            entreTemps()
            affiche = true
        }
    }
}
