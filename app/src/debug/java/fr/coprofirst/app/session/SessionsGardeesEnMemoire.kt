// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

/**
 * Des sessions « gardées » en mémoire, le temps du processus : la doublure des tests JVM et des
 * tests d'interface, dans les sources de l'API simulée qu'ils lisent tous deux (comme `ResidenceSimulee`, #540). `protection` dit ce
 * que l'appareil simulé offre ; `refuser` simule l'utilisateur qui renonce à la biométrie.
 */
class SessionsGardeesEnMemoire(
    private val protection: ProtectionSession = ProtectionSession.Biometrie,
) : SessionsGardees {
    private val jetons = mutableMapOf<String, String>()
    @Volatile
    var refuser = false

    override val disponible = true

    @Synchronized
    override fun garder(hote: String, jeton: String): ProtectionSession {
        jetons[hote] = jeton
        return protection
    }

    @Synchronized
    override fun contient(hote: String) = hote in jetons

    @Synchronized
    override fun remplacer(hote: String, jeton: String) {
        if (hote in jetons) jetons[hote] = jeton
    }

    override suspend fun lire(hote: String, deverrouillage: Deverrouillage): LectureSession {
        if (refuser) return LectureSession.Annulee
        return synchronized(this) { jetons[hote] }?.let { LectureSession.Jeton(it) } ?: LectureSession.Perdue
    }

    @Synchronized
    override fun supprimer(hote: String) {
        jetons.remove(hote)
    }

    @Synchronized
    override fun vider() = jetons.clear()
}
