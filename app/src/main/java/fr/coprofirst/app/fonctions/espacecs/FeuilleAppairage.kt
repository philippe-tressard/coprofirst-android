// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.perimetres.ArbreDesPerimetres
import fr.coprofirst.app.commun.perimetres.ChoixPerimetres
import fr.coprofirst.app.commun.perimetres.ServicePerimetres
import fr.coprofirst.app.session.ErreurService

/**
 * « Appairer un écran » (`FormulaireCreation` de `OngletEcrans.svelte`), comme l'iOS
 * (`FeuilleAppairage`) : le code que l'écran affiche, son nom, UN périmètre (le
 * `mode="single"` du site). « Enregistrer » reste grisé tant que le site refuserait ; un
 * code inconnu rend la phrase du serveur.
 */
@Composable
internal fun FeuilleAppairage(service: ServiceEcransCS, perimetres: ServicePerimetres?, fermer: () -> Unit, appaire: (EcranAppaire) -> Unit) {
    var saisie by remember { mutableStateOf(SaisieAppairage()) }
    var arbre by remember { mutableStateOf(ArbreDesPerimetres(emptyList())) }
    LaunchedEffect(perimetres) {
        // Le défaut d'abord (`perimetreDefautListe` du site) : un écran de toute la
        // copropriété se confirme sans toucher au choix.
        val lu = try {
            ArbreDesPerimetres(perimetres?.perimetres().orEmpty())
        } catch (_: ErreurService) {
            ArbreDesPerimetres(emptyList())
        }
        if (saisie.perimetres.codes.isEmpty()) saisie = saisie.copy(perimetres = saisie.perimetres.choisirDefaut(lu))
        arbre = lu
    }
    FeuilleAnnuaire(
        stringResource(R.string.ecrans_appairer), ReperesEcrans.FEUILLE, fermer,
        envoyer = { appaire(service.appairer(saisie)) },
        complete = saisie.complete,
    ) {
        Champ(R.string.ecrans_code, aide = R.string.ecrans_aide_code) {
            ChampCodeCourt(saisie.code, { saisie = saisie.copy(code = it) }, ReperesEcrans.FEUILLE_CODE)
        }
        Champ(R.string.ecrans_nom) {
            ChampNomAppareil(saisie.nom, { saisie = saisie.copy(nom = it) }, R.string.ecrans_nom_exemple, ReperesEcrans.FEUILLE_NOM)
        }
        if (arbre.noeuds.isNotEmpty()) {
            Champ(R.string.ecrans_perimetre, aide = R.string.ecrans_aide_perimetre) {
                ChoixPerimetres(
                    arbre, saisie.perimetres, { saisie = saisie.copy(perimetres = it) },
                    repere = ReperesEcrans.FEUILLE_PERIMETRE, service = perimetres,
                )
            }
        }
    }
}
