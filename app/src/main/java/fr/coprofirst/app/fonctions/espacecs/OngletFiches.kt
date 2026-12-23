// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.ListeDOnglet
import fr.coprofirst.app.commun.onglets.RenvoiAuSite
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet
import fr.coprofirst.app.commun.rememberChargement

/**
 * Espace CS › Fiches (onglet `fiches`, `OngletFiches.svelte`, coprofirst#3780, #661), en LECTURE : la recherche à
 * filtres combinés, puis la fiche complète d'une personne, inscrite ou sans compte (#674), ou d'un lot, et d'une fiche à
 * l'autre par ses liens.
 *
 * Comme sur le site, la fiche s'ouvre DANS l'onglet : la recherche et ses filtres restent tels qu'on les a
 * laissés. Le « retour » du système remonte de fiche en fiche, puis à la recherche ; « Retour à la recherche »
 * y va droit. Chaque fiche garde son défilement tant qu'elle est sous une autre.
 *
 * Une installation plus ancienne que [fr.coprofirst.app.session.VersionContrat.FICHES] ne nomme pas tous les
 * occupants d'un lot : l'onglet le dit et renvoie au site, plutôt que d'en taire un.
 *
 * Divergence déclarée (d'étape, coprofirst-ios#765) : l'iOS n'ouvre pas encore la fiche d'une personne sans compte, il
 * mène à celle de son lot.
 */
@Composable
fun OngletFiches(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceFichesApi(contexte.session) }
    if (service.servies) Fiches(contexte, service) else FichesPasEncoreServies(contexte)
}

@Composable
private fun Fiches(contexte: ContexteOnglet, service: ServiceFiches) {
    var criteres by rememberSaveable { mutableStateOf(CriteresFiches()) }
    var recherche by rememberSaveable { mutableStateOf("") }
    var ouvertes by rememberSaveable { mutableStateOf<List<FicheVisee>>(emptyList()) }
    val ecrans = rememberSaveableStateHolder()
    // Lue ici, au-dessus de la fiche : revenir à la recherche la retrouve, sans la relire.
    val resultat = rememberChargement({ service.chercher(criteres) }, criteres to contexte.actualisation)
    fun revenir(profondeur: Int) {
        (ouvertes.size downTo profondeur + 1).forEach { ecrans.removeState(it) }
        ouvertes = ouvertes.take(profondeur)
    }
    BackHandler(enabled = ouvertes.isNotEmpty()) { revenir(ouvertes.size - 1) }
    val ouvrir: (FicheVisee) -> Unit = { ouvertes = ouvertes + it }
    val visee = ouvertes.lastOrNull()
    // La clé est la profondeur : 0 est la recherche, et une fiche rouverte repart du haut.
    ecrans.SaveableStateProvider(ouvertes.size) {
        if (visee == null) {
            RechercheFiches(contexte, resultat, criteres, { criteres = it }, recherche, { recherche = it }, ouvrir)
        } else {
            UneFiche(contexte, service, visee, ouvrir) { revenir(0) }
        }
    }
}

/** La fiche demandée : elle se charge ici, une fois pour les trois types. */
@Composable
private fun UneFiche(contexte: ContexteOnglet, service: ServiceFiches, visee: FicheVisee, ouvrir: (FicheVisee) -> Unit, revenir: () -> Unit) {
    val chargeur = rememberChargement({ service.lire(visee) }, visee to contexte.actualisation)
    val liens = LiensDeFiche(
        courante = visee,
        fiche = ouvrir,
        affaire = { id -> lienAffaire(contexte.ouvrir, id) },
        ouvrir = contexte.ouvrir,
        adresse = contexte.session.installation.url,
    )
    ListeDOnglet(contexte) {
        blocDOnglet("retour") { RetourALaRecherche(revenir) }
        chargementDOnglet(chargeur, squelette = { SqueletteFiche() }) { lue ->
            when (lue) {
                is FicheLue.Personne -> fichePersonne(lue.donnees, liens)
                is FicheLue.Lot -> ficheLot(lue.donnees, liens)
                is FicheLue.SansCompte -> ficheSansCompte(lue.donnees, liens)
            }
        }
    }
}

@Composable
private fun FichesPasEncoreServies(contexte: ContexteOnglet) = ListeDOnglet(contexte) {
    blocDOnglet("attente") {
        Column {
            EtatVide(
                stringResource(R.string.bientot_titre),
                icone = Icons.Outlined.HourglassEmpty,
                explication = stringResource(R.string.fiches_pas_encore_servies),
            )
            RenvoiAuSite(
                stringResource(R.string.fiches_deja_sur_le_site),
                FicheVisee.ongletAuSite(contexte.session.installation.url),
                ReperesFiches.SITE,
            )
        }
    }
}

/** Le squelette d'une fiche ou d'une ligne de la recherche : une carte grisée. */
@Composable
internal fun SqueletteFiche() {
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.squelette_prenom_nom), style = MaterialTheme.typography.titleMedium)
            repeat(3) { LigneFiche(stringResource(R.string.squelette_libelle), stringResource(R.string.squelette_valeur)) }
        }
    }
}

/** Les repères des tests d'interface : ceux de l'iOS là où il en pose (`fiches.…`, `fiche.…`, coprofirst-ios#746). */
object ReperesFiches {
    const val RECHERCHE = "fiches.recherche"
    const val PERSONNES = "fiches.personnes"
    const val LOTS = "fiches.lots"
    const val BATIMENT = "fiches.filtre.batiment"
    const val ETAGE = "fiches.filtre.etage"
    const val NATURE = "fiches.filtre.nature"
    const val LIEN = "fiches.filtre.lien"
    const val BAIL = "fiches.filtre.bail"
    const val BADGE = "fiches.filtre.badge"
    const val A_VERIFIER = "fiches.filtre.averifier"
    const val EFFACER = "fiches.effacer"
    const val COMPTE = "fiches.compte"
    fun trouvee(rang: Int) = "fiches.ligne.$rang"
    const val RETOUR = "fiche.retour"
    const val SITE = "fiche.site"
    fun section(code: String) = "fiche.section.$code"

    /** Une carte d'une section, à son rang : `fiche.carte.lots.0`. */
    fun carte(code: String, rang: Int) = "fiche.carte.$code.$rang"

    /** Le lien, dans une fiche, vers une autre : `fiche.lien.lot.34`. */
    fun vers(fiche: FicheVisee) = "fiche.lien.${fiche.cle}"
    fun dossier(id: Int) = "fiche.dossier.$id"

    /** Un sondage voté, une idée, une petite annonce : le lien servi le nomme (`/sondages/4`). */
    fun participation(lien: String) = "fiche.participation.$lien"
}
