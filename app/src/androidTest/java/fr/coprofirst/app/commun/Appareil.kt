// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry

/** Une commande du shell de l'appareil, par l'automate de l'instrumentation ; sa sortie. */
internal fun shell(commande: String): String {
    val sortie = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(commande)
    return ParcelFileDescriptor.AutoCloseInputStream(sortie).bufferedReader().use { it.readText() }
}

/** La densité de l'écran déplié ; aucun émulateur de la suite n'a la même (160 en CI, 420 au poste). */
const val DENSITE_DEPLIEE = 320

/**
 * Un réglage de l'appareil qu'un essai change écran ouvert (#817), et qu'il REND : l'émulateur du poste est
 * partagé, et la suite entière tourne sur le même. Un réglage qui n'est pas revenu fait échouer l'essai.
 */
internal enum class ReglageDeLAppareil(private val changer: List<String>, private val lire: List<String>, private val rendre: (String) -> List<String>) {
    TailleDuTexte(
        listOf("settings put system font_scale 1.3"), listOf("settings get system font_scale"),
        { avant -> listOf(if (avant.toFloatOrNull() == null) "settings delete system font_scale" else "settings put system font_scale $avant") },
    ),
    ThemeSombre(listOf("cmd uimode night yes"), listOf("cmd uimode night"), { avant -> listOf("cmd uimode night ${avant.substringAfterLast(' ')}") }),

    /** Un pliable qu'on déplie : un autre écran, large et d'une autre densité — 900 × 1000 dp, quel que soit l'émulateur (320 dp en CI). */
    Deplie(listOf("wm size 1800x2000", "wm density $DENSITE_DEPLIEE"), listOf("wm size", "wm density"), { listOf("wm size reset", "wm density reset") }),
    ;

    /** Pose le réglage ; ce qu'il faut exécuter pour le rendre. */
    fun poser(): () -> Unit {
        val avant = etat()
        changer.forEach(::shell)
        return {
            rendre(avant).forEach(::shell)
            check(etat() == avant) { "$this n'est pas rendu à l'appareil : « ${etat()} », au lieu de « $avant »." }
        }
    }

    private fun etat() = lire.joinToString("\n") { shell(it).trim() }
}
