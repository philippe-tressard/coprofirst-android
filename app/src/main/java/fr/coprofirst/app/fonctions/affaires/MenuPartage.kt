// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.launch

/** Les repères du menu, ceux de l'iOS (`MenuPartage`). */
internal object ReperesPartage {
    const val COPIER = "affaire.partager.copier"
    const val AGENDA = "affaire.agenda"
    const val AUTRES = "affaire.agenda.autres"
    fun enLigne(agenda: AgendaEnLigne) = "affaire.agenda.${agenda.name.lowercase()}"
}

/** Le rendez-vous servi, le temps de sa lecture (iOS : `EtatRendezVous`). */
private sealed interface EtatRendezVous {
    data object Attente : EtatRendezVous
    data class Lu(val rdv: RendezVous) : EtatRendezVous
    data object Echec : EtatRendezVous
}

/**
 * Le menu « Partager » d'une affaire, qui remplace 🔗 : celui du site (`MenuPartage`, maquette
 * H, arbitrage n° 89 de coprofirst#3164) et de l'iOS — « Copier le lien », « Partager… » et,
 * pour une affaire datée à venir que le serveur propose (`agendaOffert`), « Ajouter à mon
 * agenda » (l'agenda de l'appareil, `intentionAgenda`) puis « Autre agenda… » (les pages de
 * saisie servies). Le rendez-vous se lit à l'ouverture du menu, comme le site : « Autre
 * agenda… » a ses pages sans attendre ; « Ajouter » relit s'il manque, et un échec se DIT.
 *
 * ⚠️ Divergence déclarée (définitive, comme l'iOS) : « Envoyer par courriel » du site
 * (l'envoi par la résidence, `/partage`) est ici « Partager… », la feuille de partage
 * d'Android, courriel compris.
 */
@Composable
internal fun MenuPartage(
    ouvert: Boolean,
    fermer: () -> Unit,
    affaire: DetailAffaire,
    lien: String?,
    agenda: Boolean,
    service: ServiceAffaires,
    avis: AvisDuGeste,
) {
    val c = LocalCouleurs.current
    val ressources = LocalResources.current
    val presse = LocalClipboard.current
    val contexte = LocalContext.current
    val ouvrirAgenda = LocalOuvrirAgenda.current
    val portee = rememberCoroutineScope()
    var etat by remember(affaire.id) { mutableStateOf<EtatRendezVous>(EtatRendezVous.Attente) }
    var autres by remember { mutableStateOf(false) }

    suspend fun lire(): RendezVous = service.agenda(affaire.id).also { etat = EtatRendezVous.Lu(it) }

    LaunchedEffect(ouvert, agenda) {
        if (!ouvert) autres = false
        if (ouvert && agenda && etat !is EtatRendezVous.Lu) {
            etat = EtatRendezVous.Attente
            etat = try {
                EtatRendezVous.Lu(service.agenda(affaire.id))
            } catch (_: ErreurService) {
                EtatRendezVous.Echec
            }
        }
    }

    /** Un agenda qui manque à l'appareil se dit ; rien ne plante. */
    fun ouvrir(intention: Intent) = try {
        ouvrirAgenda(contexte, intention)
    } catch (_: ActivityNotFoundException) {
        avis.dire(ressources.getString(R.string.partage_agenda_absent), TonAvis.Erreur)
    }

    DropdownMenu(ouvert, fermer) {
        Text(
            stringResource(if (affaire.estActualite) R.string.partage_titre_actualite else R.string.partage_titre_affaire),
            style = MaterialTheme.typography.labelLarge,
            color = c.textMuted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
        )
        if (lien != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.geste_lien)) },
                leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null, tint = c.primary) },
                onClick = {
                    fermer()
                    portee.launch { presse.setClipEntry(ClipEntry(ClipData.newPlainText(affaire.numero, lien))) }
                    avis.dire(ressources.getString(R.string.geste_lien_copie))
                },
                modifier = Modifier.testTag(ReperesPartage.COPIER),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.geste_partager)) },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null, tint = c.primary) },
                onClick = {
                    fermer()
                    val envoi = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lien)
                    contexte.startActivity(Intent.createChooser(envoi, null))
                },
            )
        }
        if (!agenda) return@DropdownMenu
        if (lien != null) HorizontalDivider(color = c.border)
        // Le rendez-vous se lit au serveur : en consultation hors ligne, l'entrée s'éteint.
        val geste = gesteEnLigne()
        DropdownMenuItem(
            text = {
                Column {
                    Text(stringResource(R.string.partage_agenda))
                    Text(stringResource(R.string.partage_agenda_appareil), style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                }
            },
            leadingIcon = { Icon(Icons.Outlined.EditCalendar, contentDescription = null, tint = if (geste.actif) c.primary else c.textMuted) },
            onClick = {
                fermer()
                portee.launch {
                    val rdv = (etat as? EtatRendezVous.Lu)?.rdv ?: try {
                        lire()
                    } catch (e: ErreurService) {
                        avis.dire(e.phrase(ressources), TonAvis.Erreur)
                        return@launch
                    }
                    ouvrir(intentionAgenda(rdv))
                }
            },
            enabled = geste.actif,
            modifier = geste.modifier.testTag(ReperesPartage.AGENDA),
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.partage_autre_agenda)) },
            leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = c.primary) },
            trailingIcon = { Icon(if (autres) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null) },
            onClick = { autres = !autres },
            modifier = Modifier.testTag(ReperesPartage.AUTRES),
        )
        if (!autres) return@DropdownMenu
        when (val lu = etat) {
            is EtatRendezVous.Lu -> AgendaEnLigne.entries.forEach { a ->
                val page = lu.rdv.enLigne[a] ?: return@forEach
                val enLigne = gesteEnLigne()
                DropdownMenuItem(
                    text = { Text(a.libelle, modifier = Modifier.padding(start = 40.dp)) },
                    onClick = {
                        fermer()
                        ouvrir(Intent(Intent.ACTION_VIEW, page.toUri()))
                    },
                    enabled = enLigne.actif,
                    modifier = enLigne.modifier.testTag(ReperesPartage.enLigne(a)),
                )
            }
            EtatRendezVous.Attente -> DropdownMenuItem(
                text = { Text(stringResource(R.string.partage_preparation), color = c.textMuted, modifier = Modifier.padding(start = 40.dp)) },
                onClick = {}, enabled = false,
            )
            EtatRendezVous.Echec -> DropdownMenuItem(
                text = { Text(stringResource(R.string.partage_en_ligne_indisponible), color = c.textMuted, modifier = Modifier.padding(start = 40.dp)) },
                onClick = {}, enabled = false,
            )
        }
    }
}
