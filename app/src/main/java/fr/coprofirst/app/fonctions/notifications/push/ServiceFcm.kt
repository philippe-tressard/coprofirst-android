// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

import android.app.ActivityManager
import android.content.Context
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.navigation.CompteurNonLues
import kotlinx.coroutines.launch

/**
 * Ce que Firebase Messaging remet à l'app (#280). Un message de DONNÉES (coprofirst#3506, #501) :
 * l'abonnement opaque seul (`data.a`, spec push §5 et §11) — ni texte, ni rien de la résidence
 * ou de l'alerte. `onMessageReceived` le reçoit au premier plan comme en arrière-plan ou app
 * fermée, décide (`NotificationsPush.arrivee`) et compose la bannière dans la langue appliquée
 * (`AvertissementPush`) ; le toucher ouvre l'app avec l'abonnement (`ActiviteAccueil`). Le détail se
 * lit ensuite, dans un travail à part (`LectureDeLAlerte`, #701) : jamais de réseau ici.
 * Rien ne se journalise.
 */
class ServiceFcm : FirebaseMessagingService() {
    /** La langue appliquée, choix du compte sinon appareil (#470, `LangueAppliquee`). */
    override fun attachBaseContext(base: Context) = super.attachBaseContext(LangueAppliquee.envelopper(base))

    override fun onCreate() {
        // Firebase n'est jamais initialisé au lancement : un message peut réveiller l'app avant.
        ConfigFirebase.initialiser(this)
        super.onCreate()
    }

    override fun onNewToken(token: String) {
        val push = NotificationsPush.de(this)
        if (!push.relaisActif) return
        NotificationsPush.portee.launch { push.jetonRecu(JetonPush(token)) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val push = NotificationsPush.de(this)
        if (!push.relaisActif) return
        val abonnement = message.data[NotificationsPush.CLE_ABONNEMENT] ?: return
        val arrivee = push.arrivee(abonnement, auPremierPlan())
        if (arrivee is ArriveePush.ResidenceOuverte) CompteurNonLues.partage.demanderRelecture(arrivee.residence)
        if (arrivee != ArriveePush.Ignoree) {
            val silencieux = arrivee is ArriveePush.ResidenceOuverte
            AvertissementPush.montrer(this, abonnement, silencieux)
            if (push.saitLireLAlerte(abonnement)) LectureDeLAlerte.demander(this, abonnement, silencieux)
        }
    }

    /** L'app est-elle à l'écran ? Hors de l'écran, un avis sonne toujours (#501). */
    private fun auPremierPlan(): Boolean {
        val processus = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        return processus.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}
