// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.texte

/**
 * Un courriel est bâti de tableaux, que le texte riche du site n'a pas (`BalisesDuSite`) : chaque rangée devient une ligne, ses cases
 * séparées d'une espace — sinon le stock entier se lirait d'une traite (#812). Le reste passe par `TexteDuSite`, liste blanche comprise.
 */
fun lignesDuCourriel(html: String): String = html.replace(RANGEE) { "<${it.groupValues[1]}div>" }

private val RANGEE = Regex("""<(/?)tr\b[^>]*>""", RegexOption.IGNORE_CASE)
