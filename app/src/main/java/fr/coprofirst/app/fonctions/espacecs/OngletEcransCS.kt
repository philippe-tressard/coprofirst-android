// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.perimetres.ServicePerimetres
import fr.coprofirst.app.commun.perimetres.ServicePerimetresApi

/**
 * « Écrans du hall » (onglet `ecrans`, `OngletEcrans.svelte`, #283), comme l'iOS
 * (`OngletEcransCS`, coprofirst-ios#295) : appairer un écran avec le code qu'il affiche, voir
 * quand il a lu les annonces pour la dernière fois, le retirer. La forme est celle du site :
 * l'action primaire en tête, la liste et ses trois états, le retrait confirmé en rouge.
 *
 * ⚠️ Divergence déclarée : l'iOS a retiré cet onglet le 29/11/2026 (coprofirst-ios#443) — la TV
 * s'appaire depuis Profil › Mes TV, et le contrat 2.18.0 déprécie `/ecrans`. Ici, pas encore :
 * il faut un onglet « retiré » à la couche commune (#437).
 */
@Composable
fun OngletEcransCS(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceEcransCSApi(contexte.session) }
    val perimetres = remember(contexte.session) { ServicePerimetresApi(contexte.session) }
    OngletEcransCS(service, perimetres, contexte.avis, contexte.actualisation)
}

@Composable
fun OngletEcransCS(service: ServiceEcransCS, perimetres: ServicePerimetres?, avis: AvisDuGeste, actualisation: Int) {
    val ressources = LocalResources.current
    var feuille by remember { mutableStateOf(false) }
    val (relectures, appaire) = rememberRelectureApresAppairage()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val geste = gesteEnLigne()
        BoutonPlein(R.string.ecrans_appairer, geste.modifier.testTag(ReperesEcrans.APPAIRER), actif = geste.actif) { feuille = true }
        ListeDesEcrans(service, avis, actualisation to relectures)
    }
    if (feuille) {
        FeuilleAppairage(
            service, perimetres,
            fermer = {
                feuille = false
                // La phrase laissée par la feuille se dit une fois la feuille fermée.
                avis.feuilleFermee()
            },
        ) { ecran ->
            avis.direApresFermeture(ressources.getString(R.string.ecrans_appaire, ecran.nom))
            appaire()
        }
    }
}

@Composable
private fun ListeDesEcrans(service: ServiceEcransCS, avis: AvisDuGeste, cle: Any) {
    val ressources = LocalResources.current
    val retrait = RetraitAppareil<EcranDuHall>(
        stringResource(R.string.ecrans_retirer_titre), { ressources.getString(R.string.ecrans_retirer_message, it.nom) },
        ReperesEcrans.RETIRER_CONFIRMER, stringResource(R.string.ecrans_retire),
    ) { service.retirer(it.id) }
    ListeDesAppareils(
        charger = { service.ecrans() }, cle = cle, squelette = "Hall du bâtiment", avis = avis,
        vide = {
            EtatVide(
                stringResource(R.string.ecrans_vide_titre),
                Modifier.testTag(ReperesEcrans.VIDE),
                icone = Icons.Outlined.Tv,
                explication = stringResource(R.string.ecrans_vide_message),
            )
        },
        retrait = retrait,
    ) { ecran, retirer -> CarteEcran(ecran, retirer) }
}

/** Un écran : son nom, son lieu, « Échu » s'il l'est, sa dernière lecture — et « Retirer ». */
@Composable
private fun CarteEcran(ecran: EcranDuHall, retirer: () -> Unit) {
    CarteAppareil(
        ecran.nom, ecran.vuLe, ecran.creeLe, R.string.ecrans_appaire_le, R.string.ecrans_retirer_libelle,
        ReperesEcrans.ecran(ecran.id), ReperesEcrans.retirer(ecran.id), retirer,
    ) {
        ecran.lieu?.let { PastilleTeinte(it, "badge-gray", compacte = true) }
        if (ecran.echu) {
            PastilleTeinte(stringResource(R.string.ecrans_echu), "badge-yellow", Modifier.testTag(ReperesEcrans.echu(ecran.id)), compacte = true)
        }
    }
}

/** Les repères des tests d'interface : les identifiants d'accessibilité de l'iOS. */
object ReperesEcrans {
    const val APPAIRER = "ecrans.appairer"
    const val VIDE = "ecrans.vide"
    const val RETIRER_CONFIRMER = "ecrans.retirer.confirmer"
    const val FEUILLE = "ecrans.feuille"
    const val FEUILLE_CODE = "ecrans.feuille.code"
    const val FEUILLE_NOM = "ecrans.feuille.nom"
    const val FEUILLE_PERIMETRE = "ecrans.feuille.perimetre"
    const val FEUILLE_ENREGISTRER = "ecrans.feuille.enregistrer"
    fun ecran(id: Int) = "ecran.$id"
    fun echu(id: Int) = "ecran.$id.echu"
    fun retirer(id: Int) = "ecran.$id.retirer"
}
