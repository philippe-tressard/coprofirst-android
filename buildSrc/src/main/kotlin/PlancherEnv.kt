// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

import java.io.File

/**
 * Les clés de `contrat/plancher.env`, comme bash les lit (une valeur entre guillemets, sans eux) —
 * la seule lecture du build, que la greffe (#282) et la version logicielle du plancher (#485) partagent.
 */
fun lirePlancherEnv(fichier: File): Map<String, String> =
    fichier.readLines().filter { '=' in it && !it.trimStart().startsWith("#") }
        .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim().removeSurrounding("\"") }
