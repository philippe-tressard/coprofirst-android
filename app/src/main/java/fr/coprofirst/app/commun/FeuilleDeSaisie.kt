// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.Typo

/**
 * La feuille de saisie, écrite une fois (#530) : la feuille du bas sur le fond de l'app (`bg`,
 * comme `FeuillePleine`), une colonne qui défile — marge `Mise.marge`, 16 dp sous le pied,
 * `Mise.ecart` entre les champs —, le titre (annoncé comme titre), l'échec du dernier envoi, puis
 * ce que l'écran y pose : ses champs et son pied (`BoutonsFeuille` le plus souvent).
 *
 * Le clavier et la barre de navigation : les encarts que la feuille pose d'office
 * (`BottomSheetDefaults.windowInsets`, `safeDrawing` haut et bas, Material 3 1.5), qui les
 * consomme ; aucun `imePadding` ni `navigationBarsPadding` ici. Fermer (toucher hors de la
 * feuille, le retour) n'agit pas pendant un envoi (#504) ; `fermer` peut retenir la fermeture
 * (une saisie à abandonner). `actionTitre` : un geste posé à droite du titre. `piedFixe` : ce qui reste visible au bas de la
 * feuille pendant que le reste défile (les réponses d'une question longue sur un petit écran, coprofirst#4255).
 * `interruptible` (#798) : fermer pendant l'envoi l'arrête au lieu d'attendre — `fermer` s'en charge —, et l'écran dit
 * lui-même l'échec, près de ce qu'il concerne.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeuilleDeSaisie(
    envoi: Envoi,
    etat: SheetState,
    titre: String,
    fermer: () -> Unit,
    modifier: Modifier = Modifier,
    actionTitre: (@Composable () -> Unit)? = null,
    piedFixe: (@Composable () -> Unit)? = null,
    interruptible: Boolean = false,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    val couleurs = LocalCouleurs.current
    ModalBottomSheet(onDismissRequest = { if (interruptible || !envoi.enCours) fermer() }, sheetState = etat, containerColor = couleurs.bg) {
        Column(
            modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Mise.marge).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(Mise.ecart),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(titre, Modifier.weight(1f).semantics { heading() }, style = Typo.titre(), color = couleurs.text)
                actionTitre?.invoke()
            }
            if (!interruptible) AnimatedVisibility(visible = envoi.erreur != null) { envoi.erreur?.let { MessageErreur(it) } }
            contenu()
        }
        piedFixe?.let { Box(Modifier.fillMaxWidth().padding(horizontal = Mise.marge).padding(bottom = 16.dp)) { it() } }
    }
}
