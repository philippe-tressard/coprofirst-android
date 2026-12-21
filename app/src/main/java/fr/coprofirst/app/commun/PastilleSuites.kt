// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Pictogrammes
import fr.coprofirst.app.charte.TracesDuSite
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.phraseEnGras

/**
 * Le nombre de suites d'un dossier, sur sa carte repliée (coprofirst#3853, arbitrage n° 95 du site,
 * maquette B « Gouttière » : `SuitesGouttiere.svelte`) : l'horloge, le nombre en gras, le mot accordé,
 * sur une ligne, dans la teinte de la carte. La même pastille au Fil (`CarteDuFil`, sous l'échéance)
 * et dans Dossiers (`CarteAffaire`, sur la ligne de la date) — au téléphone, la gouttière du site est
 * cette ligne.
 *
 * Le nombre n'est PAS compté ici : le serveur le sert pour ce lecteur (`nombre_suites` d'un dossier,
 * `meta.affaire.nombre_suites` au fil), hors synthèse et sans les auteurs masqués. Zéro suite, ou une
 * installation qui ne le sert pas encore : rien n'est rendu. Le lecteur d'écran l'entend par la phrase
 * de la carte (`suitesEnClair`), la pastille elle-même ne dit rien de plus.
 */
@Composable
fun PastilleSuites(nombre: Int, teinte: Color, modifier: Modifier = Modifier) {
    if (nombre <= 0) return
    val chiffre = FormatsDuSite.nombre(nombre)
    val phrase = pluralStringResource(R.plurals.affaires_fil_suites, nombre, chiffre)
    Row(
        modifier
            .background(teinte.copy(alpha = FOND), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Le tracé publié par le site (`clock`, Lucide), l'équivalent de Material s'il manque.
        Icon(TracesDuSite.icone("clock") ?: Pictogrammes.icone("clock"), contentDescription = null, tint = teinte, modifier = Modifier.size(12.dp))
        Text(
            phraseEnGras(phrase, chiffre),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            color = teinte,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Ce que le lecteur d'écran entend de la pastille, dans la phrase de la carte : « 3 suites » ; `null` à zéro. */
@Composable
fun suitesEnClair(nombre: Int): String? =
    if (nombre <= 0) null else pluralStringResource(R.plurals.affaires_fil_suites, nombre, FormatsDuSite.nombre(nombre))

/** Le fond de la pastille : la teinte de la carte à 10 % (`color-mix(… 10%, transparent)` du site). */
private const val FOND = 0.10f
