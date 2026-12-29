// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.FeuillePleine
import fr.coprofirst.app.commun.Nom
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.masquages.Masquage
import fr.coprofirst.app.commun.masquages.ReperesMasquage
import fr.coprofirst.app.commun.masquages.ServiceMasquages
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.rememberEnvoi
import java.time.Instant

/**
 * Profil › Personnes masquées (#282), comme l'iOS (`PersonnesMasqueesView`) et le site
 * (`PersonnesMasquees.svelte`) : les résidents dont on masque ce qu'ils publient, et « Ne plus
 * masquer ». Le masque se POSE depuis une publication ; il se défait ici, et seulement ici —
 * l'endroit qu'annonce la confirmation. Une liste vide, en erreur ou en cours : `Chargement`,
 * jamais un « personne » qui prendrait un échec pour une absence. Celui qu'on ne masque plus
 * quitte la liste sans la relire (le site fait de même). Un geste à la fois, tenu par la
 * feuille : elle ne se ferme pas avant sa fin (#506).
 */
@Composable
internal fun FeuillePersonnesMasquees(service: ServiceMasquages, fermer: () -> Unit) {
    val avis = remember { AvisDuGeste() }
    val envoi = rememberEnvoi()
    FeuillePleine(stringResource(R.string.masquage_titre_liste), ReperesProfil.MASQUEES_OK, fermer, enCours = envoi.enCours) {
        AvisEphemere(avis) {
            Chargement(
                charger = { service.masques() },
                squelette = { ListeDesMasques(listOf(Masquage(0, stringResource(R.string.squelette_prenom_nom_affiche), Instant.EPOCH)), service, avis, envoi) },
            ) { masques, _ -> ListeDesMasques(masques, service, avis, envoi) }
        }
    }
}

@Composable
private fun ListeDesMasques(masques: List<Masquage>, service: ServiceMasquages, avis: AvisDuGeste, envoi: Envoi) {
    var retires by remember { mutableStateOf(emptySet<Int>()) }
    val restants = masques.filter { it.auteurId !in retires }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Mise.marge, vertical = Mise.ecart),
        verticalArrangement = Arrangement.spacedBy(Mise.ecart),
    ) {
        if (restants.isEmpty()) {
            EtatVide(
                stringResource(R.string.masquage_personne),
                icone = Icons.Outlined.VisibilityOff,
                explication = stringResource(R.string.masquage_ou_se_trouve),
            )
        }
        restants.forEach { masque -> LigneMasque(masque, service, avis, envoi) { retires = retires + masque.auteurId } }
        Note(stringResource(R.string.masquage_aide))
    }
}

/** Le nom, depuis quand, puis « Ne plus masquer » — dessous quand la place manque, comme l'iOS (`RangeeAGeste`) : un nom ne se coupe pas (#797). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LigneMasque(masque: Masquage, service: ServiceMasquages, avis: AvisDuGeste, envoi: Envoi, retire: () -> Unit) {
    val ressources = LocalResources.current
    FlowRow(
        Modifier.fillMaxWidth().testTag(ReperesMasquage.masque(masque.auteurId)),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(Mise.proche),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.padding(end = Mise.ecart)) {
            Nom(masque.auteur)
            Note(stringResource(R.string.masquage_depuis, FormatsDuSite.date(masque.creeLe)))
        }
        val geste = gesteEnLigne(!envoi.enCours)
        val libelle = stringResource(R.string.masquage_ne_plus_masquer_qui, masque.auteur)
        OutlinedButton(
            onClick = {
                envoi.lancer(echec = { avis.dire(it.phrase(ressources), TonAvis.Erreur) }) {
                    service.demasquer(masque.auteurId)
                    retire()
                    avis.dire(ressources.getString(R.string.masquage_demasque, masque.auteur))
                }
            },
            enabled = geste.actif,
            modifier = geste.modifier.heightIn(min = Mise.cible).semantics { contentDescription = libelle }
                .testTag(ReperesMasquage.demasquer(masque.auteurId)),
        ) { Text(stringResource(R.string.masquage_ne_plus_masquer)) }
    }
}
