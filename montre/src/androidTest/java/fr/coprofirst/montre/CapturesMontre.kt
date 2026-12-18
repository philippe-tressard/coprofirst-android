// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.montre

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.services.storage.TestStorage
import androidx.wear.compose.material3.AppScaffold
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.fonctions.notifications.NotificationRecue
import fr.coprofirst.montre.cloche.Cloche
import fr.coprofirst.montre.liaison.EtatLecture
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant

/**
 * Les captures Wear OS de la fiche du Play Store (#615) : l'app elle-même, sur l'émulateur
 * Wear OS de la CI (le poste n'en a pas), écrite dans les sorties du test que la CI joint
 * (« apercu-tuile »), au format jpeg : la fiche refuse un PNG à couche alpha. Une résidence
 * fictive, comme `CapturesPlay` du téléphone ; jamais redessinées.
 */
@RunWith(AndroidJUnit4::class)
class CapturesMontre {
    @get:Rule
    val ecran = createComposeRule()

    private val adresse = "https://residence.exemple.test"
    private val maintenant = Instant.now()
    private val cloche = Cloche.de(
        listOf(
            NotificationRecue(1, "system", "Coupure d'eau jeudi", "", false, true, maintenant.minus(Duration.ofMinutes(20))),
            NotificationRecue(2, "ticket_update", "Votre dossier avance", "", false, false, maintenant.minus(Duration.ofHours(3))),
            NotificationRecue(3, "system", "Assemblée générale le 12 mars", "", true, false, maintenant.minus(Duration.ofDays(2))),
        ),
    )

    private fun capturer(nom: String, depart: EtatMontre, lecture: EtatLecture, repere: String) {
        ecran.setContent { ThemeMontre { AppScaffold { PorteMontre(depart) { lecture } } } }
        ecran.attendreTag(repere)
        ecran.waitForIdle()
        val image = ecran.onRoot().captureToImage().asAndroidBitmap()
        assertTrue("capture $nom : ${image.width} × ${image.height}", image.width >= COTE_MIN && image.width == image.height)
        TestStorage().openOutputFile(nom).use { sortie -> image.compress(Bitmap.CompressFormat.JPEG, 95, sortie) }
    }

    @Test
    fun laClocheDUneResidence() = capturer(
        "montre-1-cloche.jpg",
        EtatMontre.Reliee(adresse, "Les Tilleuls"),
        EtatLecture.Lue("Les Tilleuls", adresse, cloche),
        ReperesMontre.alerte(1),
    )

    @Test
    fun laMontreAttendLeTelephone() = capturer(
        "montre-2-telephone.jpg",
        EtatMontre.NonReliee,
        EtatLecture.NonReliee,
        ReperesMontre.NON_RELIEE,
    )

    private companion object {
        /** Le plus petit côté qu'accepte la fiche Wear OS du Play Store. */
        const val COTE_MIN = 384
    }
}
