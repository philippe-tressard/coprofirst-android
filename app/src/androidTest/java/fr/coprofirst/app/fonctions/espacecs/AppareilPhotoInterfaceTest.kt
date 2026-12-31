// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import android.Manifest
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.Reconstruction
import fr.coprofirst.app.commun.amenerTag
import fr.coprofirst.app.commun.attendreDisparition
import fr.coprofirst.app.commun.attendreQue
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.pieces.PhotoFictive
import fr.coprofirst.app.commun.pieces.PiecesLocales
import fr.coprofirst.app.commun.residenceSimulee
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.commun.toucherTexte
import fr.coprofirst.app.entree.FeuilleScannerQR
import fr.coprofirst.app.entree.ServeurDeTest
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** L'appareil photo d'une fiche (#818) : le droit refusé, la prise annulée, et l'app arrêtée pendant qu'il est devant elle. */
@RunWith(AndroidJUnit4::class)
class AppareilPhotoInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()
    private val android = InstrumentationRegistry.getInstrumentation().targetContext
    private val serveur = ServeurDeTest()
    private val reconstruction = Reconstruction(ecran)
    private val deposees = mutableListOf<String>()
    private val ajoutees = mutableListOf<String>()

    /** Le droit, tel que le système le rend. */
    private var accorde = false

    /** Ce que rend l'appareil photo ; `null` : il est encore devant l'app. */
    private var prise: Boolean? = true
    private var demandee: Pair<Int, Uri>? = null

    /** Ce que l'app a ouvert hors d'elle. */
    private val ouverts = mutableListOf<Intent>()

    private inner class Systeme : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                when (contract) {
                    is RequestPermission -> dispatchResult(requestCode, accorde)
                    is TakePicture -> {
                        demandee = requestCode to input as Uri
                        prise?.let { rendre(it) }
                    }
                    else -> error("inattendu : $contract")
                }
            }
        }

        fun rendre(faite: Boolean) {
            val (code, adresse) = requireNotNull(demandee)
            // Annulée, certains appareils photo laissent le fichier qu'ils ont ouvert.
            android.contentResolver.openOutputStream(adresse)!!.use { if (faite) it.write(PhotoFictive.ecrire(android, "cle.jpg", 900, 600).readBytes()) }
            activityResultRegistry.dispatchResult(code, faite)
        }
    }

    private var systeme by mutableStateOf(Systeme())

    /** L'app passe derrière les réglages, puis revient. */
    private val cycle = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    @After
    fun fermer() {
        serveur.close()
        PiecesLocales.effacer(android)
    }

    private fun ouvrir() {
        val session = serveur.session(residenceSimulee("https://residence.test", "Les Glycines"))
        ecran.setContent {
            val activite = LocalContext.current
            val contexte = object : ContextWrapper(activite) {
                override fun checkPermission(permission: String, pid: Int, uid: Int) = when {
                    permission != Manifest.permission.CAMERA -> super.checkPermission(permission, pid, uid)
                    accorde -> PackageManager.PERMISSION_GRANTED
                    else -> PackageManager.PERMISSION_DENIED
                }

                override fun startActivity(intent: Intent) {
                    ouverts += intent
                }
            }
            reconstruction.Contenu {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides systeme, LocalContext provides contexte, LocalLifecycleOwner provides cycle) {
                    ThemeCoproFirst {
                        val depot = rememberDepotDePhoto({ "/uploads/materiel/photo-${deposees.size}.jpg".also { deposees += it } }) { ajoutees += it }
                        PhotosObjet(emptyList(), depot, session, actif = true) {}
                    }
                }
            }
        }
    }

    private fun prises() = File(android.cacheDir, PiecesLocales.DOSSIER).list().orEmpty().filter { it.startsWith("prise-") }

    /** Refusé : on dit où le rendre, et on y mène ; rendu, l'avis s'efface et la photo part. */
    @Test
    fun leDroitRefuseSeRendDansLesReglages() {
        ouvrir()
        ecran.toucherTag(ReperesMateriel.FICHE_PHOTO)
        ecran.attendreTexte("CoproFirst n’a pas accès à l’appareil photo. Autorisez-le dans Autorisations › Appareil photo.")
        ecran.amenerTag(ReperesMateriel.FICHE_GALERIE).assertIsEnabled()
        ecran.toucherTexte("Ouvrir les réglages")
        ecran.attendreQue("les réglages de l'app s'ouvrent") {
            ouverts.singleOrNull()?.let { it.action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS && it.data == Uri.parse("package:${android.packageName}") } == true
        }
        ecran.runOnUiThread { cycle.lifecycle.currentState = Lifecycle.State.STARTED }
        accorde = true
        ecran.runOnUiThread { cycle.lifecycle.currentState = Lifecycle.State.RESUMED }
        ecran.attendreDisparition(hasText("Ouvrir les réglages"))
        ecran.toucherTag(ReperesMateriel.FICHE_PHOTO)
        ecran.attendreQue("la photo rejoint la fiche") { ajoutees.size == 1 }
    }

    /** Le lecteur de QR code de l'entrée demande le même droit, et dit la même chose. */
    @Test
    fun leScannerRefuseDitOuLeDroitSeRend() {
        ecran.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides systeme) { ThemeCoproFirst { FeuilleScannerQR(fermer = {}) {} } }
        }
        ecran.attendreTexte("CoproFirst n’a pas accès à l’appareil photo. Autorisez-le dans Autorisations › Appareil photo.")
        ecran.attendreTexte("Ouvrir les réglages")
    }

    /** Revenir de l'appareil photo sans rien prendre : aucun envoi, aucune erreur, aucun fichier, et l'on recommence. */
    @Test
    fun unePriseAnnuleeNeLaisseRien() {
        accorde = true
        prise = false
        ouvrir()
        ecran.toucherTag(ReperesMateriel.FICHE_PHOTO)
        ecran.attendreQue("l'appareil photo s'ouvre") { demandee != null }
        ecran.amenerTag(ReperesMateriel.FICHE_PHOTO).assertIsEnabled()
        assertEquals("rien n'est parti", 0, deposees.size)
        assertEquals("rien ne reste", emptyList<String>(), prises())
        prise = true
        ecran.toucherTag(ReperesMateriel.FICHE_PHOTO)
        ecran.attendreQue("la suivante part") { ajoutees.size == 1 }
    }

    /**
     * Le système arrête l'app pendant que l'appareil photo est devant elle : relancée, un autre registre reçoit la photo
     * (`onSaveInstanceState` de l'activité), et l'écran la reconnaît à l'adresse qu'il a gardée.
     */
    @Test
    fun laPhotoPriseArriveMemeSiLAppAEteArretee() {
        accorde = true
        prise = null
        ouvrir()
        ecran.toucherTag(ReperesMateriel.FICHE_PHOTO)
        ecran.attendreQue("l'appareil photo est devant") { demandee != null }
        val garde = Bundle()
        ecran.runOnUiThread { systeme.activityResultRegistry.onSaveInstanceState(garde) }
        reconstruction.reconstruire {
            systeme = Systeme().apply {
                activityResultRegistry.onRestoreInstanceState(garde)
                rendre(true)
            }
        }
        ecran.attendreQue("la photo rejoint la fiche") { ajoutees.size == 1 }
        ecran.attendreQue("rien ne reste") { prises().isEmpty() }
        assertEquals(1, deposees.size)
    }
}
