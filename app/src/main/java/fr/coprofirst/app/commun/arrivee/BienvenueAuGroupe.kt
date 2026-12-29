// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.AccueilArrivantResultat
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.LigneACocher
import fr.coprofirst.app.commun.TonAvis

/**
 * Le message de bienvenue part aussi au groupe WhatsApp (`BienvenueAuGroupe.svelte`, coprofirst#4342, #795) : la case des
 * gestes où le conseil accueille un arrivant, la validation d'un compte et les Baux. `dAvance` : elle s'ouvre cochée, et
 * le conseil confirme en validant ou la décoche ; l'aide dit alors ce que le groupe lit. Une installation sous
 * `VersionContrat.BIENVENUE_AU_GROUPE` ne le sert pas ainsi : rien n'y change.
 *
 * ⚠️ Divergence déclarée (d'étape, coprofirst-ios#892) : l'iOS ne la porte pas encore.
 */
@Composable
fun BienvenueAuGroupe(cochee: Boolean, dAvance: Boolean, repere: String, changer: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LigneACocher(stringResource(R.string.arrivee_partager_au_groupe), cochee, Modifier.testTag(repere), changer)
        listOfNotNull(R.string.arrivee_partager_au_groupe_aide, R.string.arrivee_bienvenue_au_groupe.takeIf { dAvance }).forEach {
            Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted)
        }
    }
}

/**
 * Ce qu'il est advenu du message au groupe (`annonceDuGroupe` du site) : la case cochée n'est pas l'envoi. Il part après
 * la réponse du serveur, d'où « part vers », jamais « envoyé ».
 */
enum class IssueDuGroupe(val phrase: Int, val ton: TonAvis) {
    Programme(R.string.arrivee_groupe_programme, TonAvis.Succes),
    DejaEnvoye(R.string.arrivee_groupe_deja_envoye, TonAvis.Info),
    DiffusionEteinte(R.string.arrivee_groupe_eteint, TonAvis.Info),
    SansAnnonce(R.string.arrivee_groupe_sans_annonce, TonAvis.Info),
    ;

    companion object {
        /** `null`, rien à dire : pas demandé, non servi par une installation plus ancienne, ou une issue que l'app ne connaît pas. */
        fun de(servie: AccueilArrivantResultat.Groupe?): IssueDuGroupe? = when (servie) {
            AccueilArrivantResultat.Groupe.PROGRAMME -> Programme
            AccueilArrivantResultat.Groupe.DEJA_ENVOYE -> DejaEnvoye
            AccueilArrivantResultat.Groupe.DIFFUSION_ETEINTE -> DiffusionEteinte
            AccueilArrivantResultat.Groupe.SANS_ANNONCE -> SansAnnonce
            AccueilArrivantResultat.Groupe.NON_DEMANDE, AccueilArrivantResultat.Groupe.UNKNOWN_DEFAULT_OPEN_API, null -> null
        }
    }
}
