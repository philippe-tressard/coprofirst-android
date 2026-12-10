// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.montre

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material3.AppScaffold
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.session.ChiffrementKeystore
import fr.coprofirst.montre.audience.VuesDeLaMontre
import fr.coprofirst.montre.liaison.CoffrePreferences
import fr.coprofirst.montre.liaison.LectureMontre
import fr.coprofirst.montre.liaison.Liaisons
import kotlinx.coroutines.launch

/** L'unique activité de la montre. */
class ActiviteMontre : ComponentActivity() {
    /** La langue de l'appareil — la montre n'a pas de Profil (#470, `LangueAppliquee`). */
    override fun attachBaseContext(base: Context) = super.attachBaseContext(LangueAppliquee.envelopper(base, choix = null))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La liaison que le téléphone a transmise (jeton chiffré au Keystore) et la lecture de la
        // cloche, avec sa dernière lecture gardée pour le hors-ligne (#207, lots 2b et 6).
        val coffre = CoffrePreferences(this, ChiffrementKeystore(CoffrePreferences.ALIAS))
        val lecture = LectureMontre.de(this)
        val depart = EtatMontre.auLancement(Liaisons.valide(coffre)?.let { EtatMontre.Reliee(it.adresse, it.residence) })
        // La cloche vue part à la mesure d'audience, si le téléphone l'a permise (#434).
        val vues = VuesDeLaMontre.de(this)
        val noterLaVue = { lifecycleScope.launch { vues.noter(VuesDeLaMontre.CLOCHE) }; Unit }
        setContent {
            ThemeMontre {
                AppScaffold {
                    PorteMontre(depart, noterLaVue) {
                        lecture.lire().also { MiseAJourDesSurfaces.demander(this@ActiviteMontre) }
                    }
                }
            }
        }
    }
}
