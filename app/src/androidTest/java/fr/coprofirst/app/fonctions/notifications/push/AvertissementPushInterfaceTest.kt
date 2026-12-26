// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.NetworkType
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.notifications.PastilleServie
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * La bannière d'une notification push, que l'app compose elle-même (#501) : le relais n'envoie
 * qu'un message de données, sans texte (coprofirst#3506). Le titre est le nom de l'app, le texte la
 * phrase fixe du serveur (`CORPS`, « Vous avez une nouvelle notification. »), dans la langue
 * appliquée — son anglais est celui que le serveur a fixé pour l'iOS (coprofirst#3320).
 */
class AvertissementPushInterfaceTest {
    private val cible = InstrumentationRegistry.getInstrumentation().targetContext

    private val alerte = AlerteLue(
        "⚡ Coupure d'eau", listOf(PastilleServie("🔴 Urgent", "badge-red"), PastilleServie("Actualité", "badge-blue")),
        "L'eau sera coupée ce matin.", "/tickets/12",
    )

    private fun Notification.texte(cle: String) = extras.getCharSequence(cle)?.toString()

    /** `envelopper` pose la langue de l'interface pour tout le processus : la suite reste en français. */
    @After
    fun remettreLeFrancais() {
        LangueAppliquee.envelopper(cible, LangueDeLInterface.FRANCAIS)
    }

    @Test
    fun laBanniereSeComposeDansLaLangueAppliquee() {
        val attendus = mapOf(
            LangueDeLInterface.FRANCAIS to "Vous avez une nouvelle notification.",
            LangueDeLInterface.ANGLAIS to "You have a new notification.",
        )
        attendus.forEach { (langue, texte) ->
            val contexte = LangueAppliquee.envelopper(cible, langue)
            val extras = AvertissementPush.composer(contexte, "abonnement-de-test", silencieux = true).extras
            assertEquals(langue, "CoproFirst", extras.getCharSequence(NotificationCompat.EXTRA_TITLE).toString())
            assertEquals(langue, texte, extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString())
        }
    }

    /**
     * L'alerte lue (#701) : son titre sans le nom de l'app, ses pastilles puis son texte ; elle ne resonne
     * pas, et l'écran verrouillé qui masque les contenus garde la phrase fixe.
     */
    @Test
    fun lAlerteLueRemplaceLaPhraseFixeSansResonner() {
        val contexte = LangueAppliquee.envelopper(cible, LangueDeLInterface.FRANCAIS)
        val avis = AvertissementPush.composer(contexte, "abonnement-de-test", silencieux = false, alerte)
        assertEquals("⚡ Coupure d'eau", avis.texte(NotificationCompat.EXTRA_TITLE))
        assertEquals("L'eau sera coupée ce matin.", avis.texte(NotificationCompat.EXTRA_TEXT))
        assertEquals("🔴 Urgent${Separateur.point}Actualité\nL'eau sera coupée ce matin.", avis.texte(NotificationCompat.EXTRA_BIG_TEXT))
        assertTrue(avis.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, avis.visibility)
        assertEquals("CoproFirst", avis.publicVersion.texte(NotificationCompat.EXTRA_TITLE))
        assertEquals("Vous avez une nouvelle notification.", avis.publicVersion.texte(NotificationCompat.EXTRA_TEXT))
        assertEquals(AvertissementPush.CANAL, avis.channelId)
        val intention = AvertissementPush.ouverture(cible, "abonnement-de-test", alerte.lien)
        assertEquals("/tickets/12", intention.getStringExtra(NotificationsPush.CLE_LIEN))
    }

    /** Touché ou balayé pendant la lecture, l'avertissement ne revient pas ; encore là, il se détaille. */
    @Test
    fun leDetailNeRamenePasUnAvertissementParti() {
        val abonnement = "abonnement-du-detail"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(cible.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val centre = cible.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assumeTrue("notifications refusées à l'app de test", centre.areNotificationsEnabled())
        fun titre() = centre.activeNotifications.firstOrNull { it.tag == abonnement }?.notification?.texte(NotificationCompat.EXTRA_TITLE)
        fun attendre(voulu: String?) {
            val fin = System.currentTimeMillis() + DELAI_MS
            while (titre() != voulu && System.currentTimeMillis() < fin) Thread.sleep(PAS_MS)
            assertEquals(voulu, titre())
        }
        try {
            AvertissementPush.detailler(cible, abonnement, alerte, silencieux = true)
            Thread.sleep(ATTENTE_MS)
            assertEquals("rien n'était affiché", null, titre())
            AvertissementPush.montrer(cible, abonnement, silencieux = true)
            attendre("CoproFirst")
            AvertissementPush.detailler(cible, abonnement, alerte, silencieux = true)
            attendre("⚡ Coupure d'eau")
        } finally {
            AvertissementPush.retirer(cible, abonnement)
        }
        attendre(null)
    }

    /** Le travail ne porte que l'abonnement : WorkManager écrit ses données en clair. */
    @Test
    fun leTravailAttendLeReseauEtNePorteQueLAbonnement() {
        val demande = LectureDeLAlerte.travail("abonnement-de-test", silencieux = true).workSpec
        assertEquals(mapOf("abonnement" to "abonnement-de-test", "silencieux" to true), demande.input.keyValueMap)
        assertEquals(NetworkType.CONNECTED, demande.constraints.requiredNetworkType)
        assertEquals(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, demande.expedited)
    }

    private companion object {
        const val DELAI_MS = 5_000L
        const val ATTENTE_MS = 500L
        const val PAS_MS = 50L
    }
}
