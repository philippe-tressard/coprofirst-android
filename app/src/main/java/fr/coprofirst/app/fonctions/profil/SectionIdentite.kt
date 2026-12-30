// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.LigneValeur
import fr.coprofirst.app.commun.Nom
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.Section
import fr.coprofirst.app.commun.annuaire.Avatar
import fr.coprofirst.app.commun.annuaire.initiales
import fr.coprofirst.app.commun.cliquable
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.session.SessionOuverte

/**
 * « Informations personnelles » : la photo (ou les initiales), le nom et l'adresse, puis « Changer la photo »
 * — que la photo elle-même ouvre aussi (#798) — et « Retirer la photo », les coordonnées et leur modification.
 * `retirerPhoto` : `null` sous une installation qui ne sait pas la retirer ; le geste ne paraît que s'il y a une photo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SectionIdentite(
    compte: UserRead,
    session: SessionOuverte?,
    choisirPhoto: () -> Unit,
    retirerPhoto: (() -> Unit)?,
    retraitEnCours: Boolean,
    modifier: () -> Unit,
) {
    val geste = gesteEnLigne()
    val gestePhoto = gesteEnLigne(!retraitEnCours)
    val changer = stringResource(if (compte.photoUrl == null) R.string.profil_photo_ajouter else R.string.profil_photo_changer)
    val dite = stringResource(if (compte.photoUrl == null) R.string.profil_sans_photo else R.string.profil_photo)
    Section(stringResource(R.string.profil_informations), note = stringResource(R.string.profil_etage_au_site)) {
        // Le nom passe sous la photo quand la place manque, comme `LigneValeur`.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Mise.ecart),
            verticalArrangement = Arrangement.spacedBy(Mise.proche),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(
                compte.photoUrl, initiales(compte.prenom, compte.nom), session,
                gestePhoto.modifier.testTag(ReperesProfil.PHOTO).semantics { contentDescription = dite }
                    .then(if (gestePhoto.actif) Modifier.cliquable(changer, choisirPhoto) else Modifier),
                Mise.avatarDuProfil,
            )
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Nom(FormatsDuSite.nomServi(compte.nomAffiche))
                Precision(compte.email)
            }
        }
        LigneAction(changer, ReperesProfil.PHOTO_CHANGER, actif = gestePhoto.actif, modifier = gestePhoto.modifier, onClick = choisirPhoto)
        if (retirerPhoto != null && compte.photoUrl != null) {
            LigneAction(stringResource(R.string.profil_photo_retirer), ReperesProfil.PHOTO_RETIRER, actif = gestePhoto.actif, modifier = gestePhoto.modifier, onClick = retirerPhoto)
        }
        compte.telephone?.let { LigneValeur(stringResource(R.string.profil_telephone), it) }
        compte.societe?.let { LigneValeur(stringResource(R.string.profil_societe), it) }
        compte.fonction?.let { LigneValeur(stringResource(R.string.profil_fonction), it) }
        LigneAction(stringResource(R.string.profil_modifier_informations), ReperesProfil.MODIFIER_IDENTITE, actif = geste.actif, modifier = geste.modifier, onClick = modifier)
    }
}
