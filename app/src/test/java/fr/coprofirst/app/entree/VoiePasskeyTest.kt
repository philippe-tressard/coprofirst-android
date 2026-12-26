// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat
import org.junit.Assert.assertEquals
import org.junit.Test

/** #698 : par où passe la passkey, et quand elle ne s'offre pas. */
class VoiePasskeyTest {
    private val aJour = Installation("https://residence.exemple.test", "Les Glycines", versionContrat = VersionContrat.CONNEXION_APP.toString())
    private val ancienne = aJour.copy(versionContrat = VersionContrat.PLANCHER.toString())

    private fun voie(installation: Installation?, parLAppareil: Boolean = false, moyen: MoyenNavigateur? = MoyenNavigateur.Onglet) =
        VoiePasskey.pour(installation, parLAppareil, moyen)

    @Test
    fun lAppareilQuiSaitLaPresenterNePasseJamaisParLeNavigateur() {
        for (installation in listOf(aJour, ancienne, aJour.copy(adresseDeclaree = "https://autre.exemple.test"))) {
            assertEquals(VoiePasskey.Appareil, voie(installation, parLAppareil = true))
        }
    }

    @Test
    fun leNavigateurSertLesAutresAppareils() {
        for (moyen in MoyenNavigateur.entries) assertEquals(VoiePasskey.Navigateur(moyen), voie(aJour, moyen = moyen))
        assertEquals("ni Auth Tab ni lien vérifié", VoiePasskey.SansNavigateur, voie(aJour, moyen = null))
        assertEquals("contrat trop ancien", VoiePasskey.ResidenceAMettreAJour, voie(ancienne))
    }

    @Test
    fun rienSansResidenceNiEnDemonstration() {
        assertEquals(VoiePasskey.Aucune, voie(null))
        assertEquals(VoiePasskey.Aucune, voie(aJour.copy(versionContrat = null)))
        for (parLAppareil in listOf(true, false)) {
            assertEquals(VoiePasskey.Aucune, voie(aJour.copy(url = AdresseInstallation.DEMO.url), parLAppareil))
        }
    }

    /** Un second nom d'hôte : la passkey ne vaut qu'à l'adresse déclarée. Un serveur de secours n'en déclare aucune. */
    @Test
    fun unSecondNomMeneALAdresseDeclaree() {
        val autre = AdresseInstallation.normaliser("autre.exemple.test")!!
        assertEquals(VoiePasskey.AutreAdresse(autre), voie(aJour.copy(adresseDeclaree = "https://autre.exemple.test/")))
        for (muette in listOf(null, "", "https://localhost", "https://residence.exemple.test", "https://residence.exemple.test/")) {
            assertEquals("« $muette »", VoiePasskey.Navigateur(MoyenNavigateur.Onglet), voie(aJour.copy(adresseDeclaree = muette)))
        }
    }
}
