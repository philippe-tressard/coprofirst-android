// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.animationsCoupees
import fr.coprofirst.app.commun.cliquable
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.min

/** Les repères des tests d'interface, convenus avec l'iOS (coprofirst-ios#747). */
object ReperesPlan {
    fun dessin(niveau: Int) = "plan.dessin.$niveau"
    fun zone(id: Int) = "plan.zone.$id"
    const val AGRANDIR = "plan.agrandir"
    const val REDUIRE = "plan.reduire"
    const val TOUT = "plan.tout"
    const val NOM = "plan.nomme"

    /** Le choix du lot à situer, au bailleur qui en a plusieurs. */
    fun lot(id: Int) = "plan.lot.$id"

    /** Les lots que personne n'a dessinés, nommés avant les plans. */
    const val PAS_DESSINES = "plan.pasDessines"

    /** « Fiche : … », sous le dessin. */
    fun fiche(lot: Int) = "plan.fiche.$lot"
    fun vue(coupe: Boolean) = if (coupe) "plan.vue.coupe" else "plan.vue.plan"
    const val RECHERCHE = "plan.recherche"
    const val TROUVES = "plan.trouves"
    fun batiment(nom: String) = "plan.batiment.$nom"
    const val RESIDENCE = "plan.batiment.residence"
    const val DESSIN_RESIDENCE = "plan.dessin.residence"
    fun niveau(id: Int) = "plan.niveau.$id"
    fun case(lot: Int) = "plan.case.$lot"

    /** Les photos d'une place (son lot) ou d'un sous-sol (`ss-1`). */
    fun photos(lieu: String) = "plan.photos.$lieu"

    /** « Voir sur le plan des lots », et « … dans la coupe » pour un lot que personne n'a dessiné. */
    fun voir(lot: Int) = "plan.voir.$lot"
}

/**
 * Un étage du plan des lots (`PlanNiveau.svelte`, coprofirst#3931, #660) : les pièces à l'échelle, ce qui l'entoure, sa
 * légende. Il situe ; il ne dit ni une personne, ni une surface.
 *
 * `allumes` : les lots en valeur, d'un aplat d'or. `viser` : le lot demandé, montré de près. `fiche` : au conseil, toucher un
 * lot le retient et propose sa fiche, par le geste rendu (aucun : c'est la fiche qu'on lit) ; `null`, sur MES lots, où toucher
 * un lot ne fait que le nommer.
 *
 * Divergence déclarée (définitive) : le nom complet d'un lot touché se lit SOUS le dessin, pas dans une bulle au-dessus de
 * lui — sur un téléphone, le doigt la couvrirait.
 */
@Composable
fun PlanDeNiveau(
    niveau: NiveauDessine,
    allumes: Set<Int>,
    modifier: Modifier = Modifier,
    viser: Int? = null,
    fiche: ((Int) -> (() -> Unit)?)? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val densite = LocalDensity.current
        val fenetre = with(densite) { LocalWindowInfo.current.containerSize.height.toDp() }
        val cadre = niveau.cadre
        val largeur = maxWidth - MARGE_DU_DESSIN * 2
        // Toute la largeur, sans prendre plus de sept dixièmes de l'écran : on garde de quoi faire défiler la page.
        val hauteur = minOf(largeur * (cadre.hauteur / cadre.largeur), fenetre * PART_DE_L_ECRAN)
        val dpParMetre = min(largeur.value / cadre.largeur, hauteur.value / cadre.hauteur)
        val mesureur = rememberTextMeasurer(cacheSize = 0)
        val trace = remember(niveau, dpParMetre, mesureur) { TraceDuNiveau(niveau, mesureur, dpParMetre, mesLots = fiche == null) }

        val visee = viser?.let { niveau.zoneDe(setOf(it)) }
        var vue by rememberSaveable(niveau.cle, viser, stateSaver = Vue.Gardee) {
            mutableStateOf(ouverture(niveau, visee, allumes, trace, dpParMetre, mesLots = fiche == null))
        }
        var choisie by rememberSaveable(niveau.cle, viser) { mutableIntStateOf(visee?.id ?: AUCUNE) }
        val enValeur = niveau.zones.filter { zone -> (fiche != null && zone.id == choisie) || zone.lots.any { it.id in allumes } }.map { it.id }.toSet()

        val coupees = animationsCoupees()
        val portee = rememberCoroutineScope()
        var trajet by remember { mutableStateOf<Job?>(null) }
        // Un bouton mène à la vue voulue sans saut ; un doigt reprend la main à tout moment.
        fun aller(fin: Vue) {
            trajet?.cancel()
            if (coupees) {
                vue = fin
                return
            }
            val debut = vue
            trajet = portee.launch { Animatable(0f).animateTo(1f, tween(DUREE_DU_ZOOM_MS)) { vue = ZoomDuPlan.entre(debut, fin, value) } }
        }

        // L'or de MON lot bat trois fois à l'ouverture, une seule fois, puis reste fixe : sans fin, il dirait une attente.
        val eclat = remember(niveau.cle) { Animatable(1f) }
        var battu by rememberSaveable(niveau.cle) { mutableStateOf(false) }
        if (fiche == null && !coupees) {
            LaunchedEffect(niveau.cle) {
                if (battu) return@LaunchedEffect
                battu = true
                repeat(BATTEMENTS) {
                    eclat.animateTo(0f, tween(DEMI_BATTEMENT_MS))
                    eclat.animateTo(1f, tween(DEMI_BATTEMENT_MS))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CadreDuDessin(niveau.cotes, vue, largeur, hauteur) {
                Dessin(niveau, trace, { vue }, enValeur, { eclat.value }, changer = { trajet?.cancel(); vue = it }) { zone -> choisie = zone.id }
            }
            BoutonsDuZoom(vue, cadre, ::aller)
            SousLeDessin(niveau.zones.firstOrNull { it.id == choisie }, fiche)
            LegendeDuPlan(niveau)
            Text(stringResource(R.string.plan_mention), style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted)
        }
    }
}

/**
 * Comment l'étage s'ouvre : sur le lot demandé ; sinon entier — et, sur MES lots, juste assez près pour que le numéro du mien se
 * lise, sauf sur la portion d'un bâtiment, déjà assez près.
 */
private fun ouverture(niveau: NiveauDessine, visee: ZoneDessinee?, allumes: Set<Int>, trace: TraceDuNiveau, dpParMetre: Float, mesLots: Boolean): Vue {
    if (visee != null) return ZoomDuPlan.surLaZone(niveau.cadre, visee)
    val mienne = niveau.zoneDe(allumes)?.takeIf { mesLots && niveau.portions.isEmpty() } ?: return niveau.cadre
    return ZoomDuPlan.lisible(niveau.cadre, mienne.centre, trace.tailleDe(mienne).taille, dpParMetre)
}

/** Ce qu'on vient de toucher : au conseil, le lien vers la fiche de chaque lot de la pièce ; sur mes lots, son nom. */
@Composable
private fun SousLeDessin(zone: ZoneDessinee?, fiche: ((Int) -> (() -> Unit)?)?) {
    val couleurs = LocalCouleurs.current
    val style = MaterialTheme.typography.bodyMedium
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        when {
            zone != null && fiche != null -> zone.lots.forEach { lot ->
                val ouvrir = fiche(lot.id)
                if (ouvrir == null) {
                    Text(lot.nom, style = style, color = couleurs.text)
                } else {
                    Text(
                        stringResource(R.string.plan_fiche_du_lot, lot.nom),
                        style = style,
                        color = couleurs.primary,
                        modifier = Modifier.cliquable(stringResource(R.string.fiches_ouvrir), ouvrir).testTag(ReperesPlan.fiche(lot.id)).cibleDeTexte(),
                    )
                }
            }
            zone != null -> Text(zone.nom, Modifier.testTag(ReperesPlan.NOM), style = style, color = couleurs.text)
            fiche != null -> Text(stringResource(R.string.plan_touchez_un_lot), style = style, color = couleurs.textMuted)
        }
    }
}

/** Aucune zone choisie. */
private const val AUCUNE = -1

private const val PART_DE_L_ECRAN = 0.7f
private const val DUREE_DU_ZOOM_MS = 200
private const val BATTEMENTS = 3
private const val DEMI_BATTEMENT_MS = 450
