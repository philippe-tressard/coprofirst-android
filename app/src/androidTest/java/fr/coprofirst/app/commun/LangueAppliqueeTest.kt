// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.ReplisServis
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * La langue appliquée (#470) sur un vrai contexte : le choix du compte l'emporte sur l'appareil
 * (ici le français, posé par `ExecuteurEnFrancais`), et une fois l'anglais appliqué, les
 * ressources (`values-en`), les pluriels, les formats et les textes du code de données
 * (`selon`) le parlent tous. Une langue que l'app ne parle pas suit l'appareil.
 */
@RunWith(AndroidJUnit4::class)
class LangueAppliqueeTest {
    // Le contexte de l'APPLICATION, celui qu'`ExecuteurEnFrancais` a vu passer au français : celui
    // de l'instrumentation (`targetContext`) garde la langue de l'émulateur (#476).
    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val avril = Instant.parse("2026-04-02T14:30:00Z")

    @After
    fun remettreLeFrancais() {
        LangueAppliquee.garder(contexte, null)
        LangueAppliquee.envelopper(contexte, null)
        // La suite partage le processus : un anglais resté ici parlerait dans les tests suivants.
        val restee = LangueDeLInterface.langue
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        assertEquals(LangueDeLInterface.FRANCAIS, restee)
    }

    @Test
    fun leChoixAnglaisDuCompteFaitToutParlerAnglais() {
        val anglais = LangueAppliquee.envelopper(contexte, "en")
        assertEquals("Language", anglais.getString(R.string.profil_langue))
        assertEquals("1 attachment", anglais.resources.getQuantityString(R.plurals.pieces_documents, 1, 1))
        assertEquals("2 Apr 2026", FormatsDuSite.date(avril))
        assertEquals("Status to check on the site", ReplisServis.ETAT)
    }

    @Test
    fun sansChoixLAppareilDecide() {
        val francais = LangueAppliquee.envelopper(contexte, null)
        assertEquals("Langue", francais.getString(R.string.profil_langue))
        assertEquals("1 pièce jointe", francais.resources.getQuantityString(R.plurals.pieces_documents, 1, 1))
        assertEquals("2 avr. 2026", FormatsDuSite.date(avril))
        assertEquals("Langue", LangueAppliquee.envelopper(contexte, "de").getString(R.string.profil_langue))
    }

    @Test
    fun garderNeDitChangeQueSiLaLangueAppliqueeChange() {
        LangueAppliquee.envelopper(contexte, null)
        assertTrue(LangueAppliquee.garder(contexte, "en"))
        assertFalse(LangueAppliquee.garder(contexte, "en"))
        assertEquals("en", LangueAppliquee.choixGarde(contexte))
        // Le français choisi sur un appareil français : rien ne change à l'écran.
        assertFalse(LangueAppliquee.garder(contexte, "fr"))
    }
}
