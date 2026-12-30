// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.fonctions.monlot.BadgesDesBaux
import fr.coprofirst.app.fonctions.monlot.BadgesDuBail
import fr.coprofirst.app.fonctions.monlot.Bail
import fr.coprofirst.app.fonctions.monlot.BoutonsDesBadges
import fr.coprofirst.app.fonctions.monlot.FeuilleAccesBail
import fr.coprofirst.app.fonctions.monlot.ListeDeBaux
import fr.coprofirst.app.fonctions.monlot.LotDuCompte
import fr.coprofirst.app.fonctions.monlot.NoteDeBaux
import fr.coprofirst.app.fonctions.monlot.SqueletteFiche
import fr.coprofirst.app.fonctions.monlot.gestesDesBadges
import fr.coprofirst.app.fonctions.monlot.rememberEtatDesBaux
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Espace CS › Baux (onglet `baux`, `OngletBauxConseil.svelte`, coprofirst#3918, #656) : tous les baux de la
 * résidence, une carte par personne, et les gestes du conseil sur les arrivants (#636) — « Nouveau locataire », puis
 * corriger ou terminer un bail sans bailleur, les badges du lot de chaque bail (#664), sous chacun
 * (#667), le message de bienvenue d'une personne, une fois (#670), et ce qui s'est fait sur
 * chaque bail, supprimé compris (#676), et aux Archives les locataires successifs de chaque lot (#788). Nés dans
 * « Mes lots & accès », l'écran de chacun pour SES lots ; la liste est la même (`ListeDeBaux`), les lots qui nomment un
 * bail sont ceux de la résidence. Au conseil, elle se cherche et nomme le bailleur (coprofirst#4364).
 */
@Composable
fun OngletBauxCS(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceBauxCSApi(contexte.session) }
    // La fiche d'un locataire demande son bail (#737) : il s'ouvre une fois, ni un retour ni une rotation ne le rouvrent.
    var aPreparer by rememberSaveable { mutableStateOf(contexte.cible) }
    OngletBauxCS(service, contexte.avis, contexte.actualisation, aPreparer?.let(BailAPreparer::deCle), contexte.vise) { aPreparer = null }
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
internal fun OngletBauxCS(
    service: ServiceBauxCS,
    avis: AvisDuGeste,
    actualisation: Int,
    aPreparer: BailAPreparer? = null,
    vise: OngletVise? = null,
    prepare: () -> Unit = {},
) {
    // Le geste ouvert : il porte un bail, que `rememberSaveable` ne garde pas.
    var geste by remember { mutableStateOf<GesteBail?>(null) }
    // La liste se relit APRÈS la fermeture de la feuille : relire dessous la retirerait de l'écran avant son envoi fini.
    var aRelire by remember { mutableStateOf(false) }
    // Au-dessus du chargement : la recherche et la section ouverte survivent à une relecture.
    val liste = rememberEtatDesBaux(vise)
    val ressources = LocalResources.current
    val envoi = rememberEnvoi()
    LaunchedEffect(aPreparer) {
        if (aPreparer == null) return@LaunchedEffect
        try {
            geste = GesteBail.Arrivant(service.preparer(aPreparer))
        } catch (e: ErreurService) {
            avis.dire(e.phrase(ressources), TonAvis.Erreur)
        }
        prepare()
    }
    Chargement(charger = { DonneesBauxCS.lire(service) }, cle = actualisation, squelette = { SqueletteFiche() }) { donnees, recharger ->
        val badges = gestesDesBadges(service, avis, envoi, recharger)
        Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
            BoutonPlein(R.string.monlot_nouvel_arrivant, Modifier.testTag(ReperesEspaceCS.NOUVEL_ARRIVANT)) { geste = GesteBail.Arrivant() }
            val annuler: (Bail) -> Unit = { bail ->
                envoi.lancer(echec = { avis.dire(it.phrase(ressources), TonAvis.Erreur) }) {
                    service.annulerSortie(bail.id)
                    avis.dire(ressources.getString(R.string.monlot_sortie_annulee))
                    recharger()
                }
            }
            val gestesDuBail: @Composable (Bail) -> Unit = { bail ->
                GestesDuBail(bail, service, badges.affecter, annuler.takeUnless { envoi.enCours }) { geste = it }
            }
            val accueil: @Composable (Bail) -> Unit = { bail ->
                if (aAccueillir(bail)) {
                    TextButton(onClick = { geste = GesteBail.Bienvenue(bail) }, modifier = Modifier.testTag(ReperesEspaceCS.bienvenue(bail.id))) {
                        Text(stringResource(R.string.bauxcs_bienvenue))
                    }
                }
            }
            ListeDeBaux(
                donnees.baux, donnees.lots, service.historiqueDesBaux, avis, gestesDuBail, accueil, vise,
                auConseil = { service.locatairesDuLot?.let { LocatairesSuccessifs(it, donnees.baux) } }, etat = liste,
            ) { bail ->
                // Un copropriétaire inscrit décide seul de ses badges : le conseil les lit (`peutConfier`).
                BadgesDuBail(bail, donnees.badges, badges.surUnBadge.takeIf { service.decide(bail) })
            }
            NoteDeBaux(R.string.monlot_gestes_location_conseil)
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
                is GesteBail.Arrivant -> FeuilleArrivant(service, ouvert.depart, fermer) { crees ->
                    crees.firstOrNull()?.let(liste::montrer)
                    apres(R.string.monlot_arrivant_enregistre)
                }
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
                is GesteBail.Terminer -> FeuilleTerminerBail(ouvert.bail, service, fermer) { rendu ->
                    avis.direApresFermeture(ressources.dite(rendu))
                    aRelire = true
                }
            }
        }
    }
}

/** Ce que « Terminer » a fait (#734) : une sortie à venir n'éteint rien avant la fin de ce jour, le bail court encore. */
private fun Resources.dite(rendu: Bail): String = rendu.sortieEnregistree
    ?.let { getString(R.string.monlot_sortie_enregistree, FormatsDuSite.dateCourte(it.toString())) }
    ?: getString(R.string.monlot_bail_termine)

/**
 * Les gestes sur un bail en cours : ses badges, puis corriger, annuler une sortie à venir (#734) ou terminer — les routes du conseil servent aussi un bail avec
 * bailleur, mais celui-là reste à son bailleur.
 */
@Composable
private fun GestesDuBail(
    bail: Bail,
    service: ServiceBauxCS,
    affecter: ((Bail) -> Unit)?,
    annulerSortie: ((Bail) -> Unit)?,
    ouvrir: (GesteBail) -> Unit,
) {
    if (!bail.enCours) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoutonsDesBadges(bail, service, affecter) { ouvrir(GesteBail.Acces(it)) }
        if (!bail.sansBailleur) return@FlowRow
        TextButton(onClick = { ouvrir(GesteBail.Corriger(bail)) }, modifier = Modifier.testTag(ReperesEspaceCS.corriger(bail.id))) {
            Text(stringResource(R.string.monlot_corriger_bail))
        }
        if (bail.sortieEnregistree?.let { it > aujourdhui() } == true) {
            val geste = gesteEnLigne(annulerSortie != null)
            TextButton(
                onClick = { annulerSortie?.invoke(bail) }, enabled = geste.actif,
                modifier = geste.modifier.testTag(ReperesEspaceCS.annulerSortie(bail.id)),
            ) { Text(stringResource(R.string.monlot_annuler_sortie)) }
        }
        TextButton(onClick = { ouvrir(GesteBail.Terminer(bail)) }, modifier = Modifier.testTag(ReperesEspaceCS.terminer(bail.id))) {
            Text(stringResource(R.string.monlot_terminer_bail))
        }
    }
}
