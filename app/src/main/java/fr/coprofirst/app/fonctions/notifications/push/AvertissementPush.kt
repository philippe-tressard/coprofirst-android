// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import fr.coprofirst.app.ActiviteAccueil
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.partage.R as RCommun

/**
 * L'avertissement sur le téléphone (#280) : un canal, « Alertes de la résidence », qui SONNE
 * (importance haute) — seules partent vers un téléphone l'alerte d'une actualité ⚡ urgente (coprofirst v3.120.0,
 * spec push §12) et, chez le conseil syndical et l'administrateur, celle d'un dossier urgent (coprofirst#4325, #790) :
 * le serveur choisit, l'app montre l'une comme l'autre. Le relais n'envoie aucun texte
 * (coprofirst#3506) : l'app compose la bannière, sa phrase fixe (`CORPS` du serveur) dans la langue
 * appliquée (#501) — rien de l'alerte ; l'icône, le logo de CoproFirst que le système teinte (comme la complication de
 * la montre). Le toucher ouvre l'app avec l'abonnement, et l'app la cloche de sa résidence.
 *
 * Le détail la remplace ensuite (`detailler`, #701), lu par l'app auprès de la résidence : le titre de
 * l'alerte, ses pastilles sur une ligne, le début de son texte ; le toucher ouvre ce dont elle parle.
 * L'écran verrouillé qui masque les contenus garde la phrase fixe (`setPublicVersion`).
 * Un avertissement par résidence : le suivant remplace le précédent (étiquette =
 * l'abonnement, comme `collapse_key`).
 */
object AvertissementPush {
    /** Le canal, nommé aussi au manifeste (`default_notification_channel_id`) pour l'app en arrière-plan. */
    const val CANAL = "alertes"

    /** Crée le canal (sans effet s'il existe) : avant la demande d'autorisation, et avant tout avertissement. */
    fun creerCanal(contexte: Context) {
        val canal = NotificationChannelCompat.Builder(CANAL, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(contexte.getString(R.string.push_canal))
            .setDescription(contexte.getString(R.string.push_canal_description))
            .build()
        NotificationManagerCompat.from(contexte).createNotificationChannel(canal)
    }

    /** L'intention du toucher : l'app, l'abonnement, et le `lien` de l'alerte une fois lue. */
    fun ouverture(contexte: Context, abonnement: String, lien: String? = null): Intent =
        Intent(contexte, ActiviteAccueil::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(NotificationsPush.CLE_ABONNEMENT, abonnement)
            .apply { if (lien != null) putExtra(NotificationsPush.CLE_LIEN, lien) }

    /**
     * Met l'alerte lue à la place de la phrase fixe, sans resonner. Seulement si l'avertissement est encore
     * là : touché ou balayé pendant la lecture, il reviendrait, et sonnerait.
     */
    fun detailler(contexte: Context, abonnement: String, alerte: AlerteLue, silencieux: Boolean) {
        val affiche = NotificationManagerCompat.from(contexte).activeNotifications.any { it.tag == abonnement && it.id == ID }
        if (affiche) poster(contexte, abonnement, silencieux, alerte)
    }

    /** Ôte l'avertissement de cet abonnement. */
    fun retirer(contexte: Context, abonnement: String) = NotificationManagerCompat.from(contexte).cancel(abonnement, ID)

    /**
     * Montre l'avertissement d'une notification arrivée. `silencieux` : la résidence est à
     * l'écran — rangé sans bruit, comme le `.list` de l'iOS. Sans autorisation, rien ne se
     * montre (le système le refuserait).
     */
    fun montrer(contexte: Context, abonnement: String, silencieux: Boolean) = poster(contexte, abonnement, silencieux, null)

    @SuppressLint("MissingPermission") // l'autorisation se lit juste avant (areNotificationsEnabled)
    private fun poster(contexte: Context, abonnement: String, silencieux: Boolean, alerte: AlerteLue?) {
        val centre = NotificationManagerCompat.from(contexte)
        if (!centre.areNotificationsEnabled()) return
        creerCanal(contexte)
        centre.notify(abonnement, ID, composer(contexte, abonnement, silencieux, alerte))
    }

    /** La bannière : le nom de l'app et la phrase fixe, dans la langue de `contexte` (#501), ou l'alerte lue (#701). */
    fun composer(contexte: Context, abonnement: String, silencieux: Boolean, alerte: AlerteLue? = null): Notification {
        val toucher = PendingIntent.getActivity(
            contexte, abonnement.hashCode(), ouverture(contexte, abonnement, alerte?.lien),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val avis = NotificationCompat.Builder(contexte, CANAL)
            .setSmallIcon(RCommun.drawable.logo)
            .setContentTitle(contexte.getString(R.string.nom_app))
            .setContentText(contexte.getString(R.string.push_texte))
            .setContentIntent(toucher)
            .setAutoCancel(true)
            .setSilent(silencieux)
        if (alerte == null) return avis.build()
        val generique = avis.build()
        val pastilles = alerte.pastilles.joinToString(Separateur.point) { it.texte }
        return avis
            .setContentTitle(alerte.titre)
            .setContentText(alerte.extrait)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(pastilles, alerte.extrait).filter(String::isNotBlank).joinToString("\n")))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(generique)
            .setOnlyAlertOnce(true)
            .build()
    }

    private const val ID = 1
}
