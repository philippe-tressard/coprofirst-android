// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.content.Context

/** La version de l'app (« 0.8.13 »), déduite au build. */
fun versionInstallee(contexte: Context): String? =
    runCatching { contexte.packageManager.getPackageInfo(contexte.packageName, 0).versionName }.getOrNull()
