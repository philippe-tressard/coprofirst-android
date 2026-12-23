// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberEnvoi

/** Ce qui se fait des badges depuis la liste des baux : sur l'un d'eux, ou « Auto » sur le bail (`null` le temps d'un envoi). */
class GestesDesBadges internal constructor(val surUnBadge: GestesDeBadge, val affecter: ((Bail) -> Unit)?)

/**
 * Les gestes d'une liste de baux, les mêmes au conseil (Espace CS › Baux, #664, #667) et au bailleur (Gestion locative,
 * #681) : `service` porte les routes de chacun. Un seul envoi à la fois ; l'avis dit ce que le serveur a RENDU, son refus
 * tel quel, et la liste se relit. `envoi` : à l'appelant quand son écran se recharge sous un geste en cours.
 */
@Composable
fun gestesDesBadges(service: ServiceAccesBail, avis: AvisDuGeste, envoi: Envoi = rememberEnvoi(), recharger: () -> Unit): GestesDesBadges {
    val ressources = LocalResources.current
    val lancer: (suspend () -> Unit) -> Unit = { geste ->
        envoi.lancer(echec = { avis.dire(it.phrase(ressources), TonAvis.Erreur) }) { geste() }
    }
    val deplacer: (BadgeDuBail, Int, Int, suspend () -> Int) -> Unit = { badge, fait, rien, geste ->
        lancer {
            if (geste() > 0) avis.dire(ressources.getString(fait, badge.code)) else avis.dire(ressources.getString(rien), TonAvis.Avertissement)
            recharger()
        }
    }
    val affecter: (Bail) -> Unit = { bail ->
        lancer {
            val n = service.affecterRecommandes(bail.id)
            if (n == 0) {
                avis.dire(ressources.getString(R.string.bauxcs_auto_aucun), TonAvis.Info)
            } else {
                avis.dire(ressources.getQuantityString(R.plurals.bauxcs_auto_affectes, n, n))
                recharger()
            }
        }
    }
    val surUnBadge = GestesDeBadge(
        actif = !envoi.enCours,
        remettre = { bail, badge ->
            deplacer(badge, R.string.bauxcs_badge_remis, R.string.monlot_aucun_acces_remis) { service.remettre(bail.id, listOf(badge)) }
        },
        rendre = { bail, badge ->
            deplacer(badge, R.string.bauxcs_badge_rendu, R.string.bauxcs_rien_a_recuperer) { service.reprendre(bail.id, listOf(badge)) }
        },
    )
    return GestesDesBadges(surUnBadge, affecter.takeUnless { envoi.enCours })
}

/**
 * « 🔑 Accès », sur tout bail en cours : qui n'en décide pas lit ses badges. « 🪄 Auto », là seulement où il en décide. Rien
 * d'une installation qui ne sert pas ces gestes. La rangée est à l'appelant.
 */
@Composable
fun BoutonsDesBadges(bail: Bail, service: ServiceAccesBail, affecter: ((Bail) -> Unit)?, ouvrir: (Bail) -> Unit) {
    if (!bail.enCours || !service.badgesServis) return
    TextButton(onClick = { ouvrir(bail) }, modifier = Modifier.testTag(ReperesMonLot.accesDuBail(bail.id))) {
        Text(stringResource(R.string.bauxcs_acces))
    }
    if (!service.decide(bail)) return
    val geste = gesteEnLigne(affecter != null)
    TextButton(
        onClick = { affecter?.invoke(bail) }, enabled = geste.actif,
        modifier = geste.modifier.testTag(ReperesMonLot.accesAuto(bail.id)),
    ) { Text(stringResource(R.string.bauxcs_auto)) }
}
