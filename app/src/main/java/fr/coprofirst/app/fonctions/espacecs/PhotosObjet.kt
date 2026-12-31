// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.pieces.PhotoAEnvoyer
import fr.coprofirst.app.commun.pieces.PhotoProtegee
import fr.coprofirst.app.commun.pieces.PhotosPrises
import fr.coprofirst.app.commun.pieces.reglagesDeLApp
import fr.coprofirst.app.commun.pieces.rememberChoixDePhoto
import fr.coprofirst.app.commun.pieces.rememberPriseDePhoto
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte

/**
 * La photo qui part (#814), une à la fois : réduite, déposée, puis ajoutée à la fiche. Elle se garde quand l'écran se reconstruit
 * (langue, app reprise après que le système l'a arrêtée) : l'envoi reprend où il en était, et la même adresse repart, que le serveur ne double pas. Un
 * échec la garde et attend « Réessayer ». L'image prise par l'appareil photo s'efface dès qu'elle est arrivée ou qu'on y renonce.
 */
@Stable
internal class DepotDePhoto(
    private val contexte: Context,
    private val choisie: MutableState<Uri?>,
    private val adresse: MutableState<String?>,
    private val arret: MutableState<String?>,
) {
    val photo: Uri? get() = choisie.value

    /** Son adresse au serveur, une fois déposée. */
    internal var deposee: String? by adresse

    /** Ce qui l'a arrêtée, en une phrase. */
    var echec: String? by arret
        internal set
    internal var essai by mutableIntStateOf(0)
        private set

    /** Une photo est en route : enregistrer la fiche maintenant la perdrait. */
    val enCours: Boolean get() = photo != null && echec == null

    fun envoyer(photo: Uri) {
        oublier()
        choisie.value = photo
        essai++ // la même photo, choisie de nouveau après un échec, repart aussi
    }

    fun reessayer() {
        echec = null
        essai++
    }

    fun oublier() {
        photo?.let { PhotosPrises.effacer(contexte, it) }
        choisie.value = null
        deposee = null
        echec = null
    }
}

/** `deposer` rend l'adresse de la photo, `ajouter` la met sur la fiche — deux fois la même ne compte qu'une ; tous deux lèvent une `ErreurService`. */
@Composable
internal fun rememberDepotDePhoto(deposer: suspend (ByteArray) -> String, ajouter: suspend (String) -> Unit): DepotDePhoto {
    val contexte = LocalContext.current
    val ressources = LocalResources.current
    val choisie = rememberSaveable { mutableStateOf<Uri?>(null) }
    val adresse = rememberSaveable { mutableStateOf<String?>(null) }
    val arret = rememberSaveable { mutableStateOf<String?>(null) }
    val depot = remember(contexte) { DepotDePhoto(contexte, choisie, adresse, arret) }
    val surLaFiche by rememberUpdatedState(ajouter)
    LaunchedEffect(depot.photo, depot.essai) {
        val photo = depot.photo.takeIf { depot.echec == null } ?: return@LaunchedEffect
        try {
            if (depot.deposee == null) {
                val prete = PhotoAEnvoyer.preparer(contexte.contentResolver, photo, PhotoAEnvoyer.COTE_PIECE)
                if (prete == null) {
                    depot.oublier()
                    depot.echec = ressources.getString(R.string.profil_photo_illisible)
                    return@LaunchedEffect
                }
                depot.deposee = deposer(prete.jpeg)
            }
            depot.deposee?.let { surLaFiche(it) }
            depot.oublier()
        } catch (e: ErreurService) {
            depot.echec = e.phrase(ressources)
        }
    }
    return depot
}

/** Les photos de la fiche (`PhotosObjet.svelte`) : l'avis, celles qu'elle a, puis l'appareil photo et la galerie. */
@Composable
internal fun PhotosObjet(photos: List<String>, depot: DepotDePhoto, session: SessionOuverte, actif: Boolean, retirer: (String) -> Unit) {
    val contexte = LocalContext.current
    val ressources = LocalResources.current
    val sansApp = { depot.echec = ressources.getString(R.string.profil_photo_aucune_app) }
    val galerie = rememberChoixDePhoto(sansApp)
    val appareil = rememberPriseDePhoto(indisponible = { depot.echec = ressources.getString(R.string.scanner_indisponible) }, prise = depot::envoyer)
    LaunchedEffect(galerie.photo) {
        galerie.photo?.let {
            depot.envoyer(it)
            galerie.oublier()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Libelle(stringResource(R.string.materiel_photos))
        Note(stringResource(R.string.materiel_photos_avis))
        if (photos.isNotEmpty() || depot.enCours) {
            FlowCapsules(espace = 8.dp) {
                photos.forEachIndexed { rang, url -> Vignette(url, rang, session, actif && !depot.enCours) { retirer(url) } }
                if (depot.enCours) EnRoute()
            }
        }
        depot.echec?.let { phrase -> MessageErreur(phrase, reessayer = depot::reessayer.takeIf { depot.photo != null }) }
        if (photos.size >= SaisieObjet.PHOTOS_MAX) return@Column
        if (appareil?.refusee == true) MessageErreur(stringResource(R.string.camera_refusee), geste = R.string.reglages_ouvrir) { contexte.reglagesDeLApp() }
        val geste = gesteEnLigne(actif && !depot.enCours)
        // Sans appareil photo, la galerie reste, sous le nom du geste.
        appareil?.let { BoutonContour(R.string.profil_photo_ajouter, geste.modifier.testTag(ReperesMateriel.FICHE_PHOTO), actif = geste.actif, onClick = it.photographier) }
        BoutonContour(
            if (appareil == null) R.string.profil_photo_ajouter else R.string.materiel_photo_choisir, geste.modifier.testTag(ReperesMateriel.FICHE_GALERIE),
            actif = geste.actif, onClick = galerie.ouvrir,
        )
    }
}

@Composable
private fun Vignette(url: String, rang: Int, session: SessionOuverte, actif: Boolean, retirer: () -> Unit) {
    val couleurs = LocalCouleurs.current
    Box(Modifier.size(COTE_VIGNETTE).clip(RoundedCornerShape(Mise.rayon))) {
        PhotoProtegee(url, session, Modifier.matchParentSize())
        val geste = gesteEnLigne(actif)
        IconButton(onClick = retirer, enabled = geste.actif, modifier = geste.modifier.align(Alignment.TopEnd).testTag(ReperesMateriel.ficheRetirerPhoto(rang))) {
            Icon(
                Icons.Filled.Close, contentDescription = stringResource(R.string.materiel_photo_retirer), tint = couleurs.text,
                modifier = Modifier.background(couleurs.surface, CircleShape).size(24.dp),
            )
        }
    }
}

@Composable
private fun EnRoute() {
    val annonce = stringResource(R.string.envoi_en_cours)
    Box(
        Modifier.size(COTE_VIGNETTE).clip(RoundedCornerShape(Mise.rayon)).background(LocalCouleurs.current.neutreFond).semantics { contentDescription = annonce },
        contentAlignment = Alignment.Center,
    ) { CircularProgressIndicator(Modifier.size(24.dp)) }
}

private val COTE_VIGNETTE = 96.dp
