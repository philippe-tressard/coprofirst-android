// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.PastilleMain
import fr.coprofirst.app.commun.PastillePrestataires
import fr.coprofirst.app.commun.PastilleStandBy
import fr.coprofirst.app.commun.PastilleStatut
import fr.coprofirst.app.commun.PastilleSuites
import fr.coprofirst.app.commun.desaturee
import fr.coprofirst.app.commun.mainEnClair
import fr.coprofirst.app.commun.standByEnClair
import fr.coprofirst.app.commun.suitesEnClair
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.lecture.EtiquetteLieu
import fr.coprofirst.app.commun.lecture.Lecture
import fr.coprofirst.app.commun.lecture.PastilleLecture
import fr.coprofirst.app.commun.lecture.enClair
import fr.coprofirst.app.commun.miseenpage.rangeeChoisie
import fr.coprofirst.app.commun.texte.TexteDuSite
import fr.coprofirst.app.session.ErreurService

/**
 * Une carte d'affaire touchable : un toucher l'ouvre, un appui long ouvre ses `gestes`.
 * Une affaire urgente porte un liseré rouge à gauche ; une archivée s'atténue (« allure
 * d'archive » du site), sans perdre le contraste de son texte.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CarteTouchable(
    urgente: Boolean,
    archive: Boolean,
    vocal: String,
    ouvrir: () -> Unit,
    modifier: Modifier = Modifier,
    rayon: Dp = Mise.rayon,
    gestes: (() -> Unit)? = null,
    contenu: @Composable () -> Unit,
) {
    val danger = LocalCouleurs.current.danger
    val libelleGestes = stringResource(R.string.affaires_gestes)
    Box(
        modifier
            .clip(RoundedCornerShape(rayon))
            .combinedClickable(onLongClickLabel = gestes?.let { libelleGestes }, onLongClick = gestes, onClick = ouvrir)
            .desaturee(archive)
            .drawWithCache {
                val largeur = 4.dp.toPx()
                onDrawWithContent {
                    drawContent()
                    if (urgente && !archive) drawRect(danger, size = Size(largeur, size.height))
                }
            }
            .semantics(mergeDescendants = true) { contentDescription = vocal },
    ) { contenu() }
}

/**
 * Une affaire dans la liste ou aux Archives, comme l'iOS (`CarteAffaire`) : date, urgence,
 * épinglée, nombre de suites (`PastilleSuites`), qui a la main (`PastilleMain`), numéro, titre, aperçu sur trois
 * lignes, prestataires qui l'ont en main (l'état, d'une carte qu'on vient de déplacer), qui la lit et lieu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CarteAffaire(affaire: Affaire, archive: Boolean, ouvrir: () -> Unit, modifier: Modifier = Modifier, gestes: (() -> Unit)? = null) {
    val c = LocalCouleurs.current
    val date = FormatsDuSite.relatif(affaire.creeLe)
    val vocal = listOfNotNull(
        if (affaire.urgente) stringResource(R.string.affaires_urgente) else null,
        if (affaire.epingle) OptionAffaire.etatEpingle else null,
        affaire.titre, *(affaire.main?.let { mainEnClair(it) } ?: listOf(affaire.statutLibelle)).toTypedArray(),
        if (archive) stringResource(R.string.affaires_archivee_vocal) else null,
        date, suitesEnClair(affaire.suites), affaire.lieu?.let { enClair(it) }, Lecture.aMontrer(affaire.lecture)?.let { enClair(it) },
        standByEnClair(affaire.standBy),
        TexteDuSite.apercu(affaire.apercu),
    ).joinToString(", ")
    // En fenêtre large, la carte dont la fiche est ouverte à côté se souligne (#69).
    CarteTouchable(affaire.urgente, archive, vocal, ouvrir, modifier.rangeeChoisie(NATURE_AFFAIRE, affaire.id.toString()), gestes = gestes) {
        Carte {
            Column(Modifier.padding(start = if (affaire.urgente && !archive) 4.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // La ligne de la date : la gouttière du site au téléphone — le nombre de suites s'y couche
                    // (coprofirst#3853), et passe dessous plutôt que de pousser le numéro hors de la carte.
                    FlowRow(
                        Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(date, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                        if (affaire.urgente) {
                            Text(
                                stringResource(R.string.affaires_urgente), style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold, color = c.danger,
                            )
                        }
                        // La pastille « 📌 Épinglé » du site (coprofirst#3713, #614).
                        if (affaire.epingle) OptionAffaire.etatEpingle?.let { Marque(Icons.Filled.PushPin, it, c.primary) }
                        PastilleSuites(affaire.suites, c.primary)
                        PastilleMain(affaire.main)
                    }
                    Text(affaire.numero, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.textMuted)
                }
                Text(affaire.titre, style = MaterialTheme.typography.titleMedium, color = c.text)
                Text(
                    TexteDuSite.apercu(affaire.apercu), style = MaterialTheme.typography.bodyMedium, color = c.textMuted,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    if (affaire.main == null) PastilleStatut(affaire.statut, affaire.statutLibelle) else PastillePrestataires(affaire.main)
                    PastilleLecture(affaire.lecture)
                    EtiquetteLieu(affaire.lieu)
                    PastilleStandBy(affaire.standBy)
                }
            }
        }
    }
}

/** Le titre d'un onglet qui n'a pas pu s'afficher, la phrase de l'erreur et « Réessayer ». */
@Composable
internal fun ErreurOnglet(@StringRes titre: Int, erreur: ErreurService, modifier: Modifier = Modifier, reessayer: () -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(titre), style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text)
        MessageErreur(erreur, reessayer = reessayer)
    }
}
