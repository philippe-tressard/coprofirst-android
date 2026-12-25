// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.plan.NiveauDessine
import fr.coprofirst.app.commun.plan.NiveauSitue
import fr.coprofirst.app.commun.plan.ReperesPlan
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.fonctions.monlot.Sourd

/** Un lot à situer sur le plan, nommé comme la fiche le nomme. */
internal data class LotSitue(val id: Int, val nom: String)

/**
 * Les étages où les lots d'une fiche sont dessinés (`PlansDesLots.svelte`, coprofirst#4022, #660), lus après elle et à part :
 * un plan qui échoue ne ferme pas la fiche. `voir` ouvre le plan des lots sur l'un d'eux ; `null` sur « Ma fiche », où chacun
 * ne lit que ses étages, voisins muets : ni fiche au toucher, ni lien vers la coupe, réservés au conseil.
 */
internal class PlansDeFiche(val chargeur: Chargeur<List<NiveauDessine>>, val voir: ((Int) -> Unit)?)

/** Les plans d'une fiche ; `lire` nul : l'installation ne sert pas le plan, la fiche n'en dit rien. */
@Composable
internal fun rememberPlansDeFiche(lire: (suspend () -> List<NiveauDessine>)?, cle: Any?, voir: ((Int) -> Unit)?): PlansDeFiche? =
    lire?.let { PlansDeFiche(rememberChargement(it, cle), voir) }

/**
 * Où sont ces lots : d'abord ceux que personne n'a dessinés, nommés, puis un plan par étage où il y en a un, en or. Deux lots au
 * même étage se montrent sur le même dessin ; un sous-sol commun, sur la portion de chaque bâtiment. L'étage s'ouvre entier,
 * jamais sur le lot seul : c'est lui qui sert de repère.
 */
internal fun LazyListScope.plansDesLots(lots: List<LotSitue>, liens: LiensDeFiche) {
    val plans = liens.plans ?: return
    if (lots.isEmpty()) return
    when (val etat = plans.chargeur.etat) {
        EtatChargement.EnCours -> Unit
        is EtatChargement.Echec -> blocDOnglet("plans-erreur") {
            Column {
                Sourd(stringResource(R.string.plan_erreur))
                MessageErreur(etat.erreur, reessayer = plans.chargeur::reessayer)
            }
        }
        is EtatChargement.Pret -> plansLus(lots, etat.valeur, liens, plans.voir)
    }
}

private fun LazyListScope.plansLus(lots: List<LotSitue>, niveaux: List<NiveauDessine>, liens: LiensDeFiche, voir: ((Int) -> Unit)?) {
    val dessines = niveaux.flatMap { it.lots }.toSet()
    val aDessiner = lots.filterNot { it.id in dessines }
    if (aDessiner.isNotEmpty()) blocDOnglet("plans-a-dessiner") { LotsNonDessines(aDessiner, voir) }
    val ids = lots.map { it.id }.toSet()
    niveaux.flatMap { niveau -> (if (voir == null) niveau else niveau.nommantSeuls(ids)).vuesDe(ids) }.forEach { niveau ->
        val siens = lots.filter { it.id in niveau.lots }
        blocDOnglet("plan-${niveau.cle}") {
            NiveauSitue(
                siens.joinToString(", ") { it.nom },
                niveau,
                siens.map { it.id }.toSet(),
                fiche = voir?.let { { lot -> liens.vers(liens.lot(lot)) } },
            )
        }
    }
}

/** « Pas encore dessiné sur le plan : », et, au conseil, la coupe, qui situe tous les lots. */
@Composable
private fun LotsNonDessines(lots: List<LotSitue>, voir: ((Int) -> Unit)?) = Column(Modifier.testTag(ReperesPlan.PAS_DESSINES)) {
    Sourd(pluralStringResource(R.plurals.plan_pas_encore_dessines, lots.size))
    lots.forEach { lot ->
        if (voir == null) {
            Sourd(lot.nom)
        } else {
            TexteQuiOuvre(
                stringResource(R.string.plan_dans_la_coupe, lot.nom), { voir(lot.id) }, stringResource(R.string.plan_voir_sur_le_plan),
                ReperesPlan.voir(lot.id), MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
