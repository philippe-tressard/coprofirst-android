// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonPleinDestructif
import fr.coprofirst.app.commun.cliquable
import fr.coprofirst.app.navigation.ActionsDeBarre
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.CompteurNonLues
import fr.coprofirst.app.navigation.SousTitreDeBarre

/**
 * Dans la barre du haut, comme le `toolbar` de l'iOS : « Tout marquer lu » dès qu'une
 * alerte attend, ou, en édition, « Tout sélectionner » ; « Modifier » / « OK » dès que la
 * liste a une alerte. Sous le titre, « 12 non lues » dès qu'une alerte attend (le
 * `navigationSubtitle` de l'iOS, `SousTitreDeBarre`).
 *
 * ⚠️ Divergence déclarée : la barre d'Android n'a qu'un emplacement, à droite, et deux
 * libellés y effaceraient le titre sur un téléphone étroit — « Tout marquer lu » et « Tout
 * sélectionner » y sont des icônes, leur libellé dit au lecteur d'écran (avec le nombre
 * de non lues, comme l'indice VoiceOver de l'iOS).
 */
@Composable
fun ActionsNotifications(
    barre: BarreDuHaut,
    etat: EtatNotifications,
    enEdition: Boolean,
    toutesChoisies: Boolean,
    toutMarquerLu: () -> Unit,
    toutChoisir: (toutes: Boolean) -> Unit,
    basculer: () -> Unit,
) {
    val nonLues = CompteurNonLues.phrase(etat.nonLues)
    SousTitreDeBarre(barre, nonLues.takeIf { etat.nonLues > 0 })
    val marquer = stringResource(R.string.notifications_tout_marquer_lu)
    val choisir = stringResource(if (toutesChoisies) R.string.notifications_tout_deselectionner else R.string.notifications_tout_selectionner)
    val bascule = stringResource(if (enEdition) R.string.notifications_terminer else R.string.notifications_modifier)
    ActionsDeBarre(barre) {
        if (enEdition) {
            IconButton(onClick = { toutChoisir(toutesChoisies) }, modifier = Modifier.testTag(ReperesNotifications.TOUT_SELECTIONNER)) {
                Icon(if (toutesChoisies) Icons.Filled.Deselect else Icons.Filled.SelectAll, contentDescription = choisir)
            }
        } else if (etat.nonLues > 0) {
            IconButton(
                onClick = toutMarquerLu,
                modifier = Modifier.testTag(ReperesNotifications.TOUT_MARQUER_LU).semantics { stateDescription = nonLues },
            ) {
                Icon(Icons.Filled.DoneAll, contentDescription = marquer)
            }
        }
        if (etat.liste.isNotEmpty()) {
            TextButton(onClick = basculer, modifier = Modifier.testTag(ReperesNotifications.MODIFIER)) {
                Text(bascule, fontWeight = if (enEdition) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

/**
 * « Supprimer les lues », le geste direct du site : toutes les lues du compte, après
 * confirmation. En tête de la liste — il défile avec elle, et un geste définitif ne se pose
 * pas sous le pouce. Discret comme le bouton du site (`btn-outline`) : la surface d'une
 * carte, le rouge dans le texte. Pendant une sélection, il attend.
 */
@Composable
fun GesteSurLesLues(actif: Boolean, demander: () -> Unit) {
    val couleurs = LocalCouleurs.current
    val forme = RoundedCornerShape(Mise.rayon)
    val libelle = stringResource(R.string.notifications_supprimer_lues)
    Row(
        modifier = Modifier
            .testTag(ReperesNotifications.SUPPRIMER_LUES)
            .heightIn(min = Mise.cible)
            .clip(forme)
            .background(couleurs.surface)
            .border(1.dp, couleurs.border, forme)
            .then(if (actif) Modifier.cliquable(libelle, demander) else Modifier.alpha(0.45f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.Delete, contentDescription = null, tint = couleurs.danger, modifier = Modifier.size(20.dp))
        Text(libelle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = couleurs.danger)
    }
}

/**
 * En édition : supprimer la sélection, au bas de l'écran, au-dessus de la barre de la
 * résidence — un bouton plein rouge calé à droite, comme l'iOS ; il attend une sélection.
 */
@Composable
fun BarreDeSuppression(nombre: Int, demander: () -> Unit) {
    val couleurs = LocalCouleurs.current
    HorizontalDivider(color = couleurs.border)
    Row(
        Modifier.fillMaxWidth().background(couleurs.surface).padding(horizontal = Mise.marge, vertical = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        BoutonPleinDestructif(
            TextesNotifications.supprimerSelection(nombre),
            Modifier.testTag(ReperesNotifications.SUPPRIMER_SELECTION),
            actif = nombre > 0,
            icone = Icons.Outlined.Delete,
            onClick = demander,
        )
    }
}

/** UNE confirmation pour les trois suppressions (une, la sélection, les lues) : elle dit ce qui part. */
@Composable
fun ConfirmationSuppression(demande: SuppressionDemandee, annuler: () -> Unit, confirmer: () -> Unit) {
    val couleurs = LocalCouleurs.current
    AlertDialog(
        onDismissRequest = annuler,
        title = { Text(stringResource(R.string.notifications_confirmer_titre)) },
        text = { Text(TextesNotifications.message(demande)) },
        confirmButton = {
            TextButton(
                onClick = confirmer,
                colors = ButtonDefaults.textButtonColors(contentColor = couleurs.danger),
                modifier = Modifier.testTag(ReperesNotifications.CONFIRMER_SUPPRESSION),
            ) { Text(TextesNotifications.libelle(demande), fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = annuler) { Text(stringResource(R.string.notifications_annuler)) }
        },
    )
}

/** Les repères de la cloche — les identifiants d'accessibilité de l'iOS, lus par le code et les tests (#536). */
object ReperesNotifications {
    const val ECHEC = "notifications.echec"
    const val CONFIRMER_SUPPRESSION = "notifications.confirmerSuppression"
    const val MODIFIER = "notifications.modifier"
    const val SUPPRIMER_LUES = "notifications.supprimerLues"
    const val SUPPRIMER_SELECTION = "notifications.supprimerSelection"
    const val TOUT_MARQUER_LU = "notifications.toutMarquerLu"
    const val TOUT_SELECTIONNER = "notifications.toutSelectionner"
    fun ligne(id: Int) = "notification.$id"
    fun type(id: Int) = "notification.$id.type"
}
