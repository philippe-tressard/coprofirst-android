// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.ConfirmationDeSortie
import fr.coprofirst.app.commun.GesteDeSortie
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.Section

/**
 * « Apparence », comme l'iOS : Automatique / Clair / Sombre (`OPTIONS_THEME`), un réglage
 * de L'APPAREIL — comme le site, qui le retient dans le navigateur et pas dans le compte.
 * La couche commune le garde et l'applique à la racine. Une option par ligne, comme la langue :
 * côte à côte, « Automatique » se coupait. Divergence déclarée, définitive : les pastilles de
 * l'iOS réduisent leur texte pour tenir, celles de Material le coupent.
 */
@Composable
fun SectionApparence(apparence: Apparence) {
    val choix by apparence.choix.collectAsStateWithLifecycle()
    Section(stringResource(R.string.profil_apparence), note = stringResource(R.string.profil_apparence_note)) {
        val options = apparence.options.map { OptionDuCompte(it.valeur, it.libelle, "${it.libelle} : ${it.description}") }
        LignesDuChoix(options, choix, ReperesProfil.THEME) { apparence.choisir(it.code) }
    }
}

/**
 * Les gestes de sortie, tout en bas comme l'iOS (`ProfilView.sectionSortie`) :
 * « Se déconnecter » en rouge, puis « Oublier toutes les résidences », discret — chacun
 * confirmé par la feuille commune (`ConfirmationDeSortie`).
 */
@Composable
fun SectionSortie(nomResidence: String, sortie: GestesDeSortie) {
    var geste by remember { mutableStateOf<GesteDeSortie?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Section(titre = null) {
            LigneAction(stringResource(R.string.se_deconnecter), ReperesProfil.DECONNECTER, detruit = true) {
                geste = GesteDeSortie.Deconnecter(nomResidence)
            }
        }
        Box(Modifier.padding(horizontal = Mise.marge + 4.dp)) {
            LigneAction(stringResource(R.string.sortie_oublier_bouton), ReperesProfil.OUBLIER_TOUT, discret = true) {
                geste = GesteDeSortie.OublierTout
            }
        }
    }
    ConfirmationDeSortie(geste, sortie) { geste = null }
}
