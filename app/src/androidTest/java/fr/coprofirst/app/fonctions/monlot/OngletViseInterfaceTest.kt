// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.attendre
import fr.coprofirst.app.commun.repartiteur
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.fonctions.espacecs.OngletBauxCS
import fr.coprofirst.app.fonctions.espacecs.ServiceBauxCSApi
import fr.coprofirst.app.navigation.Aiguillage
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.LienDuSite
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import fr.coprofirst.app.session.SessionOuverte
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * « Mes lots & accès » s'ouvre sur l'onglet que vise le lien d'une alerte (#770) : « Un locataire a rendu un lot » mène aux
 * Archives, où le motif se lit. Du lien servi à l'écran, contre la résidence simulée.
 */
@RunWith(AndroidJUnit4::class)
class OngletViseInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val residence = ResidenceSimulee(moi = FixturesMonLot.moiBailleur)
    private val serveur = ServeurDeTest().apply { serveur.dispatcher = repartiteur(repondre = residence::repondre) }

    @After
    fun fermer() = serveur.close()

    /** Ce que la porte vise pour ce lien servi. */
    private fun vise(lien: String, page: String): OngletVise? {
        val destination = checkNotNull(LienDuSite.deLAlerte(lien)) { "ce lien n'ouvre rien : $lien" }
        return (Aiguillage.aiguiller(destination, listOf(page), emptyList(), emptySet(), cloche = false) as Aiguillage.Onglet).vise
    }

    private fun session(): SessionOuverte = serveur.session(residenceSimulee("https://residence.test"))

    private fun ouvrir(lien: String) {
        val session = session()
        ecran.setContent {
            ThemeCoproFirst {
                EcranMonLot(ServiceMonLotApi(session), session, BarreDuHaut(), DroitsOnglet(), { false }, vise(lien, DroitsMonLot.PAGE)) {
                    ServiceCompteApi(session).moiOuRien()
                }
            }
        }
    }

    private fun ouvertSur(onglet: String) = ecran.attendre(hasTestTag(ReperesMonLot.onglet(onglet)) and isSelected())

    private fun sousOnglet(libelle: String) = ecran.attendre(hasText(libelle, substring = true) and isSelected())

    @Test
    fun lAlerteDUnLotRenduOuvreLesArchives() {
        ouvrir("/mon-lot/location/archives")
        ouvertSur("location")
        sousOnglet("Archives (")
        // Retoucher l'onglet ouvert ne le quitte pas ; en choisir un autre, si : Gestion locative reprend sur ses baux actifs.
        ecran.toucherTag(ReperesMonLot.onglet("location"))
        sousOnglet("Archives (")
        ecran.toucherTag(ReperesMonLot.onglet("lots"))
        ouvertSur("lots")
        ecran.toucherTag(ReperesMonLot.onglet("location"))
        sousOnglet("Baux actifs (")
    }

    @Test
    fun unLienVersLaGestionLocativeOuvreLesBauxActifs() {
        ouvrir("/mon-lot/location")
        ouvertSur("location")
        sousOnglet("Baux actifs (")
    }

    @Test
    fun unLienVersLesBadgesOuvreLesBadges() {
        ouvrir("/mon-lot/badges")
        ouvertSur("badges")
    }

    /** Un locataire n'a pas la Gestion locative : le lien le laisse sur « Mes lots ». */
    @Test
    fun unOngletMasqueRetombeSurMesLots() {
        residence.moi = FixturesMonLot.moiLocataire
        ouvrir("/mon-lot/location/archives")
        ouvertSur("lots")
    }

    @Test
    fun parLeMenuRienNeChange() {
        ouvrir("/mon-lot")
        ouvertSur("lots")
    }

    /** La même alerte, au conseil : Espace CS › Baux, sur ses Archives. */
    @Test
    fun auConseilLesArchivesDesBaux() {
        val session = session()
        ecran.setContent {
            ThemeCoproFirst {
                val avis = remember { AvisDuGeste() }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OngletBauxCS(ServiceBauxCSApi(session), avis, actualisation = 0, vise = vise("/espace-cs/baux/archives", "espace-cs"))
                }
            }
        }
        sousOnglet("Archives (")
    }
}
