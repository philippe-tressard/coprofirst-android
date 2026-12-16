// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import kotlinx.coroutines.Dispatchers
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient

/**
 * La résidence simulée de l'Espace CS servie sur un serveur local, et la session de l'app
 * qui lui parle par son vrai client — le banc des tests JVM des services.
 */
/** `contrat` : celui que l'installation sert (`null` : aucun lu), pour ouvrir une porte de version. */
class ServeurCS(contrat: String? = null) : AutoCloseable {
    val residence = ResidenceSimuleeCS()
    private val serveur = MockWebServer().apply {
        dispatcher = repartiteur(requete = true, repondre = residence::repondre)
        start()
    }
    val session = SessionOuverte(
        Installation("https://residence.test", "Les Glycines", versionContrat = contrat),
        SessionsParHote(OkHttpClient()),
        Dispatchers.Unconfined,
    ) { _: AdresseInstallation -> serveur.url("/api").toString() }

    override fun close() = serveur.close()
}
