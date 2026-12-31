// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.largeurDeLecture
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.SqueletteEstompe

/**
 * La liste paresseuse d'un onglet dont la liste croît avec la résidence (#539) — les comptes, le
 * parc des accès —, comme le `LazyVStack` de l'iOS : seules les lignes visibles se composent.
 * L'onglet s'inscrit dans `PageAOnglets.enListe` ; le cadre ne le fait alors plus défiler et lui
 * remet sa barre d'onglets et son descriptif (`ContexteOnglet.entete`), qui ouvrent la liste et
 * défilent avec elle. Chaque état de l'onglet (squelette, erreur, contenu) en est un élément :
 * la barre reste là pour changer d'onglet.
 *
 * Une ligne qui sort de l'écran perd son état : ce qui doit survivre (un envoi, un choix) vit
 * au-dessus de la liste, et chaque ligne a sa clé (`lignesDOnglet`).
 */
@Composable
fun ListeDOnglet(
    contexte: ContexteOnglet,
    espacement: Dp = 10.dp,
    /** Pour amener une ligne à l'écran ; l'en-tête est la ligne 0. */
    etat: LazyListState = rememberLazyListState(),
    contenu: LazyListScope.() -> Unit,
) = ListeDOnglet(contexte.entete, espacement, etat, contenu)

/** La même, pour une page qui garde sa mise en page (Mes lots & accès) et compose son en-tête (`EnteteDeListe`). */
@Composable
fun ListeDOnglet(
    entete: (@Composable () -> Unit)?,
    espacement: Dp = 10.dp,
    etat: LazyListState = rememberLazyListState(),
    contenu: LazyListScope.() -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = etat,
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(espacement),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // L'en-tête finit 12 dp au-dessus du premier bloc, comme dans le cadre ordinaire, quel que soit l'espacement.
        entete?.let { tete ->
            item(key = "entete") {
                Column(Modifier.largeurDeLecture().fillMaxWidth()) {
                    tete()
                    Spacer(Modifier.height((ECART_SOUS_ENTETE - espacement).coerceAtLeast(0.dp)))
                }
            }
        }
        contenu()
    }
}

/**
 * L'état d'une liste qu'on quitte pour y revenir (`ContexteOnglet.visiter`, #660) : le temps que son contenu se relise, elle est trop
 * courte pour la position gardée, et repartirait du haut. `prete` : tout ce qui l'allonge est lu.
 */
@Composable
fun rememberListeRetrouvee(prete: Boolean): LazyListState {
    val liste = rememberLazyListState()
    var rang by rememberSaveable { mutableIntStateOf(0) }
    var decalage by rememberSaveable { mutableIntStateOf(0) }
    if (prete) {
        LaunchedEffect(liste) {
            if (rang != liste.firstVisibleItemIndex || decalage != liste.firstVisibleItemScrollOffset) liste.scrollToItem(rang, decalage)
            snapshotFlow { liste.firstVisibleItemIndex to liste.firstVisibleItemScrollOffset }.collect { (premier, reste) ->
                rang = premier
                decalage = reste
            }
        }
    }
    return liste
}

/** Un bloc de la liste (filtres, état vide, renvoi au site), dans la largeur de lecture et les marges du cadre. */
fun LazyListScope.blocDOnglet(cle: String, contenu: @Composable () -> Unit) =
    item(key = cle) { DansLesMarges(Modifier.animateItem(), contenu) }

/** Les lignes de la liste, une par élément, chacune à sa clé. */
fun <T> LazyListScope.lignesDOnglet(liste: List<T>, cle: (T) -> Any, ligne: @Composable (T) -> Unit) =
    items(liste, key = cle) { element -> DansLesMarges(Modifier.animateItem()) { ligne(element) } }

/** Un chargement en éléments de liste : le squelette estompé, l'erreur et « Réessayer », puis le contenu. `cle` : quand l'onglet en a plusieurs. */
fun <T> LazyListScope.chargementDOnglet(
    chargeur: Chargeur<T>,
    squelette: @Composable () -> Unit,
    cle: String = "",
    contenu: LazyListScope.(T) -> Unit,
) {
    when (val etat = chargeur.etat) {
        EtatChargement.EnCours -> blocDOnglet("chargement$cle") { SqueletteEstompe(squelette) }
        is EtatChargement.Echec -> blocDOnglet("erreur$cle") { MessageErreur(etat.erreur, reessayer = chargeur::reessayer) }
        is EtatChargement.Pret -> contenu(etat.valeur)
    }
}

/** Un filtre change les lignes : elles glissent et s'estompent, comme le `animateContentSize` d'une colonne. */
@Composable
private fun DansLesMarges(modifier: Modifier, contenu: @Composable () -> Unit) {
    Box(modifier.largeurDeLecture().fillMaxWidth().padding(horizontal = Mise.marge)) { contenu() }
}

private val ECART_SOUS_ENTETE = 12.dp
