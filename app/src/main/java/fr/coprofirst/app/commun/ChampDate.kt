// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.formats.FormatsDuSite
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Une date : son libellé, puis le jour (`vide` sans date) qui s'ouvre dans le calendrier. `minimum`
 * et `maximum` : le premier et le dernier jour permis.
 * `effacer`, à une date facultative : « Effacer » la retire, tant qu'il y en a une. Le jour passe sous
 * son libellé quand la place manque : au plus grand texte, un mot du libellé se coupait (#797) ; `IntrinsicSize.Max` : le jour demande sa ligne
 * entière, « non renseignée » passe dessous plutôt que de se plier à côté.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChampDate(
    libelle: String,
    date: LocalDate?,
    repere: String,
    minimum: LocalDate? = null,
    maximum: LocalDate? = null,
    vide: Int = R.string.date_aucune,
    effacer: (() -> Unit)? = null,
    choisir: (LocalDate) -> Unit,
) {
    var calendrier by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(libelle, color = LocalCouleurs.current.text)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { calendrier = true }, modifier = Modifier.width(IntrinsicSize.Max).testTag(repere)) {
                Text(date?.let { FormatsDuSite.dateCourte(it.toString()) } ?: stringResource(vide))
            }
            if (effacer != null && date != null) {
                TextButton(onClick = effacer, modifier = Modifier.testTag("$repere.effacer")) { Text(stringResource(R.string.effacer)) }
            }
        }
    }
    if (calendrier) CalendrierDeSaisie(date, minimum, maximum, choisir) { calendrier = false }
}

/**
 * Le calendrier d'une date saisie. Il compte en minuit UTC : un jour s'y lit et s'y écrit à minuit UTC.
 * Sans date, il s'ouvre sur `minimum`, sinon sur aujourd'hui.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendrierDeSaisie(date: LocalDate?, minimum: LocalDate?, maximum: LocalDate?, choisir: (LocalDate) -> Unit, fermer: () -> Unit) {
    fun millis(jour: LocalDate) = jour.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val permis = (minimum?.let(::millis) ?: Long.MIN_VALUE)..(maximum?.let(::millis) ?: Long.MAX_VALUE)
    val etat = rememberDatePickerState(
        initialSelectedDateMillis = millis(date ?: minimum ?: LocalDate.now(FormatsDuSite.PARIS)),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in permis
        },
    )
    DatePickerDialog(
        onDismissRequest = fermer,
        confirmButton = {
            TextButton(onClick = {
                etat.selectedDateMillis?.let { choisir(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                fermer()
            }) { Text(stringResource(R.string.feuille_ok)) }
        },
        dismissButton = { TextButton(onClick = fermer) { Text(stringResource(R.string.annuler)) } },
    ) { DatePicker(etat) }
}
