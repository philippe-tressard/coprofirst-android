// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.api.NOTIFICATIONS_SELECTION_PAR_REQUETE
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.REPERE_AVIS
import fr.coprofirst.app.commun.amener
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.toucher
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.fonctions.notifications.push.ReperesPush
import fr.coprofirst.app.navigation.ActionsDeclarees
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.EnTeteDeBarre
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/**
 * Une boîte simulée, comme l'API simulée de l'iOS : des alertes inventées (aucune
 * personne), le volume d'un compte réel — 150 alertes, 12 non lues —, et la borne du
 * contrat sur la sélection (422 au-delà).
 */
private class BoiteSimulee(nombre: Int = 150) : ServiceNotifications {
    var liste = initiale(nombre)
    val selections = mutableListOf<Int>()

    override suspend fun notifications(): List<NotificationRecue> {
        delay(150)
        return liste
    }

    override suspend fun marquerLue(id: Int) {
        liste = liste.map { if (it.id == id) it.copy(lue = true) else it }
    }

    override suspend fun toutMarquerLu() {
        liste = liste.map { it.copy(lue = true) }
    }

    override suspend fun supprimerNotification(id: Int) {
        liste = liste.filterNot { it.id == id }
    }

    override suspend fun supprimerNotifications(ids: Set<Int>) {
        if (ids.size !in 1..NOTIFICATIONS_SELECTION_PAR_REQUETE) throw ErreurService.Inattendue
        selections += ids.size
        liste = liste.filterNot { it.id in ids }
    }

    override suspend fun supprimerLues() {
        liste = liste.filterNot { it.lue }
    }

    private companion object {
        val PASTILLES = listOf(PastilleServie("Urgent", "badge-red"), PastilleServie("Bâtiment A", "badge-gray"))

        // Plus de trois lignes, et sans lien : la seule dont le toucher déplie le texte (#701).
        const val COUPURE = "<p>L'eau sera coupée de 8 h à 11 h dans les bâtiments A et B. Pensez à remplir une carafe la " +
            "veille, à fermer vos robinets avant de partir et à laisser couler l'eau quelques minutes à la reprise, le temps " +
            "qu'elle redevienne claire. Merci de prévenir vos voisins absents.</p>"

        fun initiale(nombre: Int): List<NotificationRecue> {
            val maintenant = Instant.now()
            fun il(heures: Double) = maintenant.minusSeconds((heures * 3600).toLong())
            val recentes = listOf(
                NotificationRecue(5, "ticket", "Votre dossier avance", "<p>Le dossier est passé chez le prestataire.</p>", false, false, il(1.5), "/tickets/41", PASTILLES),
                NotificationRecue(4, "publication", "Coupure d'eau jeudi matin", COUPURE, false, true, il(5.0)),
                NotificationRecue(3, "sondage", "Nouveau sondage", "<p>Quel jour pour la fête des voisins ?</p>", true, false, il(30.0)),
                NotificationRecue(2, "compte", "Compte validé", "<p>Le conseil syndical a validé votre compte.</p>", true, false, il(24.0 * 6)),
            )
            val modeles = listOf("Votre dossier avance", "Nouvelle actualité", "Sondage clôturé", "Nouveau document")
            val anciennes = (0 until (nombre - recentes.size).coerceAtLeast(0)).map { rang ->
                NotificationRecue(
                    100 + rang, "t", modeles[rang % modeles.size], "<p>Une alerte plus ancienne.</p>",
                    lue = rang % 15 != 0, urgente = false, creeLe = il(24.0 * 7 + rang * 12),
                )
            }
            return recentes + anciennes
        }
    }
}

/** L'écran des notifications, comme les tests d'interface de l'iOS (`CommunauteUITests`). */
@RunWith(AndroidJUnit4::class)
class NotificationsInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    private fun ouvrir(boite: BoiteSimulee = BoiteSimulee(), porte: (Destination) -> Boolean = { false }): BoiteSimulee {
        val parcours = ParcoursNotifications(boite)
        val barre = BarreDuHaut()
        // La barre du haut de la feuille : le titre, le sous-titre et les actions que l'écran y déclare.
        ecran.setContent {
            ThemeCoproFirst {
                Column {
                    Row {
                        EnTeteDeBarre("Notifications", barre.sousTitre, Modifier.weight(1f))
                        ActionsDeclarees(barre)
                    }
                    EcranNotifications(parcours, barre, ouvrir = porte)
                }
            }
        }
        return boite
    }

    private fun el(tag: String): SemanticsNodeInteraction = ecran.onNodeWithTag(tag, useUnmergedTree = true)

    private fun toucher(tag: String) = ecran.toucherTag(tag, useUnmergedTree = true)

    /** #250 : l'icône du type, et son libellé lu ; un type absent de la table prend le défaut. */
    @Test
    fun chaqueLignePorteLIconeDeSonType() {
        ouvrir()
        ecran.attendreTag(ReperesNotifications.type(3), useUnmergedTree = true)
        el(ReperesNotifications.type(3)).assertContentDescriptionEquals(TypesNotification.de("sondage").libelle)
        el(ReperesNotifications.type(5)).assertContentDescriptionEquals(TypesNotification.parDefaut.libelle)
    }

    /** #739 : trois sections, au jour de Paris. */
    @Test
    fun lesSectionsDisentLeJour() {
        val hier = LocalDate.now(FormatsDuSite.PARIS).minusDays(1).atTime(12, 0).atZone(FormatsDuSite.PARIS).toInstant()
        ouvrir(BoiteSimulee(4).apply { liste = liste.map { if (it.id == 5) it.copy(creeLe = Instant.now()) else if (it.id == 4) it.copy(creeLe = hier) else it } })
        listOf("Aujourd'hui", "Hier", "Plus anciennes").forEach { ecran.amener(hasText(it, ignoreCase = true)) }
    }

    /** #701 : un toucher marque lue et ouvre ce dont parle l'alerte ; un chevron le dit. */
    @Test
    fun unToucherMarqueLueEtOuvre() {
        val demandees = mutableListOf<Destination>()
        val boite = ouvrir { demandees += it; true }
        ecran.attendreTag(ReperesNotifications.ouvre(5), useUnmergedTree = true)
        el(ReperesNotifications.ouvre(4)).assertDoesNotExist()
        val fermee = hauteur(5)
        toucher(ReperesNotifications.ligne(5))
        ecran.attendreTexte("11 non lues")
        assertEquals(listOf<Destination>(Destination.Element("affaire", "41")), demandees)
        assertEquals(true, boite.liste.first { it.id == 5 }.lue)
        assertEquals("ouverte ailleurs, la carte ne se déplie pas", fermee, hauteur(5))
    }

    /** #701 : sans écran à ouvrir, un toucher marque lue et déplie le texte ; l'appui long le replie. */
    @Test
    fun sansEcranUnToucherDeplieLeTexte() {
        val demandees = mutableListOf<Destination>()
        ouvrir { demandees += it; true }
        ecran.attendreTag(ReperesNotifications.ligne(4))
        val fermee = hauteur(4)
        toucher(ReperesNotifications.ligne(4))
        ecran.attendreTexte("11 non lues")
        ecran.waitUntil(DELAI_MS) { hauteur(4) > fermee }
        el(ReperesNotifications.ligne(4)).performTouchInput { longClick() }
        ecran.waitUntil(DELAI_MS) { hauteur(4) == fermee }
        assertEquals(emptyList<Destination>(), demandees)
    }

    /** #701 : les pastilles servies sous le titre ; « Urgent » s'ajoute quand aucune ne le dit, jamais deux fois. */
    @Test
    fun lesPastillesDUneAlerteSeLisentSousSonTitre() {
        ouvrir(BoiteSimulee(4).apply { liste = liste.map { if (it.id == 5) it.copy(urgente = true) else it } })
        ecran.attendreTag(ReperesNotifications.ligne(5))
        // La carte fusionne ses textes : c'est ce que le lecteur d'écran dit d'un bloc.
        fun textes(id: Int) = ecran.onNodeWithTag(ReperesNotifications.ligne(id)).fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
        assertEquals(listOf("Urgent", "Bâtiment A"), textes(5).filter { it == "Urgent" || it == "Bâtiment A" })
        assertEquals("urgente, sans pastille servie", 1, textes(4).count { it == "Urgent" })
        assertEquals("ni urgente, ni pastille", 0, textes(3).count { it == "Urgent" })
    }

    private fun hauteur(id: Int) = el(ReperesNotifications.ligne(id)).getUnclippedBoundsInRoot().let { it.bottom - it.top }

    /**
     * « Tout marquer lu » et « Modifier » se voient dans la barre du haut, « 12 non lues » sous
     * son titre ; tout se marque lu, et le sous-titre s'en va.
     */
    @Test
    fun toutSeMarqueLu() {
        ouvrir()
        ecran.attendreTag(ReperesNotifications.TOUT_MARQUER_LU)
        el(ReperesNotifications.TOUT_MARQUER_LU).assertIsDisplayed()
        el(ReperesNotifications.MODIFIER).assertIsDisplayed()
        // Sans résidence (`installation` nulle, #280) : l'offre des notifications push ne paraît pas.
        el(ReperesPush.OFFRE).assertDoesNotExist()
        ecran.attendreTag(BarreDuHaut.REPERE_SOUS_TITRE)
        el(BarreDuHaut.REPERE_SOUS_TITRE).assertTextEquals("12 non lues")
        toucher(ReperesNotifications.TOUT_MARQUER_LU)
        ecran.attendreDisparitionTag(ReperesNotifications.TOUT_MARQUER_LU)
        ecran.attendreDisparitionTag(BarreDuHaut.REPERE_SOUS_TITRE)
    }

    /**
     * « Modifier », trois alertes choisies, supprimées après confirmation — en une requête ; le
     * bouton plein rouge attend une sélection, et le sous-titre suit le nombre de non lues.
     */
    @Test
    fun plusieursNotificationsSeSuppriment() {
        val boite = ouvrir()
        ecran.attendreTag(ReperesNotifications.MODIFIER)
        toucher(ReperesNotifications.MODIFIER)
        ecran.attendreTag(ReperesNotifications.SUPPRIMER_SELECTION)
        el(ReperesNotifications.SUPPRIMER_SELECTION).assertIsNotEnabled()
        listOf(5, 4, 3).forEach { ecran.toucherTag(ReperesNotifications.ligne(it)) }
        ecran.attendreTexte("Supprimer (3)")
        el(ReperesNotifications.SUPPRIMER_SELECTION).assertIsDisplayed().toucher()
        ecran.attendreTag(ReperesNotifications.CONFIRMER_SUPPRESSION)
        toucher(ReperesNotifications.CONFIRMER_SUPPRESSION)
        ecran.attendreDisparitionTag(ReperesNotifications.ligne(5))
        assertEquals(listOf(3), boite.selections)
        ecran.attendreTexte("10 non lues")
        toucher(ReperesNotifications.MODIFIER)
        ecran.amenerTag(ReperesNotifications.ligne(2)).assertIsDisplayed()
    }

    /** « Supprimer les lues » : direct, confirmé — la confirmation dit ce qui part —, dit par l'avis, puis absent. */
    @Test
    fun lesLuesSeSupprimentDUnGeste() {
        ouvrir()
        ecran.attendreTag(ReperesNotifications.SUPPRIMER_LUES)
        el(ReperesNotifications.SUPPRIMER_LUES).assertIsDisplayed().toucher()
        ecran.attendreTexte("Les 138 notifications lues")
        toucher(ReperesNotifications.CONFIRMER_SUPPRESSION)
        ecran.attendreTexte("Notifications lues supprimées")
        el(REPERE_AVIS).assertIsDisplayed()
        ecran.attendreDisparitionTag(ReperesNotifications.ligne(3))
        ecran.amenerTag(ReperesNotifications.ligne(5)).assertIsDisplayed()
        ecran.attendreDisparitionTag(ReperesNotifications.SUPPRIMER_LUES)
    }

    /** Plus d'alertes choisies qu'une requête n'en accepte : tout part, sans erreur. */
    @Test
    fun uneGrandeSelectionSeSupprimeEntiere() {
        val nombre = NOTIFICATIONS_SELECTION_PAR_REQUETE + 20
        val boite = ouvrir(BoiteSimulee(nombre))
        ecran.attendreTag(ReperesNotifications.MODIFIER)
        toucher(ReperesNotifications.MODIFIER)
        toucher(ReperesNotifications.TOUT_SELECTIONNER)
        ecran.attendreTexte("Supprimer ($nombre)")
        toucher(ReperesNotifications.SUPPRIMER_SELECTION)
        toucher(ReperesNotifications.CONFIRMER_SUPPRESSION)
        ecran.attendreTexte("Aucune notification")
        assertEquals(listOf(NOTIFICATIONS_SELECTION_PAR_REQUETE, 20), boite.selections)
    }

    private companion object {
        const val DELAI_MS = 10_000L
    }
}
