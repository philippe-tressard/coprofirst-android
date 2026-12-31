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

/**
 * Un réglage de l'appareil qu'un essai change écran ouvert (#817), et qu'il REND : l'émulateur du poste est
 * partagé, et la suite entière tourne sur le même.
 */
internal enum class ReglageDeLAppareil(private val changer: String, private val lire: String?, private val rendre: (String) -> String) {
    TailleDuTexte(
        "settings put system font_scale 1.3", "settings get system font_scale",
        { avant -> if (avant.toFloatOrNull() == null) "settings delete system font_scale" else "settings put system font_scale $avant" },
    ),
    ThemeSombre("cmd uimode night yes", "cmd uimode night", { avant -> "cmd uimode night ${avant.substringAfterLast(' ')}" }),

    /** Un pliable qu'on déplie : une fenêtre large, à la même densité (838 dp de plus petite largeur à 420 dpi). */
    Deplie("wm size 2200x2480", null, { "wm size reset" }),
    ;

    /** Pose le réglage ; ce qu'il faut exécuter pour le rendre. */
    fun poser(): () -> Unit {
        val avant = lire?.let(::shell).orEmpty().trim()
        shell(changer)
        return { shell(rendre(avant)) }
    }
}
