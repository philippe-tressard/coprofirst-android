// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.fil

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.entree.ServeurDeTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

/**
 * #461 : le fil se date à l'horloge du fil (`LocalHorlogeDuFil`), jamais à la pendule de
 * l'émulateur. `leFilMontreSesCartes` rougissait dans les deux minutes après minuit à Paris :
 * ses cartes, d'une minute plus tôt, tombaient la veille.
 */
@RunWith(AndroidJUnit4::class)
class FilAMinuitInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val serveur = ServeurDeTest()

    @After
    fun fermer() = serveur.close()

    /**
     * L'horloge à 00:00:30 DEMAIN, à Paris : les cartes, d'une et deux minutes plus tôt, sont
     * d'aujourd'hui — donc « HIER » pour l'écran. À la pendule de l'émulateur, elles seraient
     * « AUJOURD'HUI » : rouge si l'écran ne lit pas l'horloge du fil, quelle que soit l'heure.
     */
    @Test
    fun uneMinuteAvantMinuitAParisCEstHier() {
        val demain = LocalDate.now(FormatsDuSite.PARIS).plusDays(1)
        ecran.ouvrirLeFil(serveur, FilInterfaceTest.aParis(demain, LocalTime.of(0, 0, 30)))
        ecran.attendreTag("fil.ticket_ouvert:41")
        ecran.attendreTexte("HIER")
        ecran.onAllNodes(hasText("AUJOURD'HUI", substring = true)).assertCountEquals(0)
    }
}
