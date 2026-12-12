// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import android.os.SystemClock
import androidx.test.runner.AndroidJUnitRunner

/**
 * L'exécuteur des tests d'interface du téléphone et de la montre (#470) : l'app y parle
 * FRANÇAIS, quelle que soit la langue de l'émulateur (celui de la CI est en anglais). L'app
 * suit la langue de l'appareil (`LangueAppliquee`) et les écrans de test sont hébergés hors de
 * `ActiviteAccueil` (`createComposeRule`) : sans lui, `values-en` répondrait à leur place.
 *
 * Il pose la langue de l'app (Android 13 et plus, `LocaleManager`) avant tout test et attend
 * que l'application la voie ; sinon il échoue — une suite jouée dans une autre langue ne
 * prouverait rien. Un appareil plus ancien n'est pas pris en charge : il le dit.
 *
 * La langue posée RESTE sur l'appareil après la suite (réglage du système) : pour voir l'app en
 * anglais sur l'AVD du poste après des tests, Réglages › Apps › CoproFirst › Langue, ou
 * `adb shell cmd locale set-app-locales fr.coprofirst.app --locales en`.
 */
class ExecuteurEnFrancais : AndroidJUnitRunner() {
    /**
     * Sur le fil de l'instrumentation, avant les tests : le fil principal reste libre
     * d'appliquer le changement de configuration. Attendre dans `onCreate`, sur le fil principal,
     * le bloquait — la langue ne changeait jamais, et l'instrumentation tombait (#476).
     */
    override fun onStart() {
        error("ESSAI JETABLE #477 : instrumentation tombée exprès, à retirer avant fusion")
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            "ExecuteurEnFrancais : Android 13 (API 33) au moins, pour poser la langue de l'app"
        }
        val cible = targetContext
        cible.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags("fr-FR")
        val limite = SystemClock.uptimeMillis() + ATTENTE_MS
        while (cible.applicationContext.resources.configuration.locales[0].language != "fr") {
            check(SystemClock.uptimeMillis() < limite) { "ExecuteurEnFrancais : l'app n'est pas passée en français" }
            SystemClock.sleep(PAS_MS)
        }
        super.onStart()
    }

    private companion object {
        const val ATTENTE_MS = 10_000L
        const val PAS_MS = 50L
    }
}
