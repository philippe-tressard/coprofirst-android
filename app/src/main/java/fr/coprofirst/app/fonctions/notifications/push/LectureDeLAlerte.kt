// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

import android.content.Context
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.coprofirst.app.commun.LangueAppliquee

/**
 * Le détail de l'alerte, lu APRÈS l'avertissement (#701) : `ServiceFcm` montre d'abord la phrase fixe, puis
 * demande ce travail, qui lit l'alerte et la met à sa place, sans resonner. Firebase le veut ainsi : aucun
 * réseau dans `onMessageReceived`, un travail ACCÉLÉRÉ de WorkManager ensuite. Avant Android 12, l'accéléré
 * serait un service au premier plan, avec sa propre notification : la demande y est ordinaire, et part
 * aussitôt le réseau là.
 *
 * Il ne porte que l'abonnement opaque — jamais le jeton, que WorkManager écrirait en clair dans sa base. Un
 * travail par résidence, le dernier remplace l'autre. Tout échec laisse l'avertissement tel qu'il est.
 */
class LectureDeLAlerte(contexte: Context, parametres: WorkerParameters) : CoroutineWorker(contexte, parametres) {
    override suspend fun doWork(): Result {
        val abonnement = inputData.getString(ABONNEMENT) ?: return Result.success()
        // La langue appliquée, comme `ServiceFcm` : elle fait aussi celle des pastilles servies.
        val contexte = LangueAppliquee.envelopper(applicationContext)
        when (val lecture = NotificationsPush.de(contexte).lireLAlerte(abonnement)) {
            is LectureAlerte.Lue -> AvertissementPush.detailler(contexte, abonnement, lecture.alerte, inputData.getBoolean(SILENCIEUX, false))
            LectureAlerte.SansReseau -> if (runAttemptCount < ESSAIS - 1) return Result.retry()
            LectureAlerte.JetonRefuse, LectureAlerte.Rien -> Unit
        }
        return Result.success()
    }

    companion object {
        private const val ABONNEMENT = "abonnement"
        private const val SILENCIEUX = "silencieux"

        /** Le réseau qui manque se réessaie deux fois ; ensuite la cloche dit tout. */
        private const val ESSAIS = 3

        fun demander(contexte: Context, abonnement: String, silencieux: Boolean) {
            WorkManager.getInstance(contexte)
                .enqueueUniqueWork("alerte:$abonnement", ExistingWorkPolicy.REPLACE, travail(abonnement, silencieux))
        }

        internal fun travail(abonnement: String, silencieux: Boolean): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<LectureDeLAlerte>()
                .setInputData(Data.Builder().putString(ABONNEMENT, abonnement).putBoolean(SILENCIEUX, silencieux).build())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST) }
                .build()
    }
}
