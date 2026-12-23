// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.AccesDuBailOut
import fr.coprofirst.api.modeles.AccesOut
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.acces.LibellesAcces
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat

/** Ce qu'il faut d'un badge pour dire s'il revient avec un bail. */
interface BadgeDUnLot {
    val chezLocataire: Boolean

    /** Le bail qui l'a remis ; `null` chez le locataire : l'import, ou sa déclaration. */
    val bailId: Int?
    val lotId: Int?

    /** Cette installation reprend aussi un badge qu'aucun bail n'a remis (`VersionContrat.BADGES_SOUS_BAIL`). */
    val repriseSansBail: Boolean

    /**
     * `seRend` d'`acces-bail.ts` : en main du locataire par CE bail, ou chez le locataire de SON lot sans qu'un bail l'ait
     * remis (coprofirst#3955) — ce que « Tout récupérer » reprend, même perdu ou inactif.
     */
    fun seRend(bail: Bail): Boolean =
        chezLocataire && if (bailId == null) repriseSansBail && lotId == bail.lotId else bailId == bail.id
}

/** Un badge ou une télécommande du lot d'un bail (`AccesOut`), et ce que le serveur dit de sa remise à CE bail. */
data class BadgeDuBail(
    val id: Int,
    val type: String,
    val code: String,
    val statut: String,
    val lotLibelle: String?,
    override val chezLocataire: Boolean,
    override val bailId: Int?,
    /** `eligible_transfert` : il peut partir avec ce bail ; sinon `motif` dit pourquoi, dans les mots du serveur. */
    val eligible: Boolean,
    val recommande: Boolean,
    val motif: String?,
    override val lotId: Int? = null,
    override val repriseSansBail: Boolean = false,
) : BadgeDUnLot {
    /** Un badge et une télécommande peuvent porter le même numéro : la famille les distingue. */
    val cle: String get() = "$type.$id"

    /** `seRemet` d'`acces-bail.ts` : admis par le serveur, et pas déjà confié par ce bail. */
    fun seRemet(bail: Bail): Boolean = eligible && !(chezLocataire && bailId == bail.id)

    /** `isSelectable` de `ModaleAccesBail.svelte` : admis par le serveur, et pas en main d'un autre bail. */
    fun choisissable(bail: Bail): Boolean = eligible && (!chezLocataire || seRend(bail))
}

fun AccesOut.duBail(repriseSansBail: Boolean) = BadgeDuBail(
    id = id, type = type, code = code, statut = statut.value, lotLibelle = lotLabel,
    chezLocataire = chezLocataire, bailId = bailId, eligible = eligibleTransfert == true, recommande = recommande == true,
    motif = motifNonEligible?.takeIf { it.isNotBlank() }, lotId = lotId, repriseSansBail = repriseSansBail,
)

/** Les badges de tous les baux en cours, lus en UNE fois (coprofirst#3955, #667) : « je n'ai pas pu lire » n'est jamais « aucun badge ». */
sealed interface BadgesDesBaux {
    /** Une installation plus ancienne : rien sous les baux. */
    data object NonServis : BadgesDesBaux
    data object Illisibles : BadgesDesBaux
    data class Lus(val parBail: Map<Int, List<BadgeDuBail>>) : BadgesDesBaux
}

/** `lire` : la route du bailleur, ou celle du conseil. Leur échec ne ferme pas la liste des baux. */
suspend fun SessionOuverte.badgesDesBaux(lire: BailleurApi.() -> List<AccesDuBailOut>): BadgesDesBaux {
    if (!installation.sert(VersionContrat.BADGES_SOUS_BAIL)) return BadgesDesBaux.NonServis
    return try {
        val lus = appeler { b, c -> BailleurApi(b, c).lire() }
        BadgesDesBaux.Lus(lus.associate { lu -> lu.bailId to lu.acces.map { it.duBail(repriseSansBail = true) } })
    } catch (_: ErreurService) {
        BadgesDesBaux.Illisibles
    }
}

/** Déplacer un badge depuis la liste ; `actif` manque le temps d'un envoi. */
class GestesDeBadge(val actif: Boolean, val remettre: (Bail, BadgeDuBail) -> Unit, val rendre: (Bail, BadgeDuBail) -> Unit)

/**
 * « Vigik et télécommandes », sous un bail en cours (`BadgesDuBail.svelte`, coprofirst#3955, #667) : où est chaque badge de
 * son lot et, à qui en décide (`gestes`), le geste qui le déplace. La lecture est celle de l'écran, faite une fois pour tous ;
 * `vide` : ce que dit un lot sans badge.
 *
 * Divergence déclarée (d'étape, coprofirst-ios#756) : l'iOS ne montre pas encore les badges sous les baux, ni une date
 * d'entrée « non renseignée ».
 */
@Composable
fun BadgesDuBail(bail: Bail, lecture: BadgesDesBaux, gestes: GestesDeBadge?, vide: Int = R.string.bauxcs_aucun_badge) {
    if (!bail.enCours) return
    val couleurs = LocalCouleurs.current
    val siens = when (lecture) {
        BadgesDesBaux.NonServis -> return
        BadgesDesBaux.Illisibles -> {
            Text(stringResource(R.string.monlot_badges_illisibles), style = MaterialTheme.typography.bodyMedium, color = couleurs.warningTexte)
            return
        }
        is BadgesDesBaux.Lus -> lecture.parBail[bail.id] ?: return
    }
    Column(Modifier.testTag(ReperesMonLot.badgesDuBail(bail.id)), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.monlot_vigik_et_telecommandes),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = couleurs.text,
        )
        if (siens.isEmpty()) {
            Text(stringResource(vide), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
        }
        siens.forEach { badge ->
            HorizontalDivider(color = couleurs.border)
            LigneBadge(badge)
            if (gestes != null) GestesDuBadge(bail, badge, gestes)
        }
    }
}

/** Un badge, lu d'un bloc : sa famille, son code, où il est, et ce qui l'empêche de partir. */
@Composable
private fun LigneBadge(badge: BadgeDuBail) {
    val couleurs = LocalCouleurs.current
    FlowRow(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(LibellesAcces.typeAcces(badge.type), style = MaterialTheme.typography.bodyMedium, color = couleurs.text)
        Text(badge.code, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, color = couleurs.text)
        PastilleDuPorteur(badge)
        if (badge.statut != DonneesAcces.STATUT_ACTIF) {
            PastilleTeinte(LibellesAcces.statutAcces(badge.statut), compacte = true)
        } else {
            badge.motif?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = couleurs.textMuted) }
        }
    }
}

/** Chez le locataire, ou chez le bailleur : la même pastille ici et dans la feuille des accès. */
@Composable
fun PastilleDuPorteur(badge: BadgeDuBail) = PastilleTeinte(
    stringResource(if (badge.chezLocataire) R.string.bauxcs_chez_locataire else R.string.bauxcs_chez_bailleur),
    if (badge.chezLocataire) "badge-yellow" else "badge-blue",
    compacte = true,
)

/** Remettre, ou rendre : ce que le serveur admettrait pour ce bail, rien d'autre. */
@Composable
private fun GestesDuBadge(bail: Bail, badge: BadgeDuBail, gestes: GestesDeBadge) {
    val offerts = listOf(true to badge.seRemet(bail), false to badge.seRend(bail)).filter { it.second }
    if (offerts.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        offerts.forEach { (remise, _) -> GesteDeBadge(bail, badge, remise, gestes) }
    }
}

/** Un geste : le lecteur d'écran entend le code, que l'œil lit au-dessus. */
@Composable
private fun GesteDeBadge(bail: Bail, badge: BadgeDuBail, remise: Boolean, gestes: GestesDeBadge) {
    val geste = gesteEnLigne(gestes.actif)
    val annonce = stringResource(if (remise) R.string.monlot_remettre_le_badge else R.string.monlot_rendre_le_badge, badge.code)
    TextButton(
        onClick = { (if (remise) gestes.remettre else gestes.rendre)(bail, badge) },
        enabled = geste.actif,
        modifier = geste.modifier.testTag(if (remise) ReperesMonLot.remettreBadge(bail.id, badge.cle) else ReperesMonLot.rendreBadge(bail.id, badge.cle)),
    ) {
        Text(stringResource(if (remise) R.string.monlot_remettre_au_locataire else R.string.monlot_rendre_au_bailleur), Modifier.semantics { contentDescription = annonce })
    }
}
