// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

import androidx.core.app.NotificationCompat
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * La bannière d'une notification push, que l'app compose elle-même (#501) : le relais n'envoie
 * qu'un message de données, sans texte (coprofirst#3506). Le titre est le nom de l'app, le texte la
 * phrase fixe du serveur (`CORPS`, « Vous avez une nouvelle notification. »), dans la langue
 * appliquée — son anglais est celui que le serveur a fixé pour l'iOS (coprofirst#3320).
 */
class AvertissementPushInterfaceTest {
    private val cible = InstrumentationRegistry.getInstrumentation().targetContext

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
}
