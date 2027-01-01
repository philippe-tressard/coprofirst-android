// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.LigneStockOut
import fr.coprofirst.api.modeles.StockOut
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AuxDeuxBords
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Nom
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.TexteCourant
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.cliquable
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet

/**
 * Le stock du conseil (`BlocStock.svelte`, coprofirst#4370, #812) : ce qui reste par type et par bâtiment, l'entrée en stock, et l'état
 * complet à envoyer au syndic. Ce ne sont pas d'autres badges : chaque ligne montre les siens dans la liste d'en dessous (`voir`).
 */
internal fun LazyListScope.stockDeBadges(gestes: GestesDemandes, voir: (LigneStockOut) -> Unit) =
    chargementDOnglet(gestes.lues.stock, squelette = { Carte { TitreDeBloc(stringResource(R.string.stock_titre)) } }, cle = "-stock") { stock ->
        blocDOnglet("stock") { CarteStock(stock, gestes, voir) }
    }

@Composable
private fun CarteStock(stock: StockOut, gestes: GestesDemandes, voir: (LigneStockOut) -> Unit) = Carte(Modifier.testTag(ReperesDemandes.STOCK)) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TitreDeBloc(stringResource(R.string.stock_titre))
        val bas = stock.lignes.filter { it.bas }
        if (bas.isNotEmpty()) {
            EncartAvertissement(Modifier.semantics(mergeDescendants = true) {}) {
                val couleur = LocalCouleurs.current.warningTexte
                Note(stringResource(R.string.stock_commander), couleur = couleur, fort = true)
                bas.forEach { Note(pluralStringResource(R.plurals.stock_restants, it.nombre, it.libelle, FormatsDuSite.nombre(it.nombre)), couleur = couleur) }
            }
        }
        Column {
            stock.lignes.forEachIndexed { rang, ligne ->
                if (rang > 0) HorizontalDivider(color = LocalCouleurs.current.border)
                LigneDeStock(ligne) { voir(ligne) }
            }
        }
        if (stock.aInitialiser) Precision(stringResource(R.string.stock_sans_alerte))
        GestesDuStock(stock, gestes)
    }
}

@Composable
private fun LigneDeStock(ligne: LigneStockOut, voir: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = Mise.cible).cliquable(stringResource(R.string.stock_registre), voir)
        .testTag(ReperesDemandes.stockLigne(ligne.cle)).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    AuxDeuxBords(ecart = 4.dp) {
        Column {
            TexteCourant(ligne.libelle)
            if (ligne.enAttente > 0) Note(pluralStringResource(R.plurals.stock_demandes, ligne.enAttente, FormatsDuSite.nombre(ligne.enAttente)))
        }
        FlowCapsules(espace = 8.dp) {
            ligne.etatDuStock?.let { PastilleTeinte(it.dit(), it.teinte, compacte = true) }
            // « 3 » ; pas compté mais des badges connus : « 15 dans la liste ».
            when {
                ligne.compte || ligne.sansBatiment -> Nom(FormatsDuSite.nombre(ligne.nombre))
                ligne.nombre > 0 -> Nom(stringResource(R.string.stock_dans_la_liste, FormatsDuSite.nombre(ligne.nombre)))
            }
        }
    }
}

@Composable
private fun EtatDeStock.dit(): String = stringResource(
    when (this) {
        EtatDeStock.AInitialiser -> R.string.stock_a_initialiser
        EtatDeStock.Epuise -> R.string.stock_epuise
        EtatDeStock.ACommander -> R.string.stock_a_commander
        EtatDeStock.ACorriger -> R.string.stock_a_corriger
    },
)

private val EtatDeStock.teinte: String
    get() = when (this) {
        EtatDeStock.AInitialiser -> "badge-gray"
        EtatDeStock.Epuise -> "badge-red"
        EtatDeStock.ACommander, EtatDeStock.ACorriger -> "badge-orange"
    }

@Composable
private fun GestesDuStock(stock: StockOut, gestes: GestesDemandes) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val enLigne = gesteEnLigne()
    val ajouter = enLigne.modifier.testTag(ReperesDemandes.STOCK_AJOUTER)
    // Le titre de la feuille qu'il ouvre : un type que l'app ne sait pas entrer ne compte pas (#424).
    if (CasesDeStock(stock, "").initiale) {
        BoutonPlein(R.string.stock_initialiser, ajouter, actif = enLigne.actif) { gestes.ouvrirAjout("") }
    } else {
        BoutonContour(R.string.stock_ajouter, ajouter, actif = enLigne.actif) { gestes.ouvrirAjout("") }
    }
    BoutonContour(R.string.stock_envoyer, enLigne.modifier.testTag(ReperesDemandes.STOCK_ENVOYER), actif = enLigne.actif) { gestes.vue.depart = Depart.Stock }
    stock.dernierEnvoiLe?.let { Note(stringResource(R.string.stock_envoye_le, FormatsDuSite.date(it.toInstant()))) }
}
