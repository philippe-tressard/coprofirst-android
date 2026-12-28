// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.arrivee.LotsDuNom
import fr.coprofirst.app.commun.arrivee.LotsDuNomDuCompte
import fr.coprofirst.app.commun.arrivee.ReperesArrivee
import fr.coprofirst.app.commun.arrivee.ServiceLotsDuNomApi
import fr.coprofirst.app.commun.arrivee.rememberLotsDuNom
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.rememberEnvoi

/** Les lots que le nom de la personne ne suffit pas à lui attribuer, sur sa fiche (`LotsDuNomARattacher.svelte`, #771). */
internal class LotsDuNomSurFiche(val lots: LotsDuNomDuCompte, val envoi: Envoi, val rattacher: () -> Unit) {
    val aLire: Boolean get() = lots.chargeur.etat is EtatChargement.EnCours
}

/** `null` : une installation plus ancienne, une autre fiche, ou un compte fermé ou en attente, dont le serveur refuse les lots. `relire` : la fiche, dont les lots ont changé. */
@Composable
internal fun rememberLotsDuNomSurFiche(contexte: ContexteOnglet, lue: FicheLue?, relire: () -> Unit): LotsDuNomSurFiche? {
    val compte = (lue as? FicheLue.Personne)?.donnees?.compte?.takeIf { it.actif } ?: return null
    val service = remember(contexte.session) { ServiceLotsDuNomApi.pour(contexte.session) }
    val lots = rememberLotsDuNom(service, compte.id, contexte.actualisation) ?: return null
    val envoi = rememberEnvoi()
    val faire = gesteDeFiche(contexte, envoi)
    return LotsDuNomSurFiche(lots, envoi) {
        faire(R.string.arrivee_nom_rattaches) {
            lots.rattacher()
            relire()
        }
    }
}

/** Sous les lots de la personne ; rien quand aucun n'est à confirmer. */
internal fun LazyListScope.sectionLotsDuNom(section: LotsDuNomSurFiche) {
    val etat = section.lots.chargeur.etat
    val proposes = section.lots.lus?.lots.orEmpty().isNotEmpty()
    if (!proposes && etat !is EtatChargement.Echec) return
    blocDOnglet("lots-du-nom") {
        CarteDeFiche {
            LotsDuNom(section.lots)
            if (proposes) {
                Geste(
                    stringResource(R.string.arrivee_rattacher), ReperesArrivee.NOM_RATTACHER,
                    !section.envoi.enCours && !section.lots.retenus.isNullOrEmpty(), section.rattacher,
                )
            }
        }
    }
}
