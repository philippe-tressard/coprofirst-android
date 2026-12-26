// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat

/** Comment le navigateur rend la main à l'app (#698), toujours à elle seule. */
enum class MoyenNavigateur {
    /** Auth Tab : le navigateur vérifie que l'app est celle de `coprofirst.fr`, puis lui remet l'adresse de retour. */
    Onglet,

    /** Un Custom Tab, dont le retour est un lien d'application que le système a vérifié pour l'app. */
    Lien,
}

/**
 * Par où passe « Se connecter avec une passkey » ici : la règle, en un lieu, sans rien d'Android.
 *
 * L'appareil d'abord, dès qu'il sait la présenter (Android 14 et plus) : une installation déclare
 * l'app dans son `assetlinks.json` (`get_login_creds`), quel que soit son domaine. Le navigateur sert
 * les appareils plus anciens (#698), sur une installation qui rend le code (`VersionContrat.CONNEXION_APP`).
 *
 * Divergence déclarée (définitive) : l'iOS ne présente lui-même une passkey que sur les domaines inscrits
 * dans l'app, et passe par le navigateur ailleurs ; Android n'inscrit aucun domaine pour les passkeys.
 */
sealed interface VoiePasskey {
    /** Rien à offrir ni à dire : aucune résidence reconnue, la démonstration, un contrat non dit. */
    data object Aucune : VoiePasskey

    /** L'appareil la présente (`AuthentificateurAppareil`). */
    data object Appareil : VoiePasskey

    /** Le navigateur la présente, sur la page de la résidence. */
    data class Navigateur(val moyen: MoyenNavigateur) : VoiePasskey

    /** L'installation ne sait pas encore rendre la main à l'app. */
    data object ResidenceAMettreAJour : VoiePasskey

    /** Aucun navigateur d'ici ne rendrait la main à l'app seule : le geste ne s'offre pas. */
    data object SansNavigateur : VoiePasskey

    /** Ouverte par un autre nom que le sien : la passkey ne vaut qu'à son adresse déclarée. */
    data class AutreAdresse(val adresse: AdresseInstallation) : VoiePasskey

    companion object {
        /**
         * @param parLAppareil l'appareil sait présenter une passkey (`AuthentificateurAppareil.disponible`) ;
         * @param moyen ce que permet le navigateur (`NavigateurDeConnexion.moyen`), `null` : rien.
         */
        fun pour(installation: Installation?, parLAppareil: Boolean, moyen: MoyenNavigateur?): VoiePasskey = when {
            installation == null || !installation.offreLesPasskeys -> Aucune
            parLAppareil -> Appareil
            !installation.sert(VersionContrat.CONNEXION_APP) -> ResidenceAMettreAJour
            moyen == null -> SansNavigateur
            else -> installation.adresseDeclareeAutre?.let(::AutreAdresse) ?: Navigateur(moyen)
        }
    }
}
