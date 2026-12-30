// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.RangeeDefilante
import fr.coprofirst.app.commun.retenueDansLaRangee
import fr.coprofirst.app.navigation.OngletDuSite

/**
 * Une rubrique d'une page à onglets (#809, coprofirst#4363) : le `groupe` que le site donne à des onglets qui se suivent. Un onglet
 * sans groupe (« Sur le site », que l'app ajoute) tient lieu de rubrique à lui seul.
 */
internal data class Rubrique(val nom: String, val onglets: List<OngletDuSite>) {
    /** Ses onglets se montrent dessous ; ceux d'un onglet qui EST la rubrique rediraient son nom. */
    val deplie: Boolean get() = onglets.any { it.rubrique != null }

    companion object {
        /** Les rubriques d'une barre, dans l'ordre du site ; aucune si la page n'en a pas, ou n'en ouvre qu'une à ce compte. */
        fun de(onglets: List<OngletDuSite>): List<Rubrique> {
            if (onglets.none { it.rubrique != null }) return emptyList()
            val rubriques = onglets.fold(emptyList<Rubrique>()) { faites, onglet ->
                val derniere = faites.lastOrNull()
                if (onglet.rubrique != null && derniere?.nom == onglet.rubrique) {
                    faites.dropLast(1) + derniere.copy(onglets = derniere.onglets + onglet)
                } else {
                    faites + Rubrique(onglet.rubrique ?: onglet.libelle, listOf(onglet))
                }
            }
            return rubriques.takeIf { it.size > 1 }.orEmpty()
        }
    }
}

/**
 * La rangée des rubriques, au-dessus des onglets de celle qui est ouverte. Du texte souligné, et non des pastilles : les
 * onglets en sont partout dans l'app, et deux rangées pareilles ne diraient pas laquelle commande l'autre.
 */
@Composable
internal fun BarreRubriques(rubriques: List<Rubrique>, ouverte: Rubrique, marges: PaddingValues, choisir: (Rubrique) -> Unit) {
    val couleurs = LocalCouleurs.current
    RangeeDefilante(Modifier.selectableGroup(), marges) {
        rubriques.forEach { rubrique ->
            val retenue = rubrique == ouverte
            Text(
                rubrique.nom,
                Modifier
                    .retenueDansLaRangee(retenue, rubrique.nom)
                    .testTag(ReperesOnglets.rubrique(rubrique.nom))
                    .selectable(selected = retenue, role = Role.Tab) { choisir(rubrique) }
                    .drawBehind {
                        if (!retenue) return@drawBehind
                        val trait = TRAIT.toPx()
                        drawRoundRect(couleurs.primary, Offset(0f, size.height - trait), Size(size.width, trait), CornerRadius(trait / 2))
                    }
                    .heightIn(min = Mise.cible)
                    .wrapContentHeight()
                    .padding(horizontal = 6.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (retenue) FontWeight.SemiBold else FontWeight.Medium,
                color = if (retenue) couleurs.text else couleurs.textMuted,
                maxLines = 1,
            )
        }
    }
}

private val TRAIT = 3.dp
