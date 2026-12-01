// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.FeuillePleine
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.fonctions.espacecs.CarteAppareil
import fr.coprofirst.app.fonctions.espacecs.Champ
import fr.coprofirst.app.fonctions.espacecs.ChampCodeCourt
import fr.coprofirst.app.fonctions.espacecs.ChampNomAppareil
import fr.coprofirst.app.fonctions.espacecs.FeuilleAnnuaire
import fr.coprofirst.app.fonctions.espacecs.ListeDesAppareils
import fr.coprofirst.app.fonctions.espacecs.RetraitAppareil
import fr.coprofirst.app.fonctions.espacecs.rememberRelectureApresAppairage

/**
 * Profil › Mes TV (#431), comme l'iOS (`MesTelevisionsView`, coprofirst-ios#443) et le site
 * (`MesTelevisions.svelte`) : « Appairer une TV » avec le code qu'elle affiche et un nom, la
 * liste des TV du compte (dernière lecture, date d'appairage), le retrait confirmé en rouge.
 * Ouvert à TOUT profil, derrière `Installation.sert(VersionContrat.TELEVISIONS)` (Profil).
 * L'appairage, la carte et le retrait sont ceux de l'écran du hall (`AppareilsAppaires`).
 *
 * ⚠️ Divergence déclarée (celle de `FeuilleProfil`) : l'iOS pousse la vue dans sa pile ; ici
 * elle s'ouvre en feuille, comme « Personnes masquées ».
 */
@Composable
internal fun FeuilleMesTelevisions(service: ServiceTelevisions, fermer: () -> Unit) {
    val avis = remember { AvisDuGeste() }
    val ressources = LocalResources.current
    var feuille by remember { mutableStateOf(false) }
    val (relectures, appaire) = rememberRelectureApresAppairage()
    FeuillePleine(stringResource(R.string.televisions_titre), ReperesTelevisions.OK, fermer) {
        AvisEphemere(avis) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Mise.marge, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val geste = gesteEnLigne()
                BoutonPlein(R.string.televisions_appairer, geste.modifier.testTag(ReperesTelevisions.APPAIRER), actif = geste.actif) { feuille = true }
                Text(stringResource(R.string.televisions_aide), style = MaterialTheme.typography.bodySmall, color = LocalCouleurs.current.textMuted)
                ListeDesTelevisions(service, avis, relectures)
            }
        }
    }
    if (feuille) {
        FeuilleTelevision(
            service,
            fermer = {
                feuille = false
                avis.feuilleFermee()
            },
        ) { nom ->
            avis.direApresFermeture(ressources.getString(R.string.televisions_appairee, nom))
            appaire()
        }
    }
}

@Composable
private fun ListeDesTelevisions(service: ServiceTelevisions, avis: AvisDuGeste, cle: Any) {
    val ressources = LocalResources.current
    val retrait = RetraitAppareil<TelevisionDuCompte>(
        stringResource(R.string.televisions_retirer_titre), { ressources.getString(R.string.televisions_retirer_message, it.nom) },
        ReperesTelevisions.RETIRER_CONFIRMER, stringResource(R.string.televisions_retiree),
    ) { service.retirer(it.id) }
    ListeDesAppareils(
        charger = { service.televisions() }, cle = cle, squelette = "Salon", avis = avis,
        vide = {
            Text(
                stringResource(R.string.televisions_vide), Modifier.testTag(ReperesTelevisions.VIDE),
                style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted,
            )
        },
        retrait = retrait,
    ) { tv, retirer ->
        CarteAppareil(
            tv.nom, tv.vuLe, tv.creeLe, R.string.televisions_appairee_le, R.string.televisions_retirer_libelle,
            ReperesTelevisions.television(tv.id), ReperesTelevisions.retirer(tv.id), retirer,
        )
    }
}

/**
 * « Appairer une TV » (`FormulaireCreation` de `MesTelevisions.svelte`) : le code que la TV
 * affiche et son nom, puis la mise en garde du site. « Enregistrer » reste grisé tant que le
 * site refuserait ; un code inconnu rend la phrase du serveur.
 */
@Composable
private fun FeuilleTelevision(service: ServiceTelevisions, fermer: () -> Unit, appairee: (String) -> Unit) {
    var saisie by remember { mutableStateOf(SaisieTelevision()) }
    FeuilleAnnuaire(
        stringResource(R.string.televisions_appairer), ReperesTelevisions.FEUILLE, fermer,
        envoyer = { appairee(service.appairer(saisie)) },
        complete = saisie.complete,
    ) {
        Champ(R.string.televisions_code, aide = R.string.televisions_aide_code) {
            ChampCodeCourt(saisie.code, { saisie = saisie.copy(code = it) }, ReperesTelevisions.FEUILLE_CODE)
        }
        Champ(R.string.televisions_nom, aide = R.string.televisions_mise_en_garde) {
            ChampNomAppareil(
                saisie.nom, { saisie = saisie.copy(nom = it) }, R.string.televisions_nom_exemple, ReperesTelevisions.FEUILLE_NOM,
                max = SaisieTelevision.NOM_MAX,
            )
        }
    }
}

/** Les repères des tests d'interface : les identifiants d'accessibilité de l'iOS. */
object ReperesTelevisions {
    const val PROFIL = "profil.televisions"
    const val OK = "televisions.ok"
    const val APPAIRER = "televisions.appairer"
    const val VIDE = "televisions.vide"
    const val RETIRER_CONFIRMER = "televisions.retirer.confirmer"
    const val FEUILLE = "televisions.feuille"
    const val FEUILLE_CODE = "televisions.feuille.code"
    const val FEUILLE_NOM = "televisions.feuille.nom"
    const val FEUILLE_ENREGISTRER = "televisions.feuille.enregistrer"
    fun television(id: Int) = "television.$id"
    fun retirer(id: Int) = "television.$id.retirer"
}
