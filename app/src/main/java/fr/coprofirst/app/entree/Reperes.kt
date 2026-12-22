// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

/**
 * Les repères des champs pour les tests d'interface — les identifiants d'accessibilité
 * de l'iOS (`connexion.residence`…), pour que les deux suites se lisent l'une l'autre.
 */
object Reperes {
    const val RESIDENCE = "connexion.residence"
    const val EMAIL = "connexion.email"
    const val MOT_DE_PASSE = "connexion.motDePasse"
    const val VALIDER = "connexion.valider"

    /** « Se connecter avec une passkey » (#638) : l'iOS n'en a pas encore, l'identifiant suit sa forme. */
    const val PASSKEY = "connexion.passkey"

    /** Le bouton du QR code, dans « Votre résidence » (#6), et « OK » de sa feuille. */
    const val SCANNER = "connexion.scanner"
    const val SCANNER_FERMER = "scanner.fermer"
}
