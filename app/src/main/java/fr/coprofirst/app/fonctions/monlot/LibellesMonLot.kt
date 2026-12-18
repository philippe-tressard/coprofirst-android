// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.app.commun.LibelleTeinte
import fr.coprofirst.app.commun.texte.ReplisServis

/**
 * Les libellés de « Mes lots & accès », ceux des tables GÉNÉRÉES (`TablesMonLot`, #74).
 * Une valeur inconnue
 * se dit par la phrase de repli (`ReplisServis`, #430), jamais par son code. Ceux d'un accès (type, état) sont
 * communs : `LibellesAcces` (commun/acces), comme la gravité d'un constat : `LibellesConstats` (commun/constats).
 */
object LibellesMonLot {
    fun statutBail(code: String): LibelleTeinte = TablesMonLot.statutsBail[code] ?: LibelleTeinte.brut(ReplisServis.ETAT)
    fun statutObjet(code: String): LibelleTeinte = TablesMonLot.statutsObjet[code] ?: LibelleTeinte.brut(ReplisServis.ETAT)
    fun typeObjet(code: String): String = TablesMonLot.typesObjet[code] ?: ReplisServis.TYPE
}

