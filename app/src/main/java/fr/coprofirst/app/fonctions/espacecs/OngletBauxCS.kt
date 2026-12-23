// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.fonctions.monlot.BadgeDuBail
import fr.coprofirst.app.fonctions.monlot.BadgesDesBaux
import fr.coprofirst.app.fonctions.monlot.BadgesDuBail
import fr.coprofirst.app.fonctions.monlot.Bail
import fr.coprofirst.app.fonctions.monlot.GestesDeBadge
import fr.coprofirst.app.fonctions.monlot.ListeDeBaux
import fr.coprofirst.app.fonctions.monlot.LotDuCompte
import fr.coprofirst.app.fonctions.monlot.NoteDeBaux
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Espace CS › Baux (onglet `baux`, `OngletBauxConseil.svelte`, coprofirst#3918, #656) : tous les baux de la
 * résidence, une carte par personne, et les gestes du conseil sur les arrivants (#636) — « Nouveau locataire », puis
 * corriger ou terminer un bail sans bailleur, les badges du lot de chaque bail (contrat 3.36.0, #664), sous chacun depuis le
 * contrat 3.39.0 (#667), le message de bienvenue d'une personne, une fois (contrat 3.38.0, #670), et ce qui s'est fait sur
 * chaque bail, supprimé compris (contrat 4.5.0, #676). Nés dans
 * « Mes lots & accès », l'écran de chacun pour SES lots ; la liste est la même (`ListeDeBaux`), les lots qui nomment un
 * bail sont ceux de la résidence.
 *
 * Une installation qui ne sert pas les arrivants (contrat 3.19.0) garde la lecture de tous les baux, sans geste.
 */
@Composable
fun OngletBauxCS(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceBauxCSApi(contexte.session) }
    OngletBauxCS(service, contexte.avis, contexte.actualisation)
}

/**
 * Ce que l'onglet lit : les baux, les lots de la résidence (leur échec ne fait que taire le nom d'un lot), et les badges de
 * tous les baux, dont l'échec se dit sous chacun.
 */
internal data class DonneesBauxCS(val baux: List<Bail>, val lots: List<LotDuCompte>, val badges: BadgesDesBaux) {
    companion object {
        suspend fun lire(service: ServiceBauxCS): DonneesBauxCS = coroutineScope {
            val lots = async {
                try {
                    service.tousLesLots()
                } catch (_: ErreurService) {
                    emptyList()
                }
            }
            val badges = async { service.badgesDesBaux() }
            DonneesBauxCS(service.baux(), lots.await(), badges.await())
        }
    }
}

@Composable
internal fun OngletBauxCS(service: ServiceBauxCS, avis: AvisDuGeste, actualisation: Int) {
    // Le geste ouvert : il porte un bail, que `rememberSaveable` ne garde pas.
    var geste by remember { mutableStateOf<GesteBail?>(null) }
    // La liste se relit APRÈS la fermeture de la feuille : relire dessous la retirerait de l'écran avant son envoi fini.
    var aRelire by remember { mutableStateOf(false) }
    val ressources = LocalResources.current
    val gestes = service.arrivantsServis
    val auto = rememberEnvoi()
    Chargement(charger = { DonneesBauxCS.lire(service) }, cle = actualisation, squelette = { SqueletteFiche() }) { donnees, recharger ->
        val affecter: (Bail) -> Unit = { bail ->
            auto.lancer(echec = { avis.dire(it.phrase(ressources), TonAvis.Erreur) }) {
                val n = service.affecterRecommandes(bail.id)
                if (n == 0) {
                    avis.dire(ressources.getString(R.string.bauxcs_auto_aucun), TonAvis.Info)
                } else {
                    avis.dire(ressources.getQuantityString(R.plurals.bauxcs_auto_affectes, n, n))
                    recharger()
                }
            }
        }
        val deplacer: (BadgeDuBail, Int, suspend () -> Int) -> Unit = { badge, fait, geste ->
            auto.lancer(echec = { avis.dire(it.phrase(ressources), TonAvis.Erreur) }) {
                if (geste() > 0) {
                    avis.dire(ressources.getString(fait, badge.code))
                } else {
                    avis.dire(ressources.getString(R.string.bauxcs_rien_a_recuperer), TonAvis.Avertissement)
                }
                recharger()
            }
        }
        val gestesDeBadge = GestesDeBadge(
            actif = !auto.enCours,
            remettre = { bail, badge -> deplacer(badge, R.string.bauxcs_badge_remis) { service.remettre(bail.id, listOf(badge)); 1 } },
            rendre = { bail, badge -> deplacer(badge, R.string.bauxcs_badge_rendu) { service.reprendre(bail.id, listOf(badge)) } },
        )
        Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
            if (gestes) {
                BoutonPlein(R.string.monlot_nouvel_arrivant, Modifier.testTag(ReperesEspaceCS.NOUVEL_ARRIVANT)) { geste = GesteBail.Arrivant }
            }
            val gestesDuBail: @Composable (Bail) -> Unit = { bail ->
                GestesDuBail(bail, service.badgesServis, affecter.takeUnless { auto.enCours }) { geste = it }
            }
            val accueil: @Composable (Bail) -> Unit = { bail ->
                if (aAccueillir(bail)) {
                    TextButton(onClick = { geste = GesteBail.Bienvenue(bail) }, modifier = Modifier.testTag(ReperesEspaceCS.bienvenue(bail.id))) {
                        Text(stringResource(R.string.bauxcs_bienvenue))
                    }
                }
            }
            ListeDeBaux(donnees.baux, donnees.lots, service.historiqueDesBaux, gestesDuBail.takeIf { gestes }, accueil.takeIf { service.bienvenueServie }) { bail ->
                // Un copropriétaire inscrit décide seul de ses badges : le conseil les lit (`peutConfier`).
                BadgesDuBail(bail, donnees.badges, gestesDeBadge.takeIf { bail.accesParLeConseil })
            }
            NoteDeBaux(if (gestes) R.string.monlot_gestes_location_conseil else R.string.monlot_gestes_location_sur_le_site)
        }
        geste?.let { ouvert ->
            val fermer = {
                geste = null
                avis.feuilleFermee()
                if (aRelire) {
                    aRelire = false
                    recharger()
                }
            }
            val apres: (Int) -> Unit = { texte -> avis.direApresFermeture(ressources.getString(texte)); aRelire = true }
            when (ouvert) {
                GesteBail.Arrivant -> FeuilleArrivant(service, fermer) { apres(R.string.monlot_arrivant_enregistre) }
                is GesteBail.Corriger -> FeuilleCorrigerBail(
                    ouvert.bail, autresBauxDeLaPersonne(donnees.baux, ouvert.bail), service, fermer, ecrit = { aRelire = true },
                ) { apres(R.string.monlot_bail_corrige) }
                is GesteBail.Acces -> FeuilleAccesBail(ouvert.bail, donnees.lots.firstOrNull { it.id == ouvert.bail.lotId }?.type, service, fermer) { texte, ton ->
                    avis.direApresFermeture(ressources.getString(texte), ton)
                    aRelire = true
                }
                is GesteBail.Bienvenue -> FeuilleBienvenue(ouvert.bail, service, fermer) { texte, ton ->
                    avis.direApresFermeture(ressources.getString(texte), ton)
                    aRelire = true
                }
                is GesteBail.Terminer -> FeuilleTerminerBail(ouvert.bail, service, fermer) { apres(R.string.monlot_bail_termine) }
            }
        }
    }
}

/**
 * « Accès », sur tout bail en cours : le conseil lit les badges de son lot. « Auto », là seulement où il en décide ;
 * `affecter` manque le temps d'un envoi. Corriger ou terminer : les routes du conseil servent aussi un bail avec
 * bailleur, mais celui-là reste à son bailleur.
 */
@Composable
private fun GestesDuBail(bail: Bail, badges: Boolean, affecter: ((Bail) -> Unit)?, ouvrir: (GesteBail) -> Unit) {
    if (!bail.enCours) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (badges) {
            TextButton(onClick = { ouvrir(GesteBail.Acces(bail)) }, modifier = Modifier.testTag(ReperesEspaceCS.accesDuBail(bail.id))) {
                Text(stringResource(R.string.bauxcs_acces))
            }
        }
        if (badges && bail.accesParLeConseil) {
            val geste = gesteEnLigne(affecter != null)
            TextButton(
                onClick = { affecter?.invoke(bail) }, enabled = geste.actif,
                modifier = geste.modifier.testTag(ReperesEspaceCS.accesAuto(bail.id)),
            ) { Text(stringResource(R.string.bauxcs_auto)) }
        }
        if (!bail.sansBailleur) return@FlowRow
        TextButton(onClick = { ouvrir(GesteBail.Corriger(bail)) }, modifier = Modifier.testTag(ReperesEspaceCS.corriger(bail.id))) {
            Text(stringResource(R.string.monlot_corriger_bail))
        }
        TextButton(onClick = { ouvrir(GesteBail.Terminer(bail)) }, modifier = Modifier.testTag(ReperesEspaceCS.terminer(bail.id))) {
            Text(stringResource(R.string.monlot_terminer_bail))
        }
    }
}
