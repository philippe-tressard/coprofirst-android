// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.charte.Mise

/** La hauteur des boutons d'action : au-delà des 48 dp tactiles, confortable au pouce. */
private val HAUTEUR_BOUTON = 52.dp

/**
 * Le bouton principal d'un écran, comme le `.plein` de l'iOS : fond `primaryPlein`,
 * texte `surPlein`, toute la largeur. Pendant `enCours`, l'attente s'affiche à côté du
 * libellé, et le bouton garde sa taille.
 */
@Composable
fun BoutonPlein(
    @StringRes libelle: Int,
    modifier: Modifier = Modifier,
    actif: Boolean = true,
    enCours: Boolean = false,
    onClick: () -> Unit,
) = BoutonPlein(stringResource(libelle), modifier, actif, enCours, onClick)

/** Le même, d'un libellé composé (« Reclasser en « Panne » ») : une ressource à paramètre, déjà lue. */
@Composable
fun BoutonPlein(
    libelle: String,
    modifier: Modifier = Modifier,
    actif: Boolean = true,
    enCours: Boolean = false,
    onClick: () -> Unit,
) {
    Plein(
        libelle,
        LocalCouleurs.current.primaryPlein,
        modifier.fillMaxWidth().heightIn(min = HAUTEUR_BOUTON),
        actif,
        enCours,
        icone = null,
        onClick,
    )
}

/**
 * Le bouton plein d'un geste DÉFINITIF (supprimer), comme le `Button(role: .destructive)`
 * plein de l'iOS : fond `dangerPlein`, texte `surPlein`, `icone` avant le libellé (la
 * corbeille). À la largeur de son libellé : l'écran le place (l'iOS le cale à droite d'une
 * barre) ; `Modifier.fillMaxWidth()` lui donne toute la largeur. `enCours` : l'attente du principal.
 */
@Composable
fun BoutonPleinDestructif(
    libelle: String,
    modifier: Modifier = Modifier,
    actif: Boolean = true,
    enCours: Boolean = false,
    icone: ImageVector? = null,
    onClick: () -> Unit,
) {
    Plein(libelle, LocalCouleurs.current.dangerPlein, modifier.heightIn(min = Mise.cible), actif, enCours, icone, onClick)
}

/**
 * LE bouton plein : le SEUL `Button` de Material de l'app (verifier-depot.sh) — un `Button`
 * ailleurs reprendrait les couleurs par défaut, illisibles au sombre. Le texte est `surPlein`
 * sur le `fond` de la charte que chaque variante choisit.
 */
@Composable
private fun Plein(
    libelle: String,
    fond: Color,
    modifier: Modifier,
    actif: Boolean,
    enCours: Boolean,
    icone: ImageVector?,
    onClick: () -> Unit,
) {
    val surPlein = LocalCouleurs.current.surPlein
    Button(
        onClick = onClick,
        enabled = actif && !enCours,
        colors = ButtonDefaults.buttonColors(containerColor = fond, contentColor = surPlein),
        modifier = modifier,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (enCours) {
                MarqueAttente(surPlein)
            } else if (icone != null) {
                Icon(icone, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Text(libelle)
        }
    }
}

/** LA marque d'attente d'un bouton, la même pour l'assistant du règlement et pour un PDF qui se compose (#721). */
@Composable
private fun MarqueAttente(couleur: Color) = CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = couleur)

/**
 * Le bouton secondaire (`.contour` de l'iOS), même gabarit que le principal ; `actif` l'éteint le
 * temps d'un envoi, comme le principal. `enCours` : l'attente du principal, à la couleur de l'action.
 * `retenu` : le choix donné, coché et en gras (#757) — l'écran le dit au lecteur d'écran (`selected`).
 */
@Composable
fun BoutonContour(
    @StringRes libelle: Int,
    modifier: Modifier = Modifier,
    actif: Boolean = true,
    enCours: Boolean = false,
    retenu: Boolean = false,
    onClick: () -> Unit,
) = BoutonContour(stringResource(libelle), modifier, actif, enCours, retenu, onClick)

/** Le même, d'un libellé composé (« Exporter 🏷️ Badge Vigik ») : une ressource à paramètre, déjà lue. */
@Composable
fun BoutonContour(
    libelle: String,
    modifier: Modifier = Modifier,
    actif: Boolean = true,
    enCours: Boolean = false,
    retenu: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = actif && !enCours,
        modifier = modifier.fillMaxWidth().heightIn(min = HAUTEUR_BOUTON),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (enCours) MarqueAttente(LocalCouleurs.current.primary)
            if (retenu) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(libelle, fontWeight = if (retenu) FontWeight.Bold else null)
        }
    }
}

/**
 * Un geste d'une carte, à la largeur de son libellé : plein s'il est LE geste attendu (`principal`, un seul par carte), bordé
 * sinon. `enCours` : l'attente du principal, là où l'on vient de toucher.
 */
@Composable
fun BoutonDeCarte(
    @StringRes libelle: Int,
    modifier: Modifier = Modifier,
    principal: Boolean = false,
    actif: Boolean = true,
    enCours: Boolean = false,
    onClick: () -> Unit,
) {
    val texte = stringResource(libelle)
    if (principal) {
        Plein(texte, LocalCouleurs.current.primaryPlein, modifier.heightIn(min = Mise.cible), actif, enCours, icone = null, onClick)
        return
    }
    OutlinedButton(onClick = onClick, enabled = actif && !enCours, modifier = modifier.heightIn(min = Mise.cible)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (enCours) MarqueAttente(LocalCouleurs.current.primary)
            Text(texte)
        }
    }
}
