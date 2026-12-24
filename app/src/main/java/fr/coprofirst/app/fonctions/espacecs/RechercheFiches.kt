// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.Choix
import fr.coprofirst.api.modeles.FiltresRecherche
import fr.coprofirst.api.modeles.LigneRecherche
import fr.coprofirst.api.modeles.ResultatRecherche
import fr.coprofirst.api.modeles.TypeLien
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.ChampRecherche
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.PastilleDeroulante
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.acces.nomDeLot
import fr.coprofirst.app.commun.acces.nommeParLaPorte
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.ListeDOnglet
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet
import fr.coprofirst.app.commun.onglets.lignesDOnglet
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.monlot.SqueletteFiche

/** Une ligne trouvée et son rang servi : deux personnes sans compte peuvent mener au même lot, le rang les distingue. */
internal data class LigneTrouvee(val rang: Int, val servie: LigneRecherche) {
    /**
     * La fiche qu'elle ouvre : celle d'une personne sans compte à sa référence servie — à défaut (une installation d'avant
     * le contrat 4.2.0), celle de son lot (`type` et `id`). `null` : un type que l'app ne connaît pas, elle se lit sans s'ouvrir.
     */
    val fiche: FicheVisee?
        get() = viseeSansCompte(servie.ficheSansCompte) ?: TypeFiche.entries.firstOrNull { it.code == servie.type }?.let { FicheVisee(it, servie.id) }

    /** Ce qui la situe ; une personne sans compte n'en a pas, sa pastille le dit (`RechercheFiches.svelte`). */
    val situation: String? get() = servie.sousTitre?.takeIf { it.isNotBlank() && servie.sansCompte != true }
}

/** Les lignes que le texte tapé retient : il filtre la liste REÇUE, aucune frappe ne part sur le réseau. */
internal fun ResultatRecherche.retenues(recherche: String): List<LigneTrouvee> =
    lignes.orEmpty().mapIndexed(::LigneTrouvee).filter { (_, l) ->
        Recherche.contientTousLesMots(listOf(l.titre, l.sousTitre) + l.liens.orEmpty(), recherche)
    }

/**
 * La recherche du conseil (`RechercheFiches.svelte`) : des personnes ou des lots, des filtres qui se cumulent, puis
 * les lignes trouvées, chacune vers sa fiche. Une personne SANS compte a la sienne (#674).
 */
@Composable
internal fun RechercheFiches(
    contexte: ContexteOnglet,
    chargeur: Chargeur<ResultatRecherche>,
    criteres: CriteresFiches,
    choisir: (CriteresFiches) -> Unit,
    recherche: String,
    chercher: (String) -> Unit,
    ouvrir: (FicheVisee) -> Unit,
) {
    val charge = (chargeur.etat as? EtatChargement.Pret)?.valeur
    // Un filtre changé relit la liste : les choix des filtres restent ceux de la dernière réponse d'ici là.
    var choix by remember { mutableStateOf(charge?.filtres) }
    SideEffect { charge?.filtres?.let { choix = it } }
    val trouvees = remember(charge, recherche) { charge?.retenues(recherche) }
    ListeDOnglet(contexte) {
        blocDOnglet("filtres") { Filtres(choix, criteres, choisir, recherche, chercher, trouvees?.size) }
        chargementDOnglet(chargeur, squelette = { SqueletteFiche() }) {
            resultats(trouvees.orEmpty(), criteres.lots, contexte.session.installation.nommeParLaPorte, ouvrir)
        }
    }
}

@Composable
private fun Filtres(
    choix: FiltresRecherche?,
    criteres: CriteresFiches,
    choisir: (CriteresFiches) -> Unit,
    recherche: String,
    chercher: (String) -> Unit,
    trouvees: Int?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChampRecherche(recherche, chercher, stringResource(R.string.fiches_recherche), ReperesFiches.RECHERCHE)
        FlowCapsules(espace = 8.dp) {
            Pastille(stringResource(R.string.fiches_personnes), !criteres.lots, Modifier.testTag(ReperesFiches.PERSONNES), trouvees) {
                choisir(criteres.copy(lots = false))
            }
            Pastille(stringResource(R.string.fiches_lots), criteres.lots, Modifier.testTag(ReperesFiches.LOTS), trouvees) {
                choisir(criteres.copy(lots = true))
            }
        }
        Libelle(stringResource(R.string.fiches_ou))
        FlowCapsules(espace = 8.dp) {
            Deroulante(choix?.batiments.options(), criteres.batiment, R.string.fiches_tous_batiments, ReperesFiches.BATIMENT) { choisir(criteres.copy(batiment = it)) }
            Deroulante(choix?.etages.options(), criteres.etage, R.string.fiches_tous_etages, ReperesFiches.ETAGE) { choisir(criteres.copy(etage = it)) }
            Deroulante(choix?.natures.options(), criteres.nature, R.string.fiches_toutes_natures, ReperesFiches.NATURE) { choisir(criteres.copy(nature = it)) }
        }
        Libelle(stringResource(R.string.fiches_situation))
        FlowCapsules(espace = 8.dp) {
            Deroulante(liens(), criteres.lien, R.string.fiches_tous_liens, ReperesFiches.LIEN) { choisir(criteres.copy(lien = it)) }
            Deroulante(ouiNon(R.string.fiches_bail_en_cours, R.string.fiches_sans_bail), criteres.bail, R.string.fiches_avec_ou_sans_bail, ReperesFiches.BAIL) {
                choisir(criteres.copy(bail = it))
            }
            Deroulante(ouiNon(R.string.fiches_avec_badge, R.string.fiches_sans_badge), criteres.badge, R.string.fiches_avec_ou_sans_badge, ReperesFiches.BADGE) {
                choisir(criteres.copy(badge = it))
            }
            // Un seul choix : la pastille se retient d'un toucher et se relâche d'un autre, sans menu.
            Pastille(stringResource(R.string.fiches_a_verifier_seulement), criteres.aVerifier, Modifier.testTag(ReperesFiches.A_VERIFIER)) {
                choisir(criteres.copy(aVerifier = !criteres.aVerifier))
            }
        }
        if (criteres.filtre) {
            TextButton({ choisir(criteres.effaces()) }, Modifier.testTag(ReperesFiches.EFFACER)) { Text(stringResource(R.string.fiches_tout_effacer)) }
        }
    }
}

@Composable
private fun <T : Any> Deroulante(options: List<Pair<T, String>>, choisie: T?, @StringRes tous: Int, repere: String, choisir: (T?) -> Unit) =
    PastilleDeroulante(options, choisie, stringResource(tous), Modifier.testTag(repere), choisir = choisir)

private fun List<Choix>?.options(): List<Pair<String, String>> = orEmpty().map { it.valeur to it.libelle }

@Composable
private fun ouiNon(@StringRes oui: Int, @StringRes non: Int): List<Pair<Boolean, String>> =
    listOf(true to stringResource(oui), false to stringResource(non))

/**
 * Le lien d'un compte à un lot (`typesLien`, généré, #677), dans l'ordre du site ; un code que le client ne connaît pas ne se
 * demanderait pas au serveur : il ne s'offre pas.
 */
internal fun liens(): List<Pair<TypeLien, String>> = TablesEspaceCS.typesLien.mapNotNull { (code, libelle) ->
    TypeLien.entries.firstOrNull { it.value == code }?.let { it to libelle }
}

private fun LazyListScope.resultats(trouvees: List<LigneTrouvee>, lots: Boolean, parLaPorte: Boolean, ouvrir: (FicheVisee) -> Unit) {
    if (trouvees.isEmpty()) {
        blocDOnglet("vide") {
            EtatVide(
                stringResource(if (lots) R.string.fiches_aucun_lot else R.string.fiches_aucune_personne),
                icone = Icons.Outlined.SearchOff,
                explication = stringResource(R.string.fiches_rien_ne_correspond),
            )
        }
        return
    }
    lignesDOnglet(trouvees, { it.rang }) { LigneDeRecherche(it, lots, parLaPorte, ouvrir) }
    blocDOnglet("compte") {
        val n = trouvees.size
        Text(
            pluralStringResource(if (lots) R.plurals.fiches_compte_lots else R.plurals.fiches_compte_personnes, n, FormatsDuSite.nombre(n)),
            style = MaterialTheme.typography.bodySmall,
            color = LocalCouleurs.current.textMuted,
            modifier = Modifier.testTag(ReperesFiches.COMPTE),
        )
    }
}

/** Une ligne trouvée : son titre et ses pastilles, ce qui la situe, puis ses liens (ses lots, ou ses occupants si l'on cherche des `lots`). */
@Composable
private fun LigneDeRecherche(ligne: LigneTrouvee, lots: Boolean, parLaPorte: Boolean, ouvrir: (FicheVisee) -> Unit) {
    val couleurs = LocalCouleurs.current
    val servie = ligne.servie
    val fiche = ligne.fiche
    Carte(
        Modifier.testTag(ReperesFiches.trouvee(ligne.rang)),
        ouvrir = fiche?.let { { ouvrir(it) } },
        action = stringResource(R.string.fiches_ouvrir),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (lots) nomDeLot(servie.titre, parLaPorte) else servie.titre, style = MaterialTheme.typography.titleMedium, color = couleurs.text)
                if (servie.sansCompte == true) PastilleSansCompte()
                servie.nbAVerifier?.takeIf { it > 0 }?.let { PastilleAVerifier(it) }
            }
            ligne.situation?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted) }
            servie.liens.orEmpty().takeIf { it.isNotEmpty() }?.let {
                val joints = it.joinToString(Separateur.point)
                Text(if (lots) joints else nomDeLot(joints, parLaPorte), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
            }
        }
    }
}

/** « Sans compte » : seuls un bail ou le fichier des lots la nomment. */
@Composable
internal fun PastilleSansCompte() = PastilleTeinte(stringResource(R.string.espacecs_badges_sans_compte), "badge-gray", compacte = true)

@Composable
internal fun PastilleAVerifier(nombre: Int) =
    PastilleTeinte(stringResource(R.string.fiches_n_a_verifier, FormatsDuSite.nombre(nombre)), "badge-orange", compacte = true)
