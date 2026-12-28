// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import fr.coprofirst.api.modeles.IdentiteLue
import fr.coprofirst.api.modeles.MoyenDesigne
import fr.coprofirst.api.modeles.PasskeyLue
import java.time.Instant

/** Une passkey, ou un compte Google ou Apple lié : ce qui ouvre le compte sans son mot de passe (#758). `nom` est servi. */
data class MoyenDEntree(val genre: Genre, val id: Int, val nom: String, val utiliseLe: Instant?) {
    enum class Genre(val code: String) { Passkey("passkey"), Compte("identite") }

    /** Une passkey et un compte lié peuvent porter le même numéro : la clé dit les deux. */
    val cle: String get() = "${genre.code}-$id"
}

internal fun PasskeyLue.lu() = MoyenDEntree(MoyenDEntree.Genre.Passkey, id, nom, utiliseeLe?.toInstant())

internal fun IdentiteLue.lu() = MoyenDEntree(MoyenDEntree.Genre.Compte, id, nom, utiliseeLe?.toInstant())

internal fun MoyenDEntree.designe() = MoyenDesigne(
    when (genre) {
        MoyenDEntree.Genre.Passkey -> MoyenDesigne.Genre.PASSKEY
        MoyenDEntree.Genre.Compte -> MoyenDesigne.Genre.IDENTITE
    },
    id,
)
