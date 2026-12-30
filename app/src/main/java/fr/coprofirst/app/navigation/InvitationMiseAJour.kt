// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import fr.coprofirst.api.routes.ConfigApi
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BandeauSousLaBarre
import fr.coprofirst.app.commun.LocalHorsLigne
import fr.coprofirst.app.commun.ReglagesAppareil
import fr.coprofirst.app.commun.ReglagesPreferences
import fr.coprofirst.app.commun.versionInstallee
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.time.Duration
import java.time.Instant

/**
 * L'invitation à mettre l'app à jour (#791, coprofirst#4301) : une résidence sert la version minimale de l'app
 * (`version_minimale_coprofirst-android` de GET /config) ; en dessous, un bandeau y invite, avec la fiche du magasin.
 * Une version publiée ne sort de circulation, côté serveur, que si elle lit cette clé.
 *
 * Jamais un blocage : « Plus tard » la tait [REPORT], et l'app reste utilisable. Une clé vide, absente ou illisible ne
 * dit rien. La comparaison se fait ici : la version installée ne quitte pas l'appareil.
 *
 * ⚠️ Divergence déclarée : l'iOS la ferme par une croix (« Fermer ») et la redit au lancement suivant ; ici « Plus tard » la tait
 * [REPORT], le même silence que l'offre des notifications.
 */
class InvitationMiseAJour(
    private val installee: String?,
    val fiche: String,
    private val reglages: ReglagesAppareil,
    private val maintenant: () -> Instant = Instant::now,
) {
    /** Faut-il inviter, pour cette version minimale servie (`vX.Y.Z`) ? */
    fun due(minimale: String?): Boolean {
        val voulue = VersionContrat.lire(minimale?.trim()?.removePrefix("v")) ?: return false
        val ici = VersionContrat.lire(installee) ?: return false
        return ici < voulue && !reportee()
    }

    /** « Plus tard ». */
    fun reporter() = reglages.ecrire(CLE_REPORT, maintenant().toString())

    private fun reportee(): Boolean {
        val le = reglages.lire(CLE_REPORT)?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return false
        return Duration.between(le, maintenant()) <= REPORT
    }

    companion object {
        const val CLE_SERVIE = "version_minimale_coprofirst-android"

        /** Le même silence que l'offre des notifications (`NotificationsPush.REPORT`). */
        val REPORT: Duration = Duration.ofDays(14)
        private const val CLE_REPORT = "reportee"
        private const val FICHE = "https://play.google.com/store/apps/details?id="

        fun de(contexte: Context) =
            InvitationMiseAJour(versionInstallee(contexte), FICHE + contexte.packageName, ReglagesPreferences(contexte, "mise-a-jour"))
    }
}

/** L'invitation de l'app, posée par `ActiviteAccueil` ; absente d'un écran seul, en test. */
val LocalInvitationMiseAJour = staticCompositionLocalOf<InvitationMiseAJour?> { null }

/**
 * Le bandeau, sur chaque page de la résidence. La clé se lit à chaque ouverture, après elle : une résidence rouverte par
 * le mot de passe garde ce que GET /config servait à sa découverte. Un échec ne dit rien ; hors ligne, rien ne se lit.
 */
@Composable
internal fun BandeauMiseAJour(session: SessionOuverte) {
    val invitation = LocalInvitationMiseAJour.current ?: return
    if (LocalHorsLigne.current.consultation != null) return
    // `null` : pas encore lue — une rotation ne la relit pas.
    var minimale by rememberSaveable(session.installation.url) { mutableStateOf<String?>(null) }
    var fermee by rememberSaveable(session.installation.url) { mutableStateOf(false) }
    LaunchedEffect(session) { if (minimale == null) minimale = session.versionMinimale().orEmpty() }
    if (!fermee && invitation.due(minimale)) {
        Invitation(invitation.fiche) {
            invitation.reporter()
            fermee = true
        }
    }
}

private suspend fun SessionOuverte.versionMinimale(): String? = try {
    appeler { b, c -> ConfigApi(b, c).getConfig() }[InvitationMiseAJour.CLE_SERVIE]
} catch (_: ErreurService) {
    null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Invitation(fiche: String, plusTard: () -> Unit) {
    val magasin = LocalUriHandler.current
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
        BandeauSousLaBarre(
            Icons.Outlined.SystemUpdate, stringResource(R.string.mise_a_jour_disponible), detail = null, ReperesMiseAJour.BANDEAU,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        // À la ligne en grande police : deux libellés entiers plutôt qu'une rangée coupée.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = plusTard, Modifier.testTag(ReperesMiseAJour.PLUS_TARD)) { Text(stringResource(R.string.mise_a_jour_plus_tard)) }
            // Sans magasin ni navigateur, rien ne s'ouvre et rien ne tombe.
            TextButton(onClick = { runCatching { magasin.openUri(fiche) } }, Modifier.testTag(ReperesMiseAJour.OUVRIR)) {
                Text(stringResource(R.string.mise_a_jour_ouvrir))
            }
        }
    }
}

/** Les repères de l'invitation à mettre à jour (#536). */
object ReperesMiseAJour {
    const val BANDEAU = "miseAJour.bandeau"
    const val PLUS_TARD = "miseAJour.plusTard"
    const val OUVRIR = "miseAJour.ouvrir"
}
