// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.charte.Mise

/**
 * Une section groupée, comme une `Section` de l'iOS (#138) : son libellé (un intitulé pour le
 * lecteur d'écran), sa carte, sa note dessous, à la marge de l'écran — `enRetrait = false` dans
 * une page déjà en retrait. Profil, À propos, la feuille « Résidences ». Le titre, la carte et la
 * note partagent les mêmes bords, gauche et droit (#797).
 */
@Composable
fun Section(
    titre: String?,
    modifier: Modifier = Modifier,
    note: String? = null,
    enRetrait: Boolean = true,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    val marge = if (enRetrait) Modifier.padding(horizontal = Mise.marge) else Modifier
    Column(modifier.fillMaxWidth().then(marge), verticalArrangement = Arrangement.spacedBy(Mise.proche)) {
        if (titre != null) Libelle(titre, Modifier.semantics { heading() })
        Carte(contenu = contenu)
        if (note != null) Note(note)
    }
}

/** Une phrase discrète, sous une section ou dans une carte ; `fort` : en gras, l'état qu'elle porte. */
@Composable
fun Note(texte: String, modifier: Modifier = Modifier, couleur: Color = LocalCouleurs.current.textMuted, fort: Boolean = false) =
    Text(texte, style = MaterialTheme.typography.bodySmall, color = couleur, fontWeight = if (fort) FontWeight.SemiBold else null, modifier = modifier)

/** Le nom d'une personne, d'une résidence, d'un appareil, en tête de sa carte (`.headline` de l'iOS). */
@Composable
fun Nom(nom: String, modifier: Modifier = Modifier) =
    Text(nom, style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text, modifier = modifier)

/** Ce qui précise un nom, juste dessous : une adresse, un état (`.subheadline` sourd de l'iOS). */
@Composable
fun Precision(texte: String, modifier: Modifier = Modifier) =
    Text(texte, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted, modifier = modifier)

/** Le texte courant d'une carte : une phrase à lire, le libellé d'une case (`.body` de l'iOS). */
@Composable
fun TexteCourant(texte: String, modifier: Modifier = Modifier) =
    Text(texte, style = MaterialTheme.typography.bodyLarge, color = LocalCouleurs.current.text, modifier = modifier)

/**
 * Une valeur et son libellé (`LabeledContent` de l'iOS) : le libellé au bord gauche, la valeur au bord
 * droit ; la valeur passe dessous, à gauche, quand la place manque — jamais un mot coupé en lettres (#797).
 */
@Composable
fun LigneValeur(libelle: String, valeur: String, modifier: Modifier = Modifier) {
    AuxDeuxBords(modifier.heightIn(min = Mise.cible).semantics(mergeDescendants = true) {}.padding(vertical = Mise.serre)) {
        TexteCourant(libelle, Modifier.padding(end = Mise.ecart))
        SelectionContainer { Text(valeur, style = MaterialTheme.typography.bodyLarge, color = LocalCouleurs.current.textMuted) }
    }
}

/**
 * Deux éléments, l'un au bord gauche, l'autre au bord droit ; le second passe dessous, à gauche, quand la
 * place manque (#797, #799). `ecart` : ce qui les sépare quand ils sont l'un sous l'autre.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuxDeuxBords(modifier: Modifier = Modifier, ecart: Dp = 0.dp, contenu: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(ecart, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { contenu() }
}
