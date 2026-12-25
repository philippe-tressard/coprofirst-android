// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import fr.coprofirst.app.commun.texte.Recherche

/** La résidence vue d'en haut : ses parcelles et ses bâtiments, à l'échelle. */
data class ResidenceDessinee(val cadre: Vue, val parcelles: List<Forme>, val batiments: List<BatimentDessine>, val source: String)

data class BatimentDessine(val points: Forme, val centre: PointPlan, val libelle: String?)

/** Un lot de la coupe : sa porte ou sa place (`usage`) si elle est connue, sinon son numéro d'acte. */
data class CaseDeLot(
    val id: Int,
    val numero: String,
    val usage: String?,
    val nature: String,
    val nom: String,
    val nomCourant: String?,
    /** Les photos de la place (coprofirst#3856), au conseil seulement comme toute la coupe. */
    val photos: List<String> = emptyList(),
) {
    /** « 214 », « parking 12 » : le numéro, la porte, la place ou le nom répondent. */
    fun repondA(recherche: String): Boolean = Recherche.contientTousLesMots(listOf(numero, usage, nom), recherche)
}

/** Un étage d'un bâtiment, ou ce que dessert une circulation d'un sous-sol ; `libelle` vide : non renseigné. */
data class RangeeDeCoupe(val libelle: String, val lots: List<CaseDeLot>)

data class BlocDeCoupe(val cle: String, val libelle: String, val rangees: List<RangeeDeCoupe>, val photos: List<String> = emptyList())

/** Le schéma en coupe : les bâtiments étage par étage, les sous-sols par circulation, puis ce que rien ne situe. */
data class Coupe(val batiments: List<BlocDeCoupe>, val sousSols: List<BlocDeCoupe>, val nonSitues: List<CaseDeLot>) {
    val lots: List<CaseDeLot> get() = (batiments + sousSols).flatMap { bloc -> bloc.rangees.flatMap { it.lots } } + nonSitues
}
