// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import fr.coprofirst.app.fonctions.profil.FixturesProfil

/** Une passkey et un compte lié inventés, au même numéro, à la forme de GET /auth/passkeys et GET /auth/identites (#758). */
object FixturesMoyens {
    /** GET /auth/passkeys → `[PasskeyLue]`. */
    const val PASSKEYS = """[{"id": 3, "nom": "Téléphone d'essai", "cree_le": "2026-10-02T09:00:00Z", "utilisee_le": "2026-12-20T18:30:00Z"}]"""

    /** GET /auth/identites → `[IdentiteLue]`. */
    const val IDENTITES = """[{"id": 3, "fournisseur": "google", "nom": "Google", "cree_le": "2026-11-02T09:00:00Z", "utilisee_le": null}]"""

    /** GET /auth/me après une réinitialisation : `moyens_a_revoir` dit s'il reste à répondre. */
    fun compte(aRevoir: Boolean) = FixturesProfil.MOI.replaceFirst("{", """{"moyens_a_revoir": $aRevoir, """)
}
