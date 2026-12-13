// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Build
import android.view.WindowInsets
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import android.view.inspector.WindowInspector
import androidx.annotation.RequiresApi
import androidx.test.platform.app.InstrumentationRegistry

// Le clavier, vu par le geste commun ([toucher], Gestes.kt) : le lire, le fermer avant de toucher.
// Fichier à part (#535) : Gestes.kt approchait des 500 lignes.

/** Le clavier est-il ouvert pour l'app (son encart, [attendreLeClavierFerme]) ? L'API des encarts date de l'API 30. */
internal fun clavierOuvert(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && encartLu() != null

/**
 * Ferme le clavier s'il est ouvert, et attend qu'il le soit — SANS « Retour » : un « Retour »
 * envoyé pendant que le clavier se refermait atteignait l'app, refermait la feuille ou quittait
 * l'écran (rouges intermittents, #119).
 *
 * Le clavier se juge par CE QUE VOIT L'APP : l'encart `ime` de ses fenêtres, celui qui rétrécit
 * la page (`imePadding`). La liste des fenêtres de l'accessibilité (UiAutomation) le dit aussi,
 * mais en retard sur un émulateur chargé : le clavier était ouvert pour l'app, absent de cette
 * liste, le geste ne le fermait pas, et le bouton restait sous lui (#255 — journal de la CI :
 * clavier montré, aucune demande de fermeture avant l'échec). Seul l'encart juge (#478) : la
 * liste ne se lit plus que pour dire l'état en cas d'échec ([attendreLeClavierFerme]).
 *
 * Il se cache par l'API des encarts sur CHAQUE fenêtre de l'app (celle qui l'a montré n'a pas
 * forcément le focus), et par `InputMethodManager` sur celle qui a le focus. Puis on attend
 * qu'il soit fermé trois lectures de suite : un clavier qui se rouvre (le focus rendu au champ)
 * se referme. Toujours ouvert au bout de [CLAVIER_MS] : échec qui le dit, plutôt qu'un bouton
 * « non affiché » sans cause.
 */
internal fun fermerLeClavier() {
    // L'API des encarts date de l'API 30 ; les tests tournent sur l'API 35 (CI et poste).
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val automate = instrumentation.uiAutomation
    automate.serviceInfo = automate.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
    attendreLeClavierFerme(
        encart = ::encartLu,
        fenetre = { fenetreDuClavier(automate) },
        cacher = {
            instrumentation.runOnMainSync {
                val saisie = instrumentation.targetContext.getSystemService(InputMethodManager::class.java)
                WindowInspector.getGlobalWindowViews().forEach { vue ->
                    vue.windowInsetsController?.hide(WindowInsets.Type.ime())
                    if (vue.hasWindowFocus()) saisie.hideSoftInputFromWindow(vue.windowToken, 0)
                }
            }
        },
    )
}

/**
 * La boucle de [fermerLeClavier], ses sondes en paramètres : `FermetureDuClavierTest` la rejoue
 * sur un écran simulé. Ouvert ([encart] non nul) : [cacher], puis relire ; fermé trois lectures
 * de suite, c'est fini ; toujours ouvert au bout de [CLAVIER_MS] : l'échec qui le dit.
 *
 * Seul l'encart juge : la liste des fenêtres de l'accessibilité ([fenetre]) ne se lit que pour
 * l'échec. Elle retarde dans les DEUX sens sur un émulateur chargé — un clavier ouvert pour l'app
 * qu'elle ne montre pas encore (#255), une fenêtre qu'elle liste encore 3 s après une fermeture
 * que le serveur confirme (#478 : chaque nouvelle demande annulée, « déjà caché ») — et le geste
 * touche la vue de l'app ([toucherDUnTrait], #468), qu'aucune autre fenêtre ne recouvre.
 */
internal fun attendreLeClavierFerme(
    encart: () -> String?,
    fenetre: () -> Boolean,
    cacher: () -> Unit,
    horloge: () -> Long = System::nanoTime,
    attendre: () -> Unit = { Thread.sleep(PAS_CLAVIER_MS) },
) {
    if (encart() == null) return
    val limite = horloge() + CLAVIER_MS * 1_000_000
    var fermeDepuis = 0
    while (fermeDepuis < 3) {
        val lu = encart()
        if (lu == null) {
            fermeDepuis++
        } else {
            fermeDepuis = 0
            check(horloge() < limite) {
                val liste = if (fenetre()) "listée" else "absente"
                "Toucher : le clavier est encore ouvert après $CLAVIER_MS ms ($lu ; fenêtre du clavier $liste de l'accessibilité)."
            }
            cacher()
        }
        attendre()
    }
}

/** Le temps qu'a le clavier pour se fermer, et le pas entre deux lectures. */
private const val CLAVIER_MS = 3_000L
private const val PAS_CLAVIER_MS = 50L

/**
 * Ce qu'on sait du clavier, pour le dire dans un échec (« non affiché ») : `null`, rien ne le
 * montre ; sinon l'encart d'une fenêtre de l'app (sa hauteur), ou la fenêtre que liste
 * l'accessibilité. Il ne juge rien : [clavierOuvert] et [attendreLeClavierFerme] lisent l'encart.
 */
@RequiresApi(Build.VERSION_CODES.R)
internal fun etatDuClavier(automate: android.app.UiAutomation): String? =
    encartLu() ?: if (fenetreDuClavier(automate)) "fenêtre du clavier" else null

/** L'encart du clavier, lu sur le fil principal ([encartDuClavier]). */
@RequiresApi(Build.VERSION_CODES.R)
private fun encartLu(): String? {
    var encart: String? = null
    InstrumentationRegistry.getInstrumentation().runOnMainSync { encart = encartDuClavier() }
    return encart
}

/** La liste des fenêtres de l'accessibilité montre-t-elle celle du clavier ? */
private fun fenetreDuClavier(automate: android.app.UiAutomation): Boolean =
    automate.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }

/** Sur le fil principal : l'encart `ime` ouvert d'une fenêtre de l'app, celui qui rétrécit la page (#255). */
@RequiresApi(Build.VERSION_CODES.R)
internal fun encartDuClavier(): String? = WindowInspector.getGlobalWindowViews().firstNotNullOfOrNull { vue ->
    val encarts = vue.rootWindowInsets ?: return@firstNotNullOfOrNull null
    val bas = encarts.getInsets(WindowInsets.Type.ime()).bottom
    if (encarts.isVisible(WindowInsets.Type.ime()) || bas > 0) "encart ime de l'app : $bas px" else null
}
