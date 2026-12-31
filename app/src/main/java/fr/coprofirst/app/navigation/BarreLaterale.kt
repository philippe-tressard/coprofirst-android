// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.Orientation
import fr.coprofirst.app.commun.miseenpage.PanneauDeColonne

/**
 * Comment la résidence se navigue (#69), comme l'iOS (`PresentationNavigation`, #221) : choisi
 * sur la LARGEUR disponible, jamais sur l'appareil — une tablette en multi-fenêtre étroite a la
 * barre du bas. Le seuil est celui du « grand écran » de l'orientation libre
 * (`Orientation.GRAND_ECRAN_DP`, lot 1). Un pli vertical qui traverse la fenêtre (un pliable
 * déplié en livre, `Posture.enLivre`) fait le carnet (#242), quelle que soit la largeur.
 */
enum class PresentationNavigation {
    /** La barre du bas et « Plus » : le téléphone, une fenêtre étroite. */
    Barre,

    /** La barre latérale, toutes les pages : une fenêtre large. */
    Laterale,

    /** Le carnet : un pliable déplié en livre, les intercalaires sur la tranche droite (#242). */
    Carnet;

    companion object {
        fun pour(largeur: Dp, posture: Posture = Posture()): PresentationNavigation = when {
            posture.enLivre -> Carnet
            largeur >= Orientation.GRAND_ECRAN_DP.dp -> Laterale
            else -> Barre
        }
    }

    /**
     * La fiche d'une liste s'ouvre-t-elle À CÔTÉ d'elle ? (#69, coprofirst-ios#308) Le carnet,
     * toujours (une page de chaque côté du pli) ; la barre latérale, en PAYSAGE seulement — en
     * portrait (fenêtre plus haute que large), elle se pousse par-dessus la liste, la barre
     * latérale gardée ; la barre du bas, jamais. Décidé sur la forme de la fenêtre, jamais sur
     * l'appareil. La mesure est celle de la résidence, que le clavier ne réduit pas (aucun
     * `imePadding` au-dessus d'elle) : une saisie en portrait ne fait pas basculer la page.
     */
    fun ficheACote(largeur: Dp, hauteur: Dp): Boolean = when (this) {
        Carnet -> true
        Laterale -> largeur >= hauteur
        Barre -> false
    }
}

/**
 * La barre latérale d'une fenêtre large (`BarreLaterale` de l'iOS) : TOUTES les pages ouvertes au
 * compte, dans l'ordre servi (`pages_order`), puis Profil et À propos — les mêmes droits que la
 * barre du bas (`pagesOuvertes`). `ouverte` : la page affichée, dite sélectionnée.
 * Repères : `barre.<id>`, ceux de l'iOS.
 */
@Composable
internal fun BarreLaterale(pages: List<PageDeNavigation>, ouverte: String?, choisir: (String) -> Unit) {
    val couleurs = LocalCouleurs.current
    PermanentDrawerSheet(Modifier.width(LARGEUR), drawerContainerColor = couleurs.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 16.dp)) {
            val toutes = PagesDePlus.suivies(pages)
            toutes.forEachIndexed { rang, page ->
                // Profil et À propos, à part des pages de la résidence.
                if (rang == pages.size) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = couleurs.border)
                NavigationDrawerItem(
                    label = { Text(page.libelle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(PagesDePlus.icone(page), contentDescription = null) },
                    selected = page.id == ouverte,
                    onClick = { choisir(page.id) },
                    modifier = Modifier.testTag(ReperesNavigation.barre(page.id)),
                )
            }
        }
    }
}

/** La largeur de la barre latérale : les libellés du site y tiennent, la page garde le reste. */
private val LARGEUR = 260.dp

/**
 * Une fiche dans la colonne d'une fenêtre large (#69) : la page garde la barre du haut (son
 * titre, ses boutons, la cloche) ; la fiche pose dans SA colonne son titre et ce qu'elle
 * mettrait en barre (`barre`), comme `dansLaColonneDeFiche` de l'iOS. `aCote = false` : la fiche a
 * tout l'écran, et la barre du haut est la sienne ; son contenu garde sa place (#817).
 */
@Composable
internal fun FicheEnColonne(titre: String, barre: BarreDuHaut, aCote: Boolean, contenu: @Composable () -> Unit) {
    PanneauDeColonne(barre.titre ?: titre, barre.sousTitre, actions = { ActionsDeclarees(barre) }, entete = aCote) { contenu() }
}

/** Les repères des pages de la barre latérale et du carnet (#536). */
object ReperesNavigation {
    fun barre(id: String) = "barre.$id"
    fun carnet(id: String) = "carnet.$id"
}
