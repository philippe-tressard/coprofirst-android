// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Reconstruction
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.pieces.PhotoFictive
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.ServeurDeTest
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** La photo d'une fiche (#814), quand l'écran se reconstruit pendant l'envoi (rotation, thème, taille du texte, pli) : une seule arrive. */
@RunWith(AndroidJUnit4::class)
class DepotDePhotoInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val android = InstrumentationRegistry.getInstrumentation().targetContext
    private val serveur = ServeurDeTest()
    private val reconstruction = Reconstruction(ecran)

    /** Ce que le serveur a reçu : les photos déposées, puis les adresses ajoutées à la fiche. */
    private val deposees = mutableListOf<String>()
    private val ajoutees = mutableListOf<String>()

    private val systeme = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                dispatchResult(requestCode, PhotoFictive.adresse(PhotoFictive.ecrire(android, "cle.jpg", 900, 600)))
            }
        }
    }

    @After
    fun fermer() = serveur.close()

    private fun ouvrir(deposer: suspend () -> String, ajouter: suspend (String) -> Unit) {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines"))
        ecran.setContent {
            reconstruction.Contenu {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides systeme) {
                    ThemeCoproFirst { PhotosObjet(emptyList(), rememberDepotDePhoto({ deposer() }, ajouter), session, actif = true) {} }
                }
            }
        }
        ecran.toucherTag(ReperesMateriel.FICHE_GALERIE)
    }

    private fun deposer() = "/uploads/materiel/photo-${deposees.size}.jpg".also { deposees += it }

    /** Le serveur l'a ajoutée, sa réponse s'est perdue avec l'écran : la même adresse repart, qu'il ne double pas. */
    @Test
    fun uneReconstructionNeDoublePasLaPhoto() {
        ouvrir(::deposer) { url ->
            ajoutees += url
            if (ajoutees.size == 1) awaitCancellation()
        }
        ecran.attendreQue("la fiche la reçoit") { ajoutees.size == 1 }
        reconstruction.reconstruire()
        ecran.attendreQue("elle repart") { ajoutees.size == 2 }
        assertEquals("déposée une fois", 1, deposees.size)
        assertEquals("la même photo", 1, ajoutees.distinct().size)
    }

    /** Un échec reste un échec après une reconstruction : l'envoi attend « Réessayer ». */
    @Test
    fun unEchecNeRepartPasSeul() {
        ouvrir({ deposer().also { if (deposees.size == 1) throw ErreurService.Injoignable } }) { ajoutees += it }
        ecran.attendreTexte("Réessayer")
        reconstruction.reconstruire()
        ecran.attendreTexte("Réessayer")
        assertEquals(1, deposees.size)
        ecran.toucherTexte("Réessayer")
        ecran.attendreQue("la photo rejoint la fiche") { ajoutees.size == 1 }
        assertEquals(2, deposees.size)
    }

    /** Choisir de nouveau la photo qui n'est pas partie la renvoie, sans rester « en cours » pour toujours. */
    @Test
    fun laMemePhotoChoisieDeNouveauRepart() {
        ouvrir({ deposer().also { if (deposees.size == 1) throw ErreurService.Injoignable } }) { ajoutees += it }
        ecran.attendreTexte("Réessayer")
        ecran.toucherTag(ReperesMateriel.FICHE_GALERIE)
        ecran.attendreQue("la photo rejoint la fiche") { ajoutees.size == 1 }
    }
}
