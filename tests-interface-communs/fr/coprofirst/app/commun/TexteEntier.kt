// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse

/**
 * Le nombre de lignes du texte de ce nœud, une fois PROUVÉ qu'il se lit en entier (#413, #419) :
 * aucune ligne ellipsée, la dernière finit au dernier caractère, rien de coupé en hauteur.
 * `TextLayoutResult.hasVisualOverflow` ne convient pas : un texte plus court que sa ligne le lève
 * à tort (917 px de texte dans un paragraphe de 954). `contexte` nomme le cas dans les messages.
 */
fun SemanticsNodeInteraction.lignesDuTexteEntier(texte: String, contexte: String): Int {
    val mises = mutableListOf<TextLayoutResult>()
    fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(mises)
    val mise = mises.single()
    val derniere = mise.lineCount - 1
    val detail = "$contexte, ${mise.lineCount} ligne(s), fin ${mise.getLineEnd(derniere)}/${texte.length}"
    assertFalse("« $texte » jamais ellipsé ($detail)", (0..derniere).any { mise.isLineEllipsized(it) })
    assertEquals("« $texte » entier ($detail)", texte.length, mise.getLineEnd(derniere))
    assertFalse("« $texte » jamais coupé en hauteur ($detail)", mise.didOverflowHeight)
    return mise.lineCount
}
