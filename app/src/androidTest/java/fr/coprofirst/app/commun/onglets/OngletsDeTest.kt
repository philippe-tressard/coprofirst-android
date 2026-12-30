// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import androidx.compose.ui.test.junit4.ComposeTestRule
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.navigation.OngletsDuSite

/** Ouvre un onglet d'une page rangée en rubriques (#809) : sa rubrique d'abord, puis lui ; « Sur le site » est la sienne. */
fun ComposeTestRule.toucherLOnglet(id: String, page: String = "espace-cs") {
    if (id == OngletsSurLeSite.ID) {
        toucherTag(ReperesOnglets.rubrique("Sur le site"))
        return
    }
    val onglet = OngletsDuSite.parPage.getValue(page).first { it.id == id }
    onglet.rubrique?.let { toucherTag(ReperesOnglets.rubrique(it)) }
    toucherTag(ReperesOnglets.onglet(id))
}
