// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.ChampRecherche
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.ListeDOnglet
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet
import fr.coprofirst.app.commun.onglets.rememberListeRetrouvee
import fr.coprofirst.app.commun.plan.Coupe
import fr.coprofirst.app.commun.plan.NiveauOffert
import fr.coprofirst.app.commun.plan.PlanDeNiveau
import fr.coprofirst.app.commun.plan.PlanDeResidence
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.commun.plan.ServicePlan
import fr.coprofirst.app.commun.plan.ServicePlanApi
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.fonctions.monlot.Sourd
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** L'onglet de l'Espace CS qui montre le plan des lots : celui qu'une fiche ouvre sur son lot. */
internal const val ONGLET_PLAN_DES_LOTS = "plan-lots"

/** L'onglet « Fiches », qu'un lot du plan ouvre sur sa fiche. */
internal const val ONGLET_FICHES = "fiches"

/** L'onglet que la fiche d'un locataire ouvre sur son bail à préparer (#737). */
internal const val ONGLET_BAUX = "baux"

/** Ce que l'onglet lit d'abord : les étages dessinés, et tous les lots. */
private class LotsEtEtages(val niveaux: List<NiveauOffert>, val coupe: Coupe) {
    val etages = EtagesOfferts(niveaux)
}

/**
 * Espace CS › Plan des lots (`OngletPlanLots.svelte`, coprofirst#3931, #660), en LECTURE : où est chaque lot, sur les étages
 * dessinés (« Plan ») ou dans le schéma que l'API range de tous les lots (« Coupe »). Tant qu'aucun étage n'est dessiné, la
 * coupe seule, sous le contour de la résidence. La recherche allume les lots dans les deux vues ; toucher un lot mène à sa
 * fiche, et le « retour » du système en ramène.
 *
 * Le dessin et les photos se saisissent au site.
 */
@Composable
fun OngletPlanDesLots(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServicePlanApi(contexte.session) }
    val chargeur = rememberChargement(
        {
            coroutineScope {
                val coupe = async { service.coupe() }
                LotsEtEtages(service.niveaux(), coupe.await())
            }
        },
        contexte.actualisation,
    )
    val vise = contexte.cible?.toIntOrNull()
    val fiche = { lot: Int -> contexte.visiter(ONGLET_FICHES, FicheVisee(TypeFiche.Lot, lot.toString()).cle) }

    var recherche by rememberSaveable { mutableStateOf("") }
    var coupeChoisie by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var etage by rememberSaveable { mutableStateOf<EtageChoisi?>(null) }
    // Amené à l'écran une fois : revenir d'une fiche laisse la coupe où elle était.
    var amene by rememberSaveable { mutableStateOf(false) }
    // Jugé sur ce qui vient d'être lu, dans la liste même : elle se recompose avant ce qui l'entoure.
    val coupeDe = { lus: LotsEtEtages -> lus.niveaux.isEmpty() || coupeChoisie ?: (vise != null && vise !in lus.etages.lots) }

    val lue = (chargeur.etat as? EtatChargement.Pret)?.valeur
    val liste = rememberListeRetrouvee(prete = lue != null)
    val aAmener = vise?.takeIf { lue != null && coupeDe(lue) && !amene }?.let { LotAAmener(it) { amene = true } }
    if (aAmener != null && lue != null) LaunchedEffect(aAmener.lot) { liste.scrollToItem(PREMIER_BLOC + lue.coupe.rangDuBloc(aAmener.lot)) }

    ListeDOnglet(contexte, etat = liste) {
        chargementDOnglet(chargeur, squelette = { SquelettePlan() }) { lus ->
            if (lus.coupe.lots.isEmpty()) {
                blocDOnglet("vide") { EtatVide(stringResource(R.string.plan_aucun_lot)) }
                return@chargementDOnglet
            }
            val sansPlan = lus.niveaux.isEmpty()
            val enCoupe = coupeDe(lus)
            val trouves = if (recherche.isBlank()) emptyList() else lus.coupe.lots.filter { it.repondA(recherche) }
            val allumes = trouves.map { it.id }.toSet()
            blocDOnglet("reglages") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (sansPlan) PlanDeResidence(service, contexte.actualisation) else ChoixDeLaVue(enCoupe) { coupeChoisie = it }
                    ChampRecherche(
                        recherche,
                        { saisie ->
                            recherche = saisie
                            // Une recherche ouvre l'étage de ce qu'elle trouve ; un étage choisi à la main n'est défait par rien d'autre.
                            val ids = if (saisie.isBlank()) emptySet() else lus.coupe.lots.filter { it.repondA(saisie) }.map { it.id }.toSet()
                            if (!sansPlan) etage = lus.etages.suivre(etage, vise, ids)
                        },
                        stringResource(R.string.plan_recherche),
                        ReperesPlan.RECHERCHE,
                    )
                    if (recherche.isNotBlank()) LotsTrouves(trouves.size, if (enCoupe) 0 else trouves.count { it.id !in lus.etages.lots })
                }
            }
            if (enCoupe) {
                coupeDesLots(lus.coupe, allumes + setOfNotNull(vise), aAmener, contexte.session, fiche)
            } else {
                val ouvert = etage ?: lus.etages.suivre(null, vise, allumes)
                blocDOnglet("plan") { EtagesDessines(service, lus.etages, ouvert, allumes, vise, contexte.actualisation, { etage = it }, fiche) }
            }
        }
    }
}

@Composable
private fun ChoixDeLaVue(enCoupe: Boolean, choisir: (Boolean) -> Unit) = Rangee(R.string.plan_vue) {
    listOf(false to R.string.plan_vue_plan, true to R.string.plan_vue_coupe).forEach { (coupe, libelle) ->
        Pastille(stringResource(libelle), coupe == enCoupe, Modifier.testTag(ReperesPlan.vue(coupe))) { choisir(coupe) }
    }
}

/** « 3 lots trouvés », et combien ne sont que dans la coupe. */
@Composable
private fun LotsTrouves(nombre: Int, horsPlan: Int) = Column(Modifier.testTag(ReperesPlan.TROUVES).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
    Sourd(pluralStringResource(R.plurals.plan_trouves, nombre, FormatsDuSite.nombre(nombre)))
    if (horsPlan > 0) Sourd(pluralStringResource(R.plurals.plan_hors_plan, horsPlan, FormatsDuSite.nombre(horsPlan)))
}

/** Le bâtiment, puis l'étage, puis son dessin ; « Résidence » montre les bâtiments vus d'en haut. */
@Composable
private fun EtagesDessines(
    service: ServicePlan,
    etages: EtagesOfferts,
    ouvert: EtageChoisi,
    allumes: Set<Int>,
    vise: Int?,
    relecture: Int,
    choisir: (EtageChoisi) -> Unit,
    fiche: (Int) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Rangee(R.string.plan_batiment) {
        etages.batiments.forEach { nom ->
            Pastille(nom, nom == ouvert.batiment, Modifier.testTag(ReperesPlan.batiment(nom))) { choisir(etages.allerA(nom, ouvert)) }
        }
        Pastille(stringResource(R.string.plan_residence), ouvert.batiment == null, Modifier.testTag(ReperesPlan.RESIDENCE)) { choisir(ouvert.copy(batiment = null)) }
    }
    if (ouvert.batiment == null) {
        PlanDeResidence(service, relecture)
        return@Column
    }
    Rangee(R.string.plan_etage) {
        etages.etages(ouvert.batiment).forEach { niveau ->
            Pastille(niveau.libelle, niveau.id == ouvert.niveau, Modifier.testTag(ReperesPlan.niveau(niveau.id))) { choisir(ouvert.copy(niveau = niveau.id)) }
        }
    }
    Chargement({ service.niveau(ouvert.niveau) }, cle = ouvert.niveau to relecture, squelette = { SqueletteDuDessin() }) { niveau, _ ->
        PlanDeNiveau(niveau, allumes, viser = vise?.takeIf { it in niveau.lots }) { lot -> { fiche(lot) } }
    }
}

/** Un choix en pastilles, son nom au-dessus. */
@Composable
private fun Rangee(libelle: Int, pastilles: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Libelle(stringResource(libelle))
    FlowCapsules(espace = 8.dp) { pastilles() }
}

@Composable
private fun SquelettePlan() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(stringResource(R.string.plan_vue))
    SqueletteDuDessin()
}

@Composable
private fun SqueletteDuDessin() = Carte { Text(stringResource(R.string.plan_mention), Modifier.fillMaxWidth().height(240.dp)) }

/** Avant les blocs de la coupe : l'en-tête de l'onglet, les réglages, et la phrase qui dit ce qu'est le schéma. */
private const val PREMIER_BLOC = 3
