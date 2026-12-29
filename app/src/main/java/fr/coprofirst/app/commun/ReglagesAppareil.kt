// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.content.Context
import androidx.core.content.edit

/**
 * Ce que l'app garde sur l'appareil, et nulle part ailleurs, dans un fichier par usage :
 * la liaison avec la montre (`montre` : l'identifiant de la montre reliée, par résidence),
 * les notifications push (`push` : les abonnements opaques, la demande faite, un « Plus
 * tard »), le thème (`appareil`), les résidences connues (`residences`), le marque-page du pliable
 * (`marque-page`), le « Plus tard » de l'invitation à mettre à jour (`mise-a-jour`) — une chaîne seule passe par `chaine(cle)`. Aucun jeton. Exclu de toute
 * sauvegarde (`regles_sauvegarde.xml`). Les préférences s'ouvrent ici seulement (#541,
 * `verifier-depot.sh`), hors des coffres qui chiffrent ce qu'ils gardent.
 */
interface ReglagesAppareil {
    fun lire(cle: String): String?

    fun ecrire(cle: String, valeur: String?)

    fun toutes(): Map<String, String>
}

/** Une valeur gardée sur l'appareil, une chaîne (le thème, les résidences connues). */
interface ChaineGardee {
    fun lire(): String?

    fun ecrire(valeur: String)
}

/** La valeur `cle` de ces réglages (#541 : un stockage par fichier, jamais réécrit par usage). */
fun ReglagesAppareil.chaine(cle: String): ChaineGardee = object : ChaineGardee {
    override fun lire(): String? = this@chaine.lire(cle)

    override fun ecrire(valeur: String) = this@chaine.ecrire(cle, valeur)
}

/** Les réglages dans les préférences privées de l'app (`fichier`). */
class ReglagesPreferences(contexte: Context, fichier: String) : ReglagesAppareil {
    private val preferences = contexte.getSharedPreferences(fichier, Context.MODE_PRIVATE)

    override fun lire(cle: String): String? = preferences.getString(cle, null)

    override fun ecrire(cle: String, valeur: String?) = preferences.edit {
        if (valeur == null) remove(cle) else putString(cle, valeur)
    }

    override fun toutes(): Map<String, String> =
        preferences.all.mapNotNull { (cle, valeur) -> (valeur as? String)?.let { cle to it } }.toMap()
}
