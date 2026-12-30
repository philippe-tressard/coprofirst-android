// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import android.content.ActivityNotFoundException
import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.pieces.PhotoAEnvoyer
import fr.coprofirst.app.commun.pieces.PhotoPrete
import fr.coprofirst.app.commun.pieces.PhotosEnMemoire
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.launch

/** La photo choisie sur l'appareil et pas encore envoyée ; elle survit à une rotation. */
@Stable
class ChoixDePhoto internal constructor(private val choix: MutableState<Uri?>, val ouvrir: () -> Unit) {
    val photo: Uri? get() = choix.value

    fun oublier() {
        choix.value = null
    }
}

/**
 * Le sélecteur de photos du SYSTÈME (#798) : l'app ne reçoit que l'image choisie, sans permission, et ne
 * voit pas les autres. Le fermer sans choisir ne change rien. `sansSelecteur` : l'appareil n'en a aucun.
 */
@Composable
fun rememberChoixDePhoto(sansSelecteur: () -> Unit): ChoixDePhoto {
    val sans by rememberUpdatedState(sansSelecteur)
    val choix = rememberSaveable { mutableStateOf<Uri?>(null) }
    val selecteur = rememberLauncherForActivityResult(PickVisualMedia()) { photo -> if (photo != null) choix.value = photo }
    return remember(choix, selecteur) {
        ChoixDePhoto(choix) {
            try {
                selecteur.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            } catch (_: ActivityNotFoundException) {
                sans()
            }
        }
    }
}

/**
 * La photo choisie, dans sa feuille, jusqu'à ce que la résidence l'ait gardée (#798). Le Profil garde l'ancienne
 * tant que l'envoi n'a pas réussi ; la nouvelle la remplace alors, puis l'avis le dit. Fermer pendant l'envoi
 * l'arrête — le serveur peut l'avoir déjà reçue : le compte se relit, et l'écran dit ce qu'il a retenu.
 */
@Composable
fun PhotoAEnregistrer(
    choix: ChoixDePhoto,
    compte: UserRead,
    service: ServiceProfil,
    session: SessionOuverte?,
    avis: AvisDuGeste,
    changer: (UserRead) -> Unit,
) {
    val page = rememberCoroutineScope()
    val ressources = LocalResources.current
    val cote = with(LocalDensity.current) { Mise.avatarDuProfil.roundToPx() }
    val photo = choix.photo ?: return
    // Un envoi par photo : l'échec de l'une ne se lit pas sous la suivante.
    val envoi = key(photo) { rememberEnvoi() }

    fun montrer(url: String?) {
        changer(compte.copy(photoUrl = url))
        avis.dire(ressources.getString(R.string.profil_photo_mise_a_jour))
    }

    FeuillePhoto(
        photo, envoi, choix.ouvrir,
        fermer = {
            // Lu avant de fermer : la feuille partie emporte l'envoi.
            val partie = envoi.enCours
            choix.oublier()
            if (partie) page.launch {
                envoi.interrompre()
                try {
                    service.moi().photoUrl.let { if (it != compte.photoUrl) montrer(it) }
                } catch (_: ErreurService) {
                    // Pas de réponse : l'ancienne photo reste, la prochaine lecture du Profil dira la vraie.
                }
            }
        },
    ) { prete ->
        envoi.lancer(effacer = true) {
            val url = service.changerPhoto(prete.jpeg)
            if (url != null && session != null) PhotosEnMemoire.garder(session, url, PhotosEnMemoire.cote(cote, cote), prete.image)
            choix.oublier()
            montrer(url)
        }
    }
}

/**
 * Retirer sa photo, sans confirmation, comme le site (coprofirst#4351) : la remettre est aussi simple. Elle ne quitte
 * l'écran qu'une fois retirée par la résidence ; un échec la laisse, le dit, et le geste se refait.
 *
 * ⚠️ Divergence déclarée (d'étape, coprofirst-ios#893) : l'iOS ne la retire pas encore.
 */
fun Envoi.retirerLaPhoto(service: ServiceProfil, avis: AvisDuGeste, ressources: Resources, retiree: () -> Unit) =
    lancer(echec = { avis.dire(it.phrase(ressources), TonAvis.Erreur) }) {
        service.retirerPhoto()
        retiree()
        avis.dire(ressources.getString(R.string.profil_photo_retiree))
    }

/** Où en est la photo choisie, avant de partir. */
private sealed interface Preparation {
    data object EnCours : Preparation
    class Prete(val photo: PhotoPrete) : Preparation
    data object Illisible : Preparation
}

/** « Photo de profil » : la photo dans le rond où on la verra, qui la verra, puis ses gestes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeuillePhoto(photo: Uri, envoi: Envoi, choisirUneAutre: () -> Unit, fermer: () -> Unit, enregistrer: (PhotoPrete) -> Unit) {
    val contenu = LocalContext.current.contentResolver
    var preparation by remember(photo) { mutableStateOf<Preparation>(Preparation.EnCours) }
    LaunchedEffect(photo) { preparation = PhotoAEnvoyer.preparer(contenu, photo)?.let(Preparation::Prete) ?: Preparation.Illisible }
    val prete = (preparation as? Preparation.Prete)?.photo
    val envoyer = { prete?.let(enregistrer) ?: Unit }

    FeuilleDeSaisie(envoi, rememberEtatDeFeuille(enCours = false), stringResource(R.string.profil_photo), fermer, interruptible = true) {
        Apercu(preparation)
        Precision(stringResource(R.string.profil_photo_qui_la_voit))
        if (preparation == Preparation.Illisible) MessageErreur(stringResource(R.string.profil_photo_illisible))
        envoi.erreur?.let { MessageErreur(it, reessayer = envoyer) }
        BoutonContour(R.string.profil_photo_autre, Modifier.testTag(ReperesProfil.PHOTO_AUTRE), actif = !envoi.enCours, onClick = choisirUneAutre)
        BoutonsFeuille(
            envoi.enCours, ReperesProfil.PHOTO_ENREGISTRER, annuler = fermer,
            actif = prete != null, enCours = R.string.envoi_en_cours, interruptible = true, envoyer = envoyer,
        )
    }
}

@Composable
private fun ColumnScope.Apercu(preparation: Preparation) {
    Box(
        Modifier.align(Alignment.CenterHorizontally).size(Mise.avatarEnApercu).clip(CircleShape)
            .background(LocalCouleurs.current.neutreFond).testTag(ReperesProfil.PHOTO_APERCU),
    ) {
        Crossfade(preparation, label = "apercu") { etat ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when (etat) {
                    Preparation.EnCours -> CircularProgressIndicator()
                    is Preparation.Prete -> Image(
                        remember(etat) { etat.photo.image.asImageBitmap() }, contentDescription = null,
                        Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    )
                    Preparation.Illisible -> Unit
                }
            }
        }
    }
}
