// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.RangeeDefilante
import fr.coprofirst.app.navigation.OngletDuSite

/**
 * La barre d'onglets d'une page du site, en pastilles qui défilent de côté, comme
 * `BarreOnglets` de l'iOS : une pastille par onglet, repère `onglet.<id>`. Les onglets
 * viennent d'`OngletsDuSite.ouverts` (jamais une liste écrite dans l'écran) — par le cadre
 * (`CadreAOnglets`), ou directement sur une page qui garde sa mise en page (Mes lots &
 * accès, Prestataires, Résidence). `marges` : l'espace avant la première et après la
 * dernière, pour que la barre défile jusqu'au bord de l'écran.
 *
 * Une page que le site range en rubriques (l'Espace CS, le Paramétrage, #809) les montre au-dessus, et ne montre que les onglets de
 * celle qui est ouverte ; en toucher une ouvre son premier onglet, comme le site.
 */
@Composable
fun BarreOnglets(
    onglets: List<OngletDuSite>,
    actif: String,
    modifier: Modifier = Modifier,
    marges: PaddingValues = PaddingValues(0.dp),
    choisir: (String) -> Unit,
) {
    val haptique = LocalHapticFeedback.current
    val choisirUnAutre = { id: String ->
        haptique.performHapticFeedback(HapticFeedbackType.SegmentTick)
        choisir(id)
    }
    val rubriques = Rubrique.de(onglets)
    val ouverte = rubriques.firstOrNull { rubrique -> rubrique.onglets.any { it.id == actif } } ?: rubriques.firstOrNull()
    if (ouverte == null) {
        RangeeDOnglets(onglets, actif, modifier, marges, choisirUnAutre)
        return
    }
    Column(modifier) {
        BarreRubriques(rubriques, ouverte, marges) { if (it != ouverte) choisirUnAutre(it.onglets.first().id) }
        // Chaque rubrique a sa rangée, au début : la suivante ne garde pas le défilement de celle qu'on quitte.
        if (ouverte.deplie) key(ouverte.nom) { RangeeDOnglets(ouverte.onglets, actif, Modifier, marges, choisirUnAutre) }
    }
}

@Composable
private fun RangeeDOnglets(onglets: List<OngletDuSite>, actif: String, modifier: Modifier, marges: PaddingValues, choisir: (String) -> Unit) {
    RangeeDefilante(modifier.selectableGroup().padding(vertical = 4.dp), marges) {
        onglets.forEach { onglet ->
            Pastille(
                libelle = onglet.libelle,
                retenue = onglet.id == actif,
                modifier = Modifier.testTag(ReperesOnglets.onglet(onglet.id)),
                role = Role.Tab,
            ) {
                if (onglet.id != actif) choisir(onglet.id)
            }
        }
    }
}
