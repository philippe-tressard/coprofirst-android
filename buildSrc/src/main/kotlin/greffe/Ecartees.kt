// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package greffe

/**
 * Les routes du plancher que le client ne compile pas : `ECARTEES` de contrat/plancher.env (#747). Chacune doit être au
 * plancher et entièrement dépréciée — écarter une route vivante cacherait un besoin —, et aucune route dépréciée ne reste
 * hors de la liste : oubliée à une montée, elle serait compilée, et le serveur la retiendrait. Une route appelée ne se
 * compile plus sans elle : le build le dit. Éprouvé par `EcarteesTest` (client-api).
 */
fun ecarter(chemins: List<String>, routes: MutableMap<String, Any?>) {
    for (chemin in chemins) {
        val route = requireNotNull(routes[chemin] as? Map<*, *>) { "ECARTEES : $chemin n'est plus au plancher — le retirer de la liste" }
        require(vivantes(route).isEmpty()) { "ECARTEES : $chemin n'est pas déprécié (${vivantes(route)})" }
        routes -= chemin
    }
    val oubliees = routes.filterValues { it is Map<*, *> && vivantes(it).isEmpty() }.keys
    require(oubliees.isEmpty()) { "ECARTEES : $oubliees, dépréciées au plancher, seraient compilées — les ajouter à la liste" }
}

/** Les méthodes d'une route qui ne sont pas dépréciées. */
private fun vivantes(route: Map<*, *>) = route.filterValues { it is Map<*, *> && it["deprecated"] != true }.keys
