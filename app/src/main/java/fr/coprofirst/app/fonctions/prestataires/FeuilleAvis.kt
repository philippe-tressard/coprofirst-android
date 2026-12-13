// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.prestataires

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.launch

/**
 * Ce que les gestes des avis demandent à l'écran qui les porte (#209), comme l'iOS
 * (`GestesAvis`) : le droit SERVI du conseil syndical (`est_moderateur` : noter, retirer),
 * l'avis qui dit la suite d'un geste, et la relecture de la liste (le nombre d'avis de la
 * carte est servi avec elle).
 */
class GestesAvis(val conseil: Boolean, val avis: AvisDuGeste, val apres: () -> Unit)

/** Noter (depuis la fiche, ou la carte d'un contrat), ou corriger son avis. */
sealed interface ModeAvis {
    data class Noter(val contrat: Int? = null) : ModeAvis
    data class Corriger(val avis: AvisPrestataire) : ModeAvis
}

/**
 * La saisie d'un avis en feuille (`GesteNoter.svelte`), comme la `FeuilleAvis` de l'iOS :
 * l'affaire jugée, la confirmation de l'ajout s'il le faut, l'état, les motifs à cocher et
 * la phrase qu'ils composent, le texte libre (`ChampsAvis`). « Enregistrer » attend ce que le
 * site exige, et la phrase du site dit ce qui manque, sous le dernier champ. L'état choisi
 * prend la teinte pleine de son état, comme l'iOS (#259).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleAvis(
    mode: ModeAvis,
    prestataire: Prestataire,
    service: ServicePrestataires,
    gestes: GestesAvis,
    fermer: () -> Unit,
) {
    val initiale = remember(mode) { (mode as? ModeAvis.Corriger)?.let { SaisieAvis.corrigeant(it.avis) } ?: SaisieAvis() }
    var saisie by remember(mode) { mutableStateOf(initiale) }
    var affaires by remember { mutableStateOf<List<AffaireANoter>>(emptyList()) }
    val envoi = rememberEnvoi()
    var depart by remember { mutableStateOf(false) }
    // Une saisie commencée ne se perd pas d'un glissé (l'iOS : `interactiveDismissDisabled`), ni
    // l'envoi en cours (#504) ; le départ (« Annuler », l'envoi réussi), lui, ferme.
    val etat = rememberEtatDeFeuille(enCours = !depart && envoi.enCours, retenue = !depart && saisie != initiale)
    val portee = rememberCoroutineScope()
    val couleurs = LocalCouleurs.current
    val partir: () -> Unit = {
        depart = true
        portee.launch { etat.hide() }.invokeOnCompletion { fermer() }
    }
    LaunchedEffect(prestataire.id) {
        affaires = try {
            service.affairesANoter(prestataire.id)
        } catch (_: ErreurService) {
            emptyList()
        }
    }
    val choisie = affaires.firstOrNull { it.id == saisie.affaire }
    val ajoutRequis = choisie?.intervient == false
    val refus = saisie.refus(ajoutRequis)
    val corrige = (mode as? ModeAvis.Corriger)?.avis
    val dit = stringResource(if (corrige == null) R.string.notation_enregistree else R.string.notation_modifie)

    FeuilleDeSaisie(envoi, etat, stringResource(if (corrige == null) R.string.notation_titre_noter else R.string.notation_modifier), fermer) {
        ChoixAffaireAvis(affaires, saisie.affaire, corrige?.ticketTitre, prestataire.nom, service) { id ->
            saisie = saisie.copy(affaire = id, confirmeAjout = false)
        }
        if (choisie != null && ajoutRequis) {
            CaseACocher(
                stringResource(R.string.notation_ajouter, prestataire.nom, choisie.titre),
                saisie.confirmeAjout,
                ReperesSaisieAvis.CONFIRMER_AJOUT,
            ) { saisie = saisie.copy(confirmeAjout = it) }
        }
        ChampsAvis(saisie, refus, prestataire.nom) { saisie = it }
        BoutonsFeuille(
            envoi = envoi.enCours,
            repere = ReperesSaisieAvis.ENREGISTRER,
            annuler = partir,
            actif = refus == null,
        ) {
            // `partir` lance la fermeture à part : elle part une fois l'envoi rendu.
            envoi.lancer(effacer = true) {
                when (mode) {
                    is ModeAvis.Noter -> service.noter(saisie.creation(prestataire.id, mode.contrat, ajoutRequis))
                    is ModeAvis.Corriger -> service.corriger(mode.avis.id, saisie.correction(mode.avis, ajoutRequis))
                }
                gestes.avis.direApresFermeture(dit)
                gestes.apres()
                partir()
            }
        }
    }
}
