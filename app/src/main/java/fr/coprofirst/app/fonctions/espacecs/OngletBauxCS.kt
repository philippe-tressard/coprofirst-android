// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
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
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.fonctions.monlot.Bail
import fr.coprofirst.app.fonctions.monlot.ListeDeBaux
import fr.coprofirst.app.fonctions.monlot.LotDuCompte
import fr.coprofirst.app.fonctions.monlot.NoteDeBaux
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Espace CS › Baux (onglet `baux`, `OngletBauxConseil.svelte`, coprofirst#3918, #656) : tous les baux de la
 * résidence, et les gestes du conseil sur les arrivants (#636) — « Nouvel arrivant », puis corriger ou terminer
 * un bail sans bailleur. Nés dans « Mes lots & accès », l'écran de chacun pour SES lots ; la liste est la même
 * (`ListeDeBaux`), les lots qui nomment un bail sont ceux de la résidence.
 *
 * Une installation qui ne sert pas les arrivants (contrat 3.19.0) garde la lecture de tous les baux, sans geste.
 *
 * Divergence déclarée (d'étape, coprofirst-ios#744) : l'iOS montre encore ces baux au conseil dans Mes lots.
 */
@Composable
fun OngletBauxCS(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceBauxCSApi(contexte.session) }
    OngletBauxCS(service, contexte.avis, contexte.actualisation)
}

/** Ce que l'onglet lit : les baux, et les lots de la résidence (leur échec ne fait que taire le nom d'un lot). */
internal data class DonneesBauxCS(val baux: List<Bail>, val lots: List<LotDuCompte>) {
    companion object {
        suspend fun lire(service: ServiceBauxCS): DonneesBauxCS = coroutineScope {
            val lots = async {
                try {
                    service.tousLesLots()
                } catch (_: ErreurService) {
                    emptyList()
                }
            }
            DonneesBauxCS(service.baux(), lots.await())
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
    Chargement(charger = { DonneesBauxCS.lire(service) }, cle = actualisation, squelette = { SqueletteBaux() }) { donnees, recharger ->
        Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
            if (gestes) {
                BoutonPlein(R.string.monlot_nouvel_arrivant, Modifier.testTag(ReperesEspaceCS.NOUVEL_ARRIVANT)) { geste = GesteBail.Arrivant }
            }
            ListeDeBaux(donnees.baux, donnees.lots, if (gestes) { bail -> GestesDuBail(bail) { geste = it } } else null)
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
                is GesteBail.Corriger -> FeuilleCorrigerBail(ouvert.bail, service, fermer) { apres(R.string.monlot_bail_corrige) }
                is GesteBail.Terminer -> FeuilleTerminerBail(ouvert.bail, service, fermer) { apres(R.string.monlot_bail_termine) }
            }
        }
    }
}

/** Corriger ou terminer : les routes du conseil servent aussi un bail avec bailleur, mais celui-là reste à son bailleur. */
@Composable
private fun GestesDuBail(bail: Bail, ouvrir: (GesteBail) -> Unit) {
    if (!bail.sansBailleur || !bail.enCours) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { ouvrir(GesteBail.Corriger(bail)) }, modifier = Modifier.testTag(ReperesEspaceCS.corriger(bail.id))) {
            Text(stringResource(R.string.monlot_corriger_bail))
        }
        TextButton(onClick = { ouvrir(GesteBail.Terminer(bail)) }, modifier = Modifier.testTag(ReperesEspaceCS.terminer(bail.id))) {
            Text(stringResource(R.string.monlot_terminer_bail))
        }
    }
}

/** Le squelette : une carte de bail grisée. */
@Composable
private fun SqueletteBaux() {
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.squelette_libelle), style = MaterialTheme.typography.titleMedium)
            repeat(3) { LigneFiche(stringResource(R.string.squelette_libelle), stringResource(R.string.squelette_valeur)) }
        }
    }
}
