// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.fonctions.profil.ChampsMotDePasse
import fr.coprofirst.app.fonctions.profil.ServiceProfilApi
import fr.coprofirst.app.session.SessionOuverte

/**
 * La porte d'un mot de passe TEMPORAIRE (#371, comme `MotDePasseTemporaireView` de l'iOS) :
 * tant que GET /auth/me sert `mot_de_passe_a_changer`, la résidence n'ouvre que ce formulaire
 * — celui du Profil, à ses libellés — et la déconnexion (`PorteDeResidence`). Le mot de
 * passe choisi, le compte se relit : le drapeau tombe et la résidence s'ouvre.
 * Si la relecture échoue, une phrase le dit, et tirer vers le bas relit le compte.
 */
@Composable
fun PorteMotDePasseTemporaire(session: SessionOuverte, sortie: GestesDeSortie, relire: suspend () -> Boolean) {
    val service = remember(session) { ServiceProfilApi(session) }
    var change by rememberSaveable { mutableStateOf(false) }
    PorteDeResidence(session, sortie, stringResource(R.string.profil_temporaire_titre), "motDePasse.titre", relire) { porte ->
        if (change) {
            // Le mot de passe temporaire ne vaut plus : rien à ressaisir, seulement la relecture.
            Note(stringResource(R.string.profil_temporaire_relecture_echouee), Modifier.padding(horizontal = porte.marge))
        } else {
            // Relu d'abord : le formulaire quitté plus tôt annulerait la relecture. Le drapeau
            // tombé, la porte se lève ; sinon la phrase remplace le formulaire.
            ChampsMotDePasse(service, temporaire = true) {
                porte.relireLeCompte()
                change = true
            }
        }
    }
}
