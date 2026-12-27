// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.TracesDuSite
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.fil.Chronologie
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.TexteDuSite
import fr.coprofirst.app.commun.texte.TexteRiche
import kotlinx.coroutines.launch
import java.time.Instant

/** Ce qu'une ligne sait faire ; `null` quand le geste n'est pas offert. */
class GestesLigne(
    val marquerLue: (() -> Unit)?,
    val supprimer: (() -> Unit)?,
    /** Marque lu, et ouvre ce dont parle l'alerte — ou déplie son texte. */
    val toucher: () -> Unit,
    /** L'appui long : le texte entier, puis trois lignes. */
    val deplier: () -> Unit,
)

/**
 * Une alerte dans la liste : hors édition, un toucher la marque lue et ouvre ce dont elle parle
 * (`ouvre`), un balayage vers la droite la marque lue, vers la gauche il demande la suppression —
 * et le lecteur d'écran trouve les deux en actions. L'appui long montre le texte entier
 * (`depliee`). En édition, un toucher choisit.
 */
@Composable
fun LigneNotification(
    notification: NotificationRecue,
    maintenant: Instant,
    gestes: GestesLigne?,
    ouvre: Boolean,
    depliee: Boolean,
    choisie: Boolean?,
    choisir: () -> Unit,
) {
    val marquer = stringResource(R.string.notifications_marquer_lu)
    val supprimer = stringResource(R.string.notifications_supprimer)
    if (gestes == null) {
        CarteNotification(notification, maintenant, choisie, toucher = choisir)
        return
    }
    val etat = rememberSwipeToDismissBoxState()
    val portee = rememberCoroutineScope()
    SwipeToDismissBox(
        state = etat,
        enableDismissFromStartToEnd = gestes.marquerLue != null,
        enableDismissFromEndToStart = gestes.supprimer != null,
        onDismiss = { sens ->
            when (sens) {
                SwipeToDismissBoxValue.StartToEnd -> gestes.marquerLue?.invoke()
                SwipeToDismissBoxValue.EndToStart -> gestes.supprimer?.invoke()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            // La carte revient en place : la ligne part (ou non) avec la liste, pas avec le geste.
            portee.launch { etat.reset() }
        },
        backgroundContent = { FondDuBalayage(etat.dismissDirection) },
        modifier = Modifier.semantics {
            customActions = listOfNotNull(
                gestes.marquerLue?.let { f -> CustomAccessibilityAction(marquer) { f(); true } },
                gestes.supprimer?.let { f -> CustomAccessibilityAction(supprimer) { f(); true } },
            )
        },
    ) {
        CarteNotification(notification, maintenant, null, ouvre, depliee, gestes.deplier, gestes.toucher)
    }
}

/** Sous la carte balayée : ce que le geste va faire, dans sa couleur. */
@Composable
private fun FondDuBalayage(sens: SwipeToDismissBoxValue) {
    val couleurs = LocalCouleurs.current
    val fond = when (sens) {
        SwipeToDismissBoxValue.StartToEnd ->
            FondGeste(couleurs.primaryPlein, Icons.Outlined.Drafts, R.string.notifications_marquer_lu, Alignment.CenterStart)
        SwipeToDismissBoxValue.EndToStart ->
            FondGeste(couleurs.dangerPlein, Icons.Outlined.Delete, R.string.notifications_supprimer, Alignment.CenterEnd)
        SwipeToDismissBoxValue.Settled -> return
    }
    Box(
        Modifier.fillMaxSize().background(fond.couleur, RoundedCornerShape(Mise.rayon)).padding(horizontal = Mise.marge),
        contentAlignment = fond.alignement,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(fond.icone, contentDescription = null, tint = couleurs.surPlein)
            Text(stringResource(fond.libelle), color = couleurs.surPlein, fontWeight = FontWeight.SemiBold)
        }
    }
}

private class FondGeste(val couleur: Color, val icone: ImageVector, @param:StringRes val libelle: Int, val alignement: Alignment)

/**
 * La carte d'une alerte, dans l'ordre décidé le 25/12/2026 (#701, comme l'iOS) : le point des non
 * lues, l'icône de son type, le titre et l'heure, ses pastilles, puis trois lignes de texte au plus ;
 * un chevron quand un toucher ouvre un écran. `toucher` nul : rien ne la touche. L'icône est celle que coprofirst publie pour le type
 * (`TypesNotification`, #250) — un type inconnu prend le défaut — et son libellé se lit au
 * lecteur d'écran, avec la carte.
 */
@Composable
fun CarteNotification(
    notification: NotificationRecue,
    maintenant: Instant,
    choisie: Boolean?,
    ouvre: Boolean = false,
    depliee: Boolean = false,
    deplier: (() -> Unit)? = null,
    toucher: (() -> Unit)?,
) {
    val couleurs = LocalCouleurs.current
    val nonLue = stringResource(R.string.notifications_non_lue)
    val texte = stringResource(if (depliee) R.string.notifications_replier else R.string.notifications_deplier)
    val action = when (choisie) {
        null -> when {
            ouvre -> stringResource(R.string.notifications_ouvrir)
            notification.lue -> texte
            else -> stringResource(R.string.notifications_marquer_lu)
        }
        true -> stringResource(R.string.notifications_deselectionner)
        false -> stringResource(R.string.notifications_selectionner)
    }
    val gestes = if (toucher == null) Modifier else Modifier.clip(RoundedCornerShape(Mise.rayon)).combinedClickable(
        onClickLabel = action, role = Role.Button, onLongClickLabel = deplier?.let { texte }, onLongClick = deplier, onClick = toucher,
    )
    Carte(
        modifier = gestes
            .testTag(ReperesNotifications.ligne(notification.id))
            .semantics(mergeDescendants = true) { if (!notification.lue) stateDescription = nonLue },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.alpha(if (notification.lue) 0.7f else 1f)) {
            if (choisie != null) {
                Checkbox(checked = choisie, onCheckedChange = null)
            } else {
                Box(
                    Modifier.padding(top = 7.dp).size(9.dp)
                        .background(if (notification.lue) Color.Transparent else couleurs.primary, CircleShape),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val type = TypesNotification.de(notification.type)
                    TracesDuSite.icone(type.pictogramme)?.let { icone ->
                        Icon(
                            icone, contentDescription = type.libelle, tint = couleurs.textMuted,
                            modifier = Modifier.size(18.dp).testTag(ReperesNotifications.type(notification.id)),
                        )
                    }
                    Text(
                        notification.titre,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (notification.lue) FontWeight.Normal else FontWeight.SemiBold,
                        color = couleurs.text,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        dateDeLigne(notification.creeLe, maintenant),
                        style = MaterialTheme.typography.labelSmall,
                        color = couleurs.textMuted,
                    )
                }
                PastillesDeLAlerte(notification)
                TexteDeLAlerte(notification.corps, depliee)
            }
            if (ouvre && choisie == null) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = couleurs.textMuted,
                    modifier = Modifier.align(Alignment.CenterVertically).testTag(ReperesNotifications.ouvre(notification.id)),
                )
            }
        }
    }
}

/**
 * Les pastilles servies d'une alerte (contrat 4.17.0, #701), à la ligne quand elles ne tiennent pas. « Urgent »
 * s'ajoute à une alerte urgente dont aucune n'est rouge : une alerte sans dossier, ou une installation plus
 * ancienne, n'en sert pas — et rien ne le dit deux fois. La teinte se lit, jamais le texte.
 */
@Composable
private fun PastillesDeLAlerte(notification: NotificationRecue) {
    val urgent = notification.urgente && notification.pastilles.none { it.teinte == TEINTE_URGENTE }
    if (!urgent && notification.pastilles.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (urgent) PastilleTeinte(stringResource(R.string.notifications_urgent), TEINTE_URGENTE, compacte = true)
        notification.pastilles.forEach { PastilleTeinte(it.texte, it.teinte, compacte = true) }
    }
}

/** La classe du badge « Urgent » du site. */
private const val TEINTE_URGENTE = "badge-red"

/** Le texte d'une alerte : son aperçu sur trois lignes, ou le texte riche entier. */
@Composable
private fun TexteDeLAlerte(corps: String, entier: Boolean) {
    val style = MaterialTheme.typography.bodyMedium
    val couleur = LocalCouleurs.current.textMuted
    if (entier) {
        TexteRiche(corps, style = style, couleur = couleur)
    } else {
        Text(TexteDuSite.apercu(corps), style = style, color = couleur, maxLines = LIGNES_DU_TEXTE, overflow = TextOverflow.Ellipsis)
    }
}

/** Les lignes de texte d'une alerte fermée, comme l'iOS. */
private const val LIGNES_DU_TEXTE = 3

/** Aujourd'hui et hier, l'heure seule : la section dit le jour ; avant, la date courte — comme le site. */
fun dateDeLigne(creeLe: Instant, maintenant: Instant): String =
    if (veilleDe(creeLe, maintenant) == Chronologie.Veille.Avant) FormatsDuSite.dateCourte(creeLe) else FormatsDuSite.heure(creeLe)
