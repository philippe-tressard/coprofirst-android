// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.montre.audience

import android.content.Context
import fr.coprofirst.api.modeles.LotAudience
import fr.coprofirst.app.fonctions.notifications.montre.LiaisonMontre
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ChiffrementKeystore
import fr.coprofirst.app.session.audience.AppareilAudience
import fr.coprofirst.app.session.audience.LotDeVues
import fr.coprofirst.app.session.audience.TraitsAppareil
import fr.coprofirst.montre.liaison.CoffreLiaison
import fr.coprofirst.montre.liaison.CoffrePreferences
import fr.coprofirst.montre.liaison.Liaisons
import kotlinx.coroutines.CancellationException

/**
 * **La mesure d'audience de la montre** (#434, coprofirst#3195), comme l'Apple Watch : la cloche
 * vue se note sous la page ÉQUIVALENTE du site (`CLOCHE`) et part aussitôt à la résidence
 * reliée — le lot du téléphone (`LotDeVues` : canal `android`, la classe de l'appareil, ici
 * `montre`), avec le jeton de montre en porteur (`TelemetrieParJeton`). Le serveur rattache le
 * lot au compte et y applique le refus du profil. Pas de file : la montre vit peu au premier
 * plan, une vue part seule.
 *
 * Rien ne part — défaut FERMÉ : sans liaison valide, liaison éteinte, ou si le téléphone ne
 * l'a pas permis (`LiaisonGardee.mesure` : l'installation honore le jeton à la mesure, et le
 * compte ne l'a pas refusée). Un échec ne se dit ni ne se rejoue, et ne touche pas à la
 * liaison : la mesure ne gêne jamais l'usage, un jeton refusé se constate par la cloche.
 */
class VuesDeLaMontre(
    private val coffre: CoffreLiaison,
    private val appareil: () -> AppareilAudience,
    private val envoyer: suspend (baseApi: String, jeton: String, lot: LotAudience) -> Unit =
        { base, jeton, lot -> TelemetrieParJeton(base, jeton).envoyer(lot) },
    private val actif: Boolean = LiaisonMontre.ACTIF,
) {
    /** Une page vue : `chemin` est celui de la page équivalente du site. */
    suspend fun noter(chemin: String) {
        if (!actif || !LotDeVues.admise(chemin)) return
        val liaison = Liaisons.valide(coffre)?.takeIf { it.mesure } ?: return
        val adresse = AdresseInstallation.relire(liaison.adresse) ?: return
        try {
            envoyer(adresse.baseApi, liaison.jeton, LotDeVues.de(listOf(chemin), appareil()))
        } catch (annulee: CancellationException) {
            throw annulee
        } catch (_: Exception) {
            // Réseau, refus du jeton, réponse inattendue : la mesure ne gêne jamais l'usage.
        }
    }

    companion object {
        /**
         * La page de la cloche sur le site, `routes/(app)/notifications` : `pages.ts` n'en donne
         * pas la route (`href: null`, comme le profil). La même que l'Apple Watch.
         */
        const val CLOCHE = "/notifications"

        /** La mesure de l'app : la liaison gardée, la classe relue à chaque vue. */
        fun de(contexte: Context): VuesDeLaMontre {
            val application = contexte.applicationContext
            return VuesDeLaMontre(
                CoffrePreferences(application, ChiffrementKeystore(CoffrePreferences.ALIAS)),
                { TraitsAppareil.de(application).classe() },
            )
        }
    }
}
