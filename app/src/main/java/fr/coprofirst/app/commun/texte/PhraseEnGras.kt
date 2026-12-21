// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.texte

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Une phrase d'UNE ressource dont la valeur insérée se montre en gras (`PhraseBalisee.svelte` du
 * site) : la phrase reste entière (#565), seule la graisse de la valeur change — sa dernière
 * occurrence, celle que le modèle a reçue en paramètre. `couleur` : la teinte de la valeur, si la
 * phrase est en sourd. Valeur vide ou absente de la phrase : la phrase telle quelle.
 */
fun phraseEnGras(phrase: String, valeur: String, couleur: Color = Color.Unspecified): AnnotatedString {
    val debut = if (valeur.isEmpty()) -1 else phrase.lastIndexOf(valeur)
    if (debut < 0) return AnnotatedString(phrase)
    return buildAnnotatedString {
        append(phrase)
        addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = couleur), debut, debut + valeur.length)
    }
}

/**
 * L'autre sens : le LIBELLÉ est en gras, la valeur servie qui le suit non (`<strong>Ce qui a manqué —</strong>
 * {remarque}` du site). Le libellé garde son espace de fin ; la valeur n'est jamais recopiée dans une ressource.
 */
fun libelleEnGras(libelle: String, valeur: String): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(libelle) }
    append(valeur)
}
