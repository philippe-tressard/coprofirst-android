// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.validations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.DemandeLigne
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonDeCarte
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.acces.DemandesDeBadge
import fr.coprofirst.app.commun.acces.EtatDeDemande
import fr.coprofirst.app.commun.acces.raisonDite
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.OngletsSurLeSite
import fr.coprofirst.app.commun.onglets.RenvoiAuSite
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.LienDuSite
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.navigation.PagesOuvertes

/**
 * Où une demande de badge se traite (#812) : « Badges & télécommandes » de l'Espace CS, dépliée. `ouvrir` est `null` pour un compte dont
 * le menu n'a pas l'Espace CS — l'administrateur technique, que « À traiter » accueille — : il y va par le site, comme il le fait déjà.
 */
class OuTraiter(val ouvrir: ((Int) -> Unit)?, val auSite: (Int) -> String?) {
    companion object {
        private const val PAGE = "espace-cs"
        private const val ONGLET = "badges"

        fun depuis(contexte: ContexteOnglet): OuTraiter {
            val ouvrir: ((Int) -> Unit)? = when {
                contexte.page.id == PAGE -> { demande -> contexte.visiter(ONGLET, LienDuSite.ancreDeDemande(demande)) }
                PagesOuvertes.ouverte(PAGE, contexte.droits) ->
                    { demande -> contexte.ouvrir(Destination.Page(PAGE, ONGLET, LienDuSite.ancreDeDemande(demande))) }
                else -> null
            }
            return OuTraiter(ouvrir) { demande ->
                OngletsDuSite.routes[PAGE]?.get(ONGLET)?.let { OngletsSurLeSite.lien("$it#${LienDuSite.ancreDeDemande(demande)}", contexte.session.installation.url) }
            }
        }
    }
}

/** Une demande de badge qui attend, là où l'on ne la traite pas (`FileDemandesAcces.svelte`) : un seul geste, « Traiter ». */
@Composable
internal fun CarteDemandeEnAttente(demande: DemandeLigne, ou: OuTraiter) = Carte(Modifier.testTag(ReperesValidations.commande(demande.id))) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(demande.demandeurNom, style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text)
        Precision(
            listOfNotNull(
                demande.batimentSituation?.takeIf { it.isNotBlank() }, demande.lot, DemandesDeBadge.objet(demande.quantite, demande.typeLibelle),
                stringResource(R.string.demandes_motif, raisonDite(demande.raison?.value)),
            ).joinToString(Separateur.point),
        )
        demande.commentaire?.takeIf { it.isNotBlank() }?.let { Precision(it) }
        FlowCapsules(espace = 8.dp) {
            Note(FormatsDuSite.dateCourte(demande.creeLe.toInstant()))
            EtatDeDemande(demande)
            if (demande.sansCompte == true) PastilleTeinte(stringResource(R.string.espacecs_badges_sans_compte), "badge-gray", compacte = true)
        }
        val ouvrir = ou.ouvrir
        val repere = ReperesValidations.traiter(demande.id)
        if (ouvrir == null) return@Column RenvoiAuSite(stringResource(R.string.demandes_traiter), ou.auSite(demande.id), repere)
        val dit = stringResource(R.string.demandes_traiter_de, demande.demandeurNom)
        BoutonDeCarte(R.string.demandes_traiter, Modifier.semantics { contentDescription = dit }.testTag(repere), principal = true) { ouvrir(demande.id) }
    }
}
