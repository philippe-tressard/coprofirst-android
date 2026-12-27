// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.texte

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.withStyle

/**
 * Ce texte, DÉCLARÉ dans sa langue (`fr`, `en`), comme `lang="fr"` au site : le lecteur d'écran d'une interface
 * anglaise lit en français un texte juridique resté en français (#752). `null` : la langue de l'interface, rien à dire.
 */
fun AnnotatedString.enLangue(langue: String?): AnnotatedString =
    if (langue == null) this else buildAnnotatedString { withStyle(SpanStyle(localeList = LocaleList(langue))) { append(this@enLangue) } }
