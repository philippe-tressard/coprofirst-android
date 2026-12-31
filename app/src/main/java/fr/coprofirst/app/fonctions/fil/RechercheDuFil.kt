// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.fil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BilanRecherche
import fr.coprofirst.app.commun.ChampRecherche
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.RechercheServie
import fr.coprofirst.app.commun.fil.DossierTrouve
import fr.coprofirst.app.commun.fil.ElementDuFil
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.commun.texte.TexteDuSite

internal const val REPERE_RECHERCHE_DU_FIL = "fil.recherche"

/** La réponse du serveur à une recherche du fil. */
internal typealias ReponseDuFil = RechercheServie.Reponse<List<DossierTrouve>>

/**
 * La recherche du fil (#835), à la règle du site (`recherche-fil.ts`, coprofirst#4429) :
 *
 * - une carte de dossier ou d'actualité (`meta.ticketId`) suit le SERVEUR, la recherche de la page Dossiers : lui seul lit
 *   les suites, les messages et les pièces jointes ;
 * - toute autre carte se cherche dans ce qu'elle montre, pliée puis ouverte (`Recherche.contientTousLesMots`).
 *
 * Les deux se jugent sur le terme auquel le serveur a répondu, jamais sur la frappe : la liste change en une fois. Sans
 * réponse, ou sur un refus, le fil reste entier.
 */
internal object RechercheDuFil {
    /** Les cartes trouvées, dans l'ordre du fil. `urgent` : le mot de la rubrique d'une urgence. */
    fun trouvees(elements: List<ElementDuFil>, reponse: ReponseDuFil?, urgent: String): List<ElementDuFil> {
        val dossiers = reponse?.resultats?.mapTo(HashSet()) { it.id } ?: return elements
        return elements.filter { element ->
            element.meta.ticketId?.let { it in dossiers } ?: Recherche.contientTousLesMots(textes(element, urgent), reponse.terme)
        }
    }

    /** Ce qui a fait trouver le dossier de cette carte. */
    fun pour(element: ElementDuFil, reponse: ReponseDuFil?): DossierTrouve? =
        element.meta.ticketId?.let { id -> reponse?.resultats?.firstOrNull { it.id == id } }

    private fun textes(element: ElementDuFil, urgent: String) = listOf(
        element.titre, element.detail?.let(TexteDuSite::apercu), element.nature.libelle, urgent.takeIf { element.urgent }, element.meta.fichierNom,
    )
}

/**
 * En tête du fil : le champ, puis le nombre de cartes trouvées — ou le refus du serveur, qui ne se lit jamais comme « rien
 * trouvé ».
 */
@Composable
internal fun EnTeteDeRecherche(parcours: ParcoursFil, compte: Int, reessayer: () -> Unit) {
    val reponse = parcours.cherche.reponse
    Column(Modifier.padding(horizontal = Mise.marge).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChampRecherche(parcours.recherche, { parcours.recherche = it }, stringResource(R.string.fil_rechercher), REPERE_RECHERCHE_DU_FIL)
        when {
            reponse == null -> Unit
            reponse.echec != null -> MessageErreur(stringResource(R.string.fil_recherche_refusee, reponse.echec.phrase()), reessayer = reessayer)
            else -> BilanRecherche(pluralStringResource(R.plurals.fil_recherche_compte, compte, compte))
        }
    }
}

/** Rien de trouvé, avec le terme jugé. */
@Composable
internal fun RienDeTrouve(terme: String) = EtatVide(
    stringResource(R.string.fil_recherche_vide, terme), icone = Icons.Outlined.Search, explication = stringResource(R.string.fil_recherche_vide_aide),
)
