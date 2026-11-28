// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.runtime.staticCompositionLocalOf
import fr.coprofirst.api.modeles.AgendaServi
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant

/**
 * Les agendas en ligne de « Autre agenda… », dans l'ordre du site (`AGENDAS` de
 * `agendas.ts`, coprofirst#3164) et de l'iOS (`AgendaEnLigne`) — sans « Fichier .ics » :
 * l'agenda de l'appareil reçoit déjà l'évènement. Leur page se lit dans le rendez-vous servi.
 */
enum class AgendaEnLigne(val libelle: String) {
    Google("Google Agenda"),
    Outlook("Outlook.com"),
    Microsoft365("Outlook — Microsoft 365"),
    Yahoo("Yahoo Agenda"),
}

/**
 * Le rendez-vous d'une affaire datée, tel que le SERVEUR le compose (`GET /tickets/{id}/agenda`,
 * coprofirst#3164, #412) : titre, dates en UTC, lieu, description — vide pour une affaire
 * réservée au conseil —, lien de l'affaire, et la page de saisie préremplie de chaque agenda
 * en ligne. Rien n'y est recalculé : l'app le remet à l'agenda.
 */
data class RendezVous(
    val titre: String,
    val debut: Instant,
    val fin: Instant,
    val lieu: String,
    val description: String,
    val lien: String,
    val enLigne: Map<AgendaEnLigne, String> = emptyMap(),
) {
    /**
     * Les notes de l'évènement : la description, une ligne vide, puis le lien — la forme du
     * fichier `.ics` du serveur. L'insertion d'Android n'a pas de champ d'adresse : le lien
     * vit dans les notes. Le lien seul quand la description est vide (réservée au conseil).
     */
    val notes: String get() = if (description.isEmpty()) lien else "$description\n\n$lien"

    companion object {
        fun depuis(a: AgendaServi) = RendezVous(
            a.titre, a.debut.toInstant(), a.fin.toInstant(), a.lieu, a.description, a.lien,
            // Une page qui ne serait pas en HTTPS ne s'ouvre pas : elle porte le texte de l'affaire.
            mapOf(
                AgendaEnLigne.Google to a.liens.google, AgendaEnLigne.Outlook to a.liens.outlook,
                AgendaEnLigne.Microsoft365 to a.liens.microsoft365, AgendaEnLigne.Yahoo to a.liens.yahoo,
            ).filterValues { it.startsWith("https://") },
        )
    }
}

/**
 * L'agenda de l'appareil, par l'Intent d'insertion du calendrier (`CalendarContract`) :
 * l'app d'agenda montre l'évènement prérempli, la personne l'enregistre. Aucune permission
 * du calendrier : l'app n'écrit rien elle-même (comme la feuille d'EventKitUI de l'iOS).
 */
fun intentionAgenda(rdv: RendezVous): Intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
    .putExtra(CalendarContract.Events.TITLE, rdv.titre)
    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, rdv.debut.toEpochMilli())
    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, rdv.fin.toEpochMilli())
    .putExtra(CalendarContract.Events.DESCRIPTION, rdv.notes)
    .apply { if (rdv.lieu.isNotEmpty()) putExtra(CalendarContract.Events.EVENT_LOCATION, rdv.lieu) }

/** Qui ouvre un agenda (celui de l'appareil, ou une page en ligne) : le système ; un test y capture l'Intent (#412). */
internal val LocalOuvrirAgenda = staticCompositionLocalOf<(Context, Intent) -> Unit> {
    { contexte, intention -> contexte.startActivity(intention) }
}

/**
 * « Ajouter à mon agenda » : SERVI (`agenda_propose` — datée, ni close ni annulée, pas finie),
 * à l'installation qui sert le contrat 2.15.0 (`VersionContrat.AGENDA`), comme l'iOS
 * (`MenuPartage.agendaOffert`) ; jamais recalculé ici. Une installation plus ancienne ne sert
 * pas le champ : lu à son défaut, rien ne s'offre.
 */
internal fun agendaOffert(affaire: DetailAffaire, contrat: VersionContrat?): Boolean =
    affaire.agendaPropose && contrat != null && contrat >= VersionContrat.AGENDA
