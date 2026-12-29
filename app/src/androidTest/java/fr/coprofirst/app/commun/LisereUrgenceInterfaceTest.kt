// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.charte.Couleurs
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.fil.CarteDuFil
import fr.coprofirst.app.commun.fil.CibleDuFil
import fr.coprofirst.app.commun.fil.ElementDuFil
import fr.coprofirst.app.commun.fil.MetaDuFil
import fr.coprofirst.app.commun.fil.repereCarte
import fr.coprofirst.app.fonctions.affaires.Affaire
import fr.coprofirst.app.fonctions.affaires.CarteAffaire
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * Le liseré d'une urgence a la MÊME largeur au Fil et dans Dossiers (`Mise.lisereUrgence`), en
 * clair comme en sombre : mesuré sur les pixels peints, à mi-hauteur de chaque carte. Tout est inventé.
 */
@RunWith(AndroidJUnit4::class)
class LisereUrgenceInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @Test
    fun lesDeuxCartesPeignentLeMemeLisere() {
        val sombre = mutableStateOf(false)
        lateinit var couleurs: Couleurs
        var attendue = 0
        val element = element()
        ecran.setContent {
            ThemeCoproFirst(sombre = sombre.value) {
                couleurs = LocalCouleurs.current
                attendue = with(LocalDensity.current) { Mise.lisereUrgence.roundToPx() }
                Column {
                    CarteDuFil(element, session = null)
                    CarteAffaire(affaire(), archive = false, ouvrir = {}, modifier = Modifier.testTag(DOSSIER))
                }
            }
        }
        for (theme in listOf(false, true)) {
            sombre.value = theme
            ecran.waitForIdle()
            assertEquals("au Fil, sombre=$theme", attendue, largeurPeinte(repereCarte(element), couleurs))
            assertEquals("dans Dossiers, sombre=$theme", attendue, largeurPeinte(DOSSIER, couleurs))
        }
    }

    /** Le nombre de pixels de la teinte de danger qui se suivent depuis le bord gauche. */
    private fun largeurPeinte(repere: String, couleurs: Couleurs): Int {
        val image = ecran.onNodeWithTag(repere).captureToImage().toPixelMap()
        return (0 until image.width).takeWhile { image[it, image.height / 2] == couleurs.danger }.size
    }

    private companion object {
        const val DOSSIER = "dossier"
        const val TITRE = "Fuite au local vélos"
        val QUAND: Instant = Instant.parse("2026-12-20T09:00:00Z")

        fun affaire() = Affaire(
            id = 7, numero = "#7", titre = TITRE, apercu = "<p>Sous l'escalier.</p>", creeLe = QUAND, urgente = true,
            statut = "en_cours", statutLibelle = "Chez le syndic", categorie = "panne", categorieLibelle = "Panne",
        )

        fun element() = ElementDuFil(
            id = "ticket_mis_a_jour:7", type = "ticket_mis_a_jour", date = QUAND, titre = TITRE, detail = null,
            cible = CibleDuFil.Affaire(7), meta = MetaDuFil(ticketId = 7, natures = listOf("activite"), urgente = true),
        )
    }
}
