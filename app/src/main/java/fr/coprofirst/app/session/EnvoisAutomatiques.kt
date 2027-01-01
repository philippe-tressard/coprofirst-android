// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.modeles.ApercuLectureEntree
import fr.coprofirst.api.modeles.AppareilEnregistre
import fr.coprofirst.api.modeles.LibellePerimetreEntree
import fr.coprofirst.api.modeles.LotAudience
import fr.coprofirst.api.modeles.MontreDemandee
import fr.coprofirst.api.modeles.NomSaisi
import fr.coprofirst.api.routes.AppareilsApi
import fr.coprofirst.api.routes.AuthApi
import fr.coprofirst.api.routes.LecturesApi
import fr.coprofirst.api.routes.MontresApi
import fr.coprofirst.api.routes.NomsApi
import fr.coprofirst.api.routes.NotificationsApi
import fr.coprofirst.api.routes.PerimetresApi
import fr.coprofirst.api.routes.TelemetryApi
import fr.coprofirst.app.session.ListeDesLectures.Companion.ID
import fr.coprofirst.app.session.ListeDesLectures.Companion.muet

/**
 * LA liste des écritures que l'app envoie d'elle-même (#823), par le chemin des routes générées : personne n'en attend la réponse, et
 * rien ne se perd si l'écran change de forme — `EnvoisEnVol` ne les compte pas. Toute autre écriture compte :
 * un geste nouveau n'a rien à déclarer, seule une requête automatique s'ajoute ici.
 */
internal val EnvoisAutomatiques = RoutesNommees(
    listOf(
        // La mesure d'audience : toutes les 30 secondes, et au passage en arrière-plan — quand un pliable se replie.
        TelemetryApi("", muet).postTelemetryCollectRequestConfig(LotAudience(emptyList()), null).path,
        // Le renouvellement d'une session expirée, lecture comprise ; l'écriture qu'il rejoue compte d'un bout à l'autre (`SessionOuverte`).
        AuthApi("", muet).postAuthRefreshRequestConfig(null).path,
        // Le téléphone et sa montre, à l'ouverture d'une résidence, dans la portée de l'app.
        AppareilsApi("", muet).postAppareilsRequestConfig(AppareilEnregistre("", ""), null).path,
        AppareilsApi("", muet).postAppareilsAbonnementJetonLectureRequestConfig(ID.toString(), null).path,
        MontresApi("", muet).postMontresRequestConfig(MontreDemandee(MontreDemandee.Plateforme.WEAROS), null).path,
        MontresApi("", muet).postMontresMontreIdRenouvelerRequestConfig(ID, null).path,
        // L'alerte qu'on ouvre se marque lue pendant que sa destination s'affiche ; son échec attend dans la cloche (`ParcoursNotifications`).
        NotificationsApi("", muet).patchNotificationsNotifIdLueRequestConfig(ID, null).path,
        // Les aperçus d'une saisie (`ApercuServi`) : des lectures en POST, redemandées là où la saisie se recompose.
        PerimetresApi("", muet).postPerimetresLibelleRequestConfig(LibellePerimetreEntree(), null).path,
        LecturesApi("", muet).postLecturesApercuRequestConfig(ApercuLectureEntree(), null).path,
        NomsApi("", muet).postNomsAfficheRequestConfig(NomSaisi(), null).path,
    ),
)
