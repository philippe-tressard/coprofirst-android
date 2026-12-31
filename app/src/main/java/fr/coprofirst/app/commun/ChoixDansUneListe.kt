// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.Typo
import fr.coprofirst.app.commun.texte.Recherche

/**
 * Une ligne du choix : ce qui s'affiche, et ce que la recherche lit de plus. 🔒 `aussi` se MONTRE quand deux lignes ont le même
 * texte (#818) : un courriel n'y va que dans une liste que le conseil est seul à ouvrir.
 */
data class OptionDeListe(val id: Int, val texte: String, val aussi: String? = null)

/** Les mots et les repères d'une liste : `vide`, la ligne qui défait le choix, montrée aussi tant que rien n'est choisi. */
class MotsDeListe(val vide: String, val rechercher: String, val aucun: String, val repereRecherche: String, val repere: (Int) -> String)

/**
 * Le choix d'un élément dans une longue liste — une personne, un prestataire — (le `Picker` « navigationLink » de l'iOS) : le
 * champ montre ce qui est choisi, ou `mots.vide` ; un toucher ouvre la liste en plein écran, `mots.vide` en tête pour défaire
 * le choix.
 *
 * ⚠️ Divergence déclarée : la liste a une recherche (`ChampRecherche`), que l'iOS n'a pas —
 * une résidence compte des centaines de comptes, et un menu déroulant d'Android ne se
 * parcourt pas comme la liste poussée de l'iOS. Deux homonymes y montrent leur courriel (`OptionDeListe.aussi`), que ni le
 * site ni l'iOS ne montrent.
 */
@Composable
fun ChoixDansUneListe(libelle: String, options: List<OptionDeListe>, choisi: Int?, repere: String, mots: MotsDeListe, choisir: (Int?) -> Unit) {
    var ouvert by remember { mutableStateOf(false) }
    val couleurs = LocalCouleurs.current
    val homonymes = remember(options) { options.homonymes() }
    val option = options.firstOrNull { it.id == choisi }
    val retenu = option?.texte
    Carte(Modifier.testTag(repere), ouvrir = { ouvert = true }, action = mots.vide) {
        Libelle(libelle)
        Text(
            retenu ?: mots.vide,
            style = MaterialTheme.typography.bodyLarge,
            color = if (retenu == null) couleurs.textMuted else couleurs.text,
        )
        option?.takeIf { it.id in homonymes }?.aussi?.let { Note(it) }
    }
    if (ouvert) {
        ListePleine(libelle, options, homonymes, choisi, mots, fermer = { ouvert = false }) {
            choisir(it)
            ouvert = false
        }
    }
}

/** Celles dont le texte ne suffit pas : une autre a le même, à la casse et aux accents près. */
private fun List<OptionDeListe>.homonymes(): Set<Int> =
    groupBy { Recherche.replier(it.texte) }.values.filter { it.size > 1 }.flatten().mapTo(mutableSetOf()) { it.id }

@Composable
private fun ListePleine(
    titre: String,
    options: List<OptionDeListe>,
    homonymes: Set<Int>,
    choisi: Int?,
    mots: MotsDeListe,
    fermer: () -> Unit,
    choisir: (Int?) -> Unit,
) {
    var recherche by remember { mutableStateOf("") }
    val couleurs = LocalCouleurs.current
    val retenus = options.filter { Recherche.contientTousLesMots(listOf(it.texte, it.aussi), recherche) }
    Dialog(onDismissRequest = fermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(couleurs.bg).imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = Mise.marge, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(titre, style = Typo.titre(), color = couleurs.text, modifier = Modifier.weight(1f).semantics { heading() })
                IconButton(onClick = fermer) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.annuler)) }
            }
            ChampRecherche(
                recherche,
                { recherche = it },
                mots.rechercher,
                mots.repereRecherche,
                Modifier.padding(horizontal = Mise.marge, vertical = 8.dp),
            )
            LazyColumn(
                contentPadding = PaddingValues(horizontal = Mise.marge, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "aucun") { Ligne(mots.vide, null, choisi == null, null) { choisir(null) } }
                if (retenus.isEmpty()) item(key = "vide") { EtatVide(mots.aucun) }
                items(retenus, key = { it.id }) { option ->
                    Ligne(option.texte, option.aussi.takeIf { option.id in homonymes }, option.id == choisi, mots.repere(option.id)) { choisir(option.id) }
                }
            }
        }
    }
}

/** Une ligne de la liste : le nom et l'adresse, ce qui la distingue d'un homonyme, et une coche sur celle qui est choisie. */
@Composable
private fun Ligne(texte: String, distinction: String?, retenue: Boolean, repere: String?, choisir: () -> Unit) {
    val couleurs = LocalCouleurs.current
    Carte(if (repere == null) Modifier else Modifier.testTag(repere), ouvrir = choisir) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(texte, style = MaterialTheme.typography.bodyLarge, color = couleurs.text)
                distinction?.let { Note(it) }
            }
            if (retenue) Icon(Icons.Filled.Check, contentDescription = null, tint = couleurs.primary)
        }
    }
}
