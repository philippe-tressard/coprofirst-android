// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.texte

/** Une saisie vide part à `null` — le site fait de même. */
fun String.nulSiVide(): String? = trim().ifEmpty { null }
