// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

/**
 * Les routes du plancher que le client ne compile pas : `ECARTEES` de contrat/plancher.env (#747). Chacune doit être au
 * plancher et entièrement dépréciée — écarter une route vivante cacherait un besoin. Une route appelée ne se compile plus
 * sans elle : le build le dit. Éprouvé par `EcarteesTest` (client-api).
 */
fun ecarter(chemins: List<String>, routes: MutableMap<String, Any?>) = chemins.forEach { chemin ->
    val route = requireNotNull(routes[chemin] as? Map<*, *>) { "ECARTEES : $chemin n'est plus au plancher — le retirer de la liste" }
    val vivantes = route.filterValues { it is Map<*, *> && it["deprecated"] != true }.keys
    require(vivantes.isEmpty()) { "ECARTEES : $chemin n'est pas déprécié ($vivantes)" }
    routes -= chemin
}
