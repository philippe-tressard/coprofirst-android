// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.session.VersionContrat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rendre un lot, retirer un locataire sans bail, commenter un bail (coprofirst#4055, #716), contre la résidence simulée et
 * par le vrai client ; une installation plus ancienne garde l'écran d'avant.
 */
@RunWith(AndroidJUnit4::class)
class RendreUnLotInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private var residence = RetoursSimules.locataire()
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur { m, chemin, corps -> residence.repondre(m, chemin, corps) } }

    @After
    fun fermer() = serveur.close()

    private fun ouvrir() = ecran.ouvrirMesLots(serveur, VersionContrat.LOTS_RENDUS.toString())

    private fun ecrites() = residence.recues.filter { it.startsWith("POST") }

    /** Le lot loué sans bail se lit à côté du bail ; le motif est exigé ; rendu, il s'en va, et le mot laissé se relit. */
    @Test
    fun leLocataireRendUnLot() {
        ouvrir()
        ecran.attendreTexte("Autres lots loués (1)")
        ecran.attendreTexte("C'est votre seul logement")
        ecran.attendreDisparitionTag(ReperesMonLot.rendre(15))
        ecran.attendreDisparitionTag(ReperesMonLot.LOTS_RENDUS)
        ecran.toucherTag(ReperesMonLot.rendre(417))
        ecran.attendreTexte("Le lot et ses badges lui reviennent tout de suite, et il en est averti.")
        ecran.attendreTexte("Il ne se modifie pas.")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Choisissez un motif")
        assertTrue("sans motif, rien ne part", ecrites().isEmpty())
        ecran.toucherTexte("Ce lot ne m’a pas été remis")
        ecran.amenerTag(ReperesMonLot.COMMENTAIRE).performTextInput("La cave était occupée.")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Lot rendu à votre propriétaire")
        ecran.attendreDisparition(hasText("Autres lots loués", substring = true))
        assertEquals(
            listOf("POST /api/bailleur/mes-lots-loues/417/rendre {\"motif\":\"jamais_remis\",\"commentaire\":\"La cave était occupée.\"}"), ecrites(),
        )
        ecran.toucherTag(ReperesMonLot.LOTS_RENDUS)
        ecran.attendreTexte("Motif : lot jamais remis au locataire")
        ecran.attendreTexte("La cave était occupée.")
    }

    /** Un seul lot loué : rien ne se rend, et le refus se tait, comme sur le site. */
    @Test
    fun leSeulLotNeDitRien() {
        residence.retours.aRendre = FixturesRetours.SEUL_LOT
        ouvrir()
        ecran.attendreTag(ReperesMonLot.commenter(3))
        ecran.attendreDisparitionTag(ReperesMonLot.rendre(15))
        ecran.onAllNodesWithText("C'est votre seul lot", substring = true).assertCountEquals(0)
    }

    /** Le commentaire est requis ; ajouté, l'historique s'ouvre et le montre. */
    @Test
    fun leLocataireCommenteSonBail() {
        ouvrir()
        ecran.toucherTag(ReperesMonLot.commenter(3))
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Écrivez un commentaire")
        ecran.amenerTag(ReperesMonLot.COMMENTAIRE).performTextInput("La serrure est changée.")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Commentaire ajouté")
        ecran.attendreTexte("La serrure est changée.")
        ecran.attendreTexte("31/12/2026")
        assertEquals(listOf("POST /api/bailleur/mes-locations/3/commentaires {\"commentaire\":\"La serrure est changée.\"}"), ecrites())
    }

    /** Un locataire rattaché sans bail occupe le lot ; retiré, le lot redevient vacant. */
    @Test
    fun leBailleurRetireUnLocataireSansBail() {
        residence = ResidenceSimulee(moi = FixturesMonLot.moiBailleur).apply { retours.rendus = FixturesRetours.RENDUS }
        ouvrir()
        ecran.attendreTexte("Alix FICTIF (sans bail)")
        ecran.attendreTexte("Lots vacants (1)")
        ecran.toucherTag(ReperesMonLot.retirer(417, 83))
        ecran.attendreTexte("Ses badges vous reviennent tout de suite.")
        ecran.toucherTag(ReperesMonLot.ENREGISTRER)
        ecran.attendreTexte("Lot retiré")
        ecran.attendreTexte("Lots vacants (2)")
        ecran.attendreDisparition(hasText("(sans bail)", substring = true))
        assertEquals(1, ecrites().count { it.startsWith("POST /api/bailleur/lots/417/locataires/83/retirer") })
        ecran.toucherTag(ReperesMonLot.onglet("location"))
        ecran.toucherTexte("Archives (1)", substring = true)
        ecran.toucherTag(ReperesMonLot.LOTS_RENDUS)
        ecran.attendreTexte("Je n'ai jamais eu la télécommande.")
        ecran.attendreTag(ReperesMonLot.commenter(2))
    }

    /** Les locataires sans bail illisibles : aucun lot n'est dit vacant, et l'échec se dit. */
    @Test
    fun desLocatairesIllisiblesNeFontPasUnLotVacant() {
        residence = ResidenceSimulee(moi = FixturesMonLot.moiBailleur).apply { retours.sansBail = null }
        ouvrir()
        ecran.attendreTexte("Impossible de lire les locataires de vos lots")
        ecran.attendreTexte("Occupé")
        ecran.onAllNodesWithText("Vacant", substring = true, ignoreCase = true).assertCountEquals(0)
    }

    /** Sous le contrat 4.18.0 : l'écran d'avant, sans bouton mort. */
    @Test
    fun uneInstallationPlusAncienneGardeLEcranDAvant() {
        ecran.ouvrirMesLots(serveur)
        ecran.attendreTag(ReperesMonLot.historiqueDuBail(3))
        listOf(ReperesMonLot.rendre(417), ReperesMonLot.rendre(450), ReperesMonLot.commenter(3)).forEach { ecran.attendreDisparitionTag(it) }
        ecran.onAllNodesWithText("Autres lots loués", substring = true).assertCountEquals(0)
        assertTrue(residence.recues.none { it.contains("rendre") || it.contains("rendus") || it.contains("sans-bail") })
    }
}
