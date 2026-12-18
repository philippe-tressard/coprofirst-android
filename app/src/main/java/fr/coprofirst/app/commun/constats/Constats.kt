// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.constats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.Constat
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.LibelleTeinte
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.Separateur

/**
 * Un constat servi (`Constat`) : son code, sa gravité, son message (servi dans la langue de la
 * requête, affiché tel quel) et ce qu'il cite — des numéros de lot, et les objets sans lot
 * (« télécommande TC-0003 », servis rédigés dans la langue de la requête : contrat 3.15.0, #609).
 */
data class ConstatServi(
    val code: String,
    val gravite: String,
    val message: String,
    val lots: List<String> = emptyList(),
    val objets: List<String> = emptyList(),
)

/**
 * Le constat servi, lu du client généré. `objets` est greffé au-dessus du plancher, sans porte :
 * une installation plus ancienne ne le sert pas, il se lit vide (#609).
 */
fun Constat.lu() = ConstatServi(code, gravite, message, lots.orEmpty(), objets.orEmpty())

/**
 * Ce qu'un constat cite, comme le site (`ConstatsLots.svelte`) : « Lots 110, 112 · télécommande
 * TC-0003 ». `lots` est la phrase des lots (« Lot » ne précède que des numéros de lot), les objets
 * sans lot la suivent, ou paraissent seuls ; rien, s'il ne cite rien.
 */
fun citation(lots: String?, objets: List<String>): String? =
    listOfNotNull(lots, objets.takeIf { it.isNotEmpty() }?.joinToString(", ")).joinToString(Separateur.point).ifEmpty { null }

/**
 * La gravité d'un constat et son ordre, lus dans la table GÉNÉRÉE (`TablesConstats`), communs à
 * « Mes lots & accès » et à l'Espace CS. Une gravité inconnue se dit par la phrase de repli
 * (`ReplisServis`, #430), et se range en dernier.
 */
object LibellesConstats {
    fun gravite(code: String): LibelleTeinte = TablesConstats.gravites[code] ?: LibelleTeinte.brut(ReplisServis.VALEUR)

    /** Ce qui bloque d'abord (`ConstatsLots.svelte`). */
    fun ordonner(constats: List<ConstatServi>): List<ConstatServi> = constats.sortedBy { c ->
        TablesConstats.gravites.keys.indexOf(c.gravite).takeIf { it >= 0 } ?: Int.MAX_VALUE
    }
}

/**
 * Des constats (`ConstatsLots.svelte`), ce qui bloque d'abord : la gravité en pastille, le
 * message, puis ce qu'il cite (« Lot 12 », « Lots 12, 21 · badge V-0001 », `citation`). Tout ce
 * qu'il cite, comme l'iOS (`ConstatsDuLot`, `avecLots`) : le site s'arrête à douze puis compte les
 * autres ; sur un téléphone, la liste du parc n'est pas sous les yeux pour retrouver les autres.
 */
@Composable
fun ListeDeConstats(constats: List<ConstatServi>, modifier: Modifier = Modifier) {
    val c = LocalCouleurs.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LibellesConstats.ordonner(constats).forEach { constat ->
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PastilleTeinte(LibellesConstats.gravite(constat.gravite), compacte = true)
                Text(constat.message, style = MaterialTheme.typography.bodyMedium, color = c.text)
                val lots = constat.lots.takeIf { it.isNotEmpty() }?.let {
                    pluralStringResource(R.plurals.constats_lots, it.size, it.joinToString(", "))
                }
                citation(lots, constat.objets)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.textMuted) }
            }
        }
    }
}
