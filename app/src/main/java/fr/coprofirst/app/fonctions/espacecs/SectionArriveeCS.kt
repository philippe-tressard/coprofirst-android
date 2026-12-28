// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.arrivee.ArriveeDuCompte
import fr.coprofirst.app.commun.arrivee.BienDeclare
import fr.coprofirst.app.commun.arrivee.LotsDeLaSociete
import fr.coprofirst.app.commun.arrivee.ReperesArrivee
import fr.coprofirst.app.commun.arrivee.ReponsesDuCompte
import fr.coprofirst.app.commun.arrivee.ServiceArriveesApi
import fr.coprofirst.app.commun.arrivee.rememberArriveeDuCompte
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.fonctions.monlot.Sourd

/** Ce que la section « Arrivée ou achat » emploie, tenu au-dessus de la liste paresseuse : les réponses, l'envoi, les portes. */
internal class ArriveeSurFiche(
    val reponses: ArriveeDuCompte,
    val envoi: Envoi,
    /** Un geste au serveur, puis son avis — ou celui de son échec. */
    val faire: (succes: Int, geste: suspend () -> Unit) -> Unit,
    val dire: (Int) -> Unit,
    val preparerLeBail: (lot: Int?) -> Unit,
    /** La vente de ce lot à ce compte, sur le site. */
    val vente: (lot: Int) -> String?,
)

/** `null` : ce n'est pas la fiche d'un compte, ou il n'a pas de question. */
@Composable
internal fun rememberArriveeSurFiche(contexte: ContexteOnglet, lue: FicheLue?): ArriveeSurFiche? {
    val compte = (lue as? FicheLue.Personne)?.donnees?.compte ?: return null
    val service = remember(contexte.session) { ServiceArriveesApi(contexte.session) }
    val reponses = rememberArriveeDuCompte(service, compte.id, compte.statut, contexte.actualisation) ?: return null
    val envoi = rememberEnvoi()
    val ressources = LocalResources.current
    return ArriveeSurFiche(
        reponses = reponses,
        envoi = envoi,
        faire = gesteDeFiche(contexte, envoi),
        dire = { contexte.avis.dire(ressources.getString(it)) },
        preparerLeBail = { lot -> contexte.visiter(ONGLET_BAUX, BailAPreparer(compte.id, lot).cle) },
        vente = { lot -> FicheVisee(TypeFiche.Lot, lot).auSite(contexte.session.installation.url)?.let { "$it&acheteur=${compte.id}" } },
    )
}

/**
 * « Arrivée ou achat » (`SectionArrivee.svelte`, coprofirst#4130, #737) : ce que la personne a déclaré, et ce que le conseil
 * en fait, bien par bien — préparer le bail, ses réponses déjà reprises, ou enregistrer la vente. Un bail ou une vente
 * règle son bien tout seul ; « Traité » sert au reste. `actif` : un compte fermé ou en attente ne reçoit ni bail ni vente.
 */
internal fun LazyListScope.sectionArrivee(arrivee: ArriveeSurFiche, actif: Boolean) {
    titreDeSection("arrivee", R.string.arrivee_fiche)
    blocDOnglet("arrivee") {
        CarteDeFiche {
            ReponsesDuCompte(arrivee.reponses, modifiable = actif) { arrivee.dire(R.string.arrivee_enregistrees) }
            ResteATraiter(arrivee, actif)
            if (actif && arrivee.reponses.lue?.lotsDeSociete?.isNotEmpty() == true) {
                LotsDeLaSociete(arrivee.reponses)
                Geste(stringResource(R.string.arrivee_rattacher), ReperesArrivee.RATTACHER, !arrivee.envoi.enCours && arrivee.reponses.retenus.isNotEmpty()) {
                    arrivee.faire(R.string.arrivee_societe_rattachee) { arrivee.reponses.rattacher() }
                }
            }
        }
    }
}

/** Les biens qui restent ; sans bien, la déclaration elle-même, si elle dit « oui ». */
@Composable
private fun ResteATraiter(arrivee: ArriveeSurFiche, actif: Boolean) {
    val lue = arrivee.reponses.lue?.takeIf { it.renseignee && !it.traitee } ?: return
    val restants = lue.biens.filterNot { it.traite }
    val ressources = LocalResources.current
    restants.forEach { bien ->
        TitreDeBloc(bien.nom { ressources.getString(it) })
        GestesDUnBien(arrivee, bien, actif)
    }
    if (restants.isEmpty() && (lue.achat == true || lue.emmenage == true)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (arrivee.reponses.questions.bail && actif) PreparerLeBail(arrivee, null)
            Traite(arrivee, null)
        }
    }
}

@Composable
private fun GestesDUnBien(arrivee: ArriveeSurFiche, bien: BienDeclare, actif: Boolean) {
    val bail = arrivee.reponses.questions.bail
    when {
        !actif -> Sourd(stringResource(R.string.arrivee_compte_ferme))
        bien.lots.isEmpty() && !bail -> Sourd(stringResource(R.string.arrivee_lot_a_retrouver))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (actif) {
            bien.lots.forEach { lot -> if (bail) PreparerLeBail(arrivee, lot.id, lot.nom) else EnregistrerLaVente(arrivee, lot.id, lot.nom) }
            if (bien.lots.isEmpty() && bail) PreparerLeBail(arrivee, null)
        }
        Traite(arrivee, bien.id)
    }
}

@Composable
private fun PreparerLeBail(arrivee: ArriveeSurFiche, lot: Int?, nom: String? = null) = Geste(
    nom?.let { stringResource(R.string.arrivee_preparer_bail_lot, it) } ?: stringResource(R.string.arrivee_preparer_bail),
    ReperesFiches.preparerLeBail(lot),
) { arrivee.preparerLeBail(lot) }

/**
 * Divergence déclarée (définitive) : la vente d'un lot s'enregistre sur le site, l'app n'en porte pas le formulaire ;
 * le geste y mène, le lot et l'acheteur déjà repris.
 */
@Composable
private fun EnregistrerLaVente(arrivee: ArriveeSurFiche, lot: Int, nom: String) {
    val site = LocalUriHandler.current
    val lien = arrivee.vente(lot) ?: return
    Geste(stringResource(R.string.arrivee_enregistrer_vente, nom), ReperesFiches.vente(lot)) { site.openUri(lien) }
}

@Composable
private fun Traite(arrivee: ArriveeSurFiche, bien: Int?) =
    Geste(stringResource(R.string.arrivee_traite), ReperesFiches.traite(bien), !arrivee.envoi.enCours) {
        arrivee.faire(R.string.arrivee_note_traite) { arrivee.reponses.traiter(bien) }
    }

/** Un geste d'une section de fiche au serveur, puis son avis — ou celui de son échec. */
@Composable
internal fun gesteDeFiche(contexte: ContexteOnglet, envoi: Envoi): (succes: Int, geste: suspend () -> Unit) -> Unit {
    val ressources = LocalResources.current
    return { succes, geste ->
        envoi.lancer(echec = { contexte.avis.dire(it.phrase(ressources), TonAvis.Erreur) }) {
            geste()
            contexte.avis.dire(ressources.getString(succes))
        }
    }
}

@Composable
internal fun Geste(libelle: String, repere: String, actif: Boolean = true, onClick: () -> Unit) {
    val geste = gesteEnLigne(actif)
    TextButton(onClick, geste.modifier.then(Modifier.testTag(repere)), geste.actif) { Text(libelle) }
}
