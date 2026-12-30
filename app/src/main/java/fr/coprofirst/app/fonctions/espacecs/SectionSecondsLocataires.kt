// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.ChampDate
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.monlot.Choix
import fr.coprofirst.app.fonctions.monlot.Feuille
import fr.coprofirst.app.fonctions.monlot.SectionPliee
import fr.coprofirst.app.session.ErreurService
import java.time.LocalDate

/**
 * « Deux locataires sur un même lot » (`SecondsLocataires.svelte`, coprofirst#4323, #788), entre la file et « Départs » : une même
 * famille, ou un nouveau locataire dont le prédécesseur est resté enregistré. Le serveur dit son hypothèse, le conseil la
 * confirme (« Même foyer ») ou enregistre le départ de celui qui est parti. Se tait quand aucun lot n'a deux locataires, et sur
 * une installation qui ne les sert pas. Dans l'Espace CS seulement, comme le site. `traites` : les comptes traités dans la file
 * au-dessus — valider le sien ouvre les gestes d'une carte, qui se relit.
 *
 * ⚠️ Divergence déclarée : quand l'ancien n'a aucun lot à rendre, l'iOS retient d'office le nouveau dans « Enregistrer un départ » ;
 * ici personne, le conseil désigne lui-même celui qui est parti ([SecondLocataire.parti]). Un refus de « Même foyer » s'y lit dans la
 * section ; ici par l'avis, comme les autres gestes d'une carte, car la liste relue peut être vide et emporter la section.
 */
@Composable
internal fun SectionSecondsLocataires(contexte: ContexteOnglet, traites: Int) {
    val service = remember(contexte.session) { ServiceLocatairesDuLotApi.de(contexte.session) } ?: return
    SectionSecondsLocataires(service, contexte.avis, contexte.actualisation, traites)
}

@Composable
private fun SectionSecondsLocataires(service: ServiceLocatairesDuLot, avis: AvisDuGeste, actualisation: Int, traites: Int) {
    val chargeur = rememberChargement(service::seconds, actualisation)
    val liste = remember(chargeur) { SecondsLocataires(service, chargeur) }
    LaunchedEffect(traites) { if (traites > 0) chargeur.relire() }
    val ressources = LocalResources.current
    // L'envoi et la feuille vivent ICI, au-dessus de la liste : un geste ou une relecture peut la vider, et l'emporterait avec
    // sa portée, sans rien dire — ni « Départ enregistré », ni la phrase d'un refus.
    val envoi = rememberEnvoi()
    // Il porte un cas, que `rememberSaveable` ne garde pas.
    var depart by remember(liste) { mutableStateOf<SecondLocataire?>(null) }
    when (val etat = chargeur.etat) {
        EtatChargement.EnCours -> Unit
        is EtatChargement.Echec -> Column {
            Intertitre(stringResource(R.string.locataires_seconds), ecartAuDessus = 0.dp)
            MessageErreur(etat.erreur, reessayer = chargeur::reessayer)
        }
        is EtatChargement.Pret -> if (etat.valeur.isNotEmpty()) {
            Cas(liste) { cas ->
                CarteDuCas(
                    cas, actif = !envoi.enCours,
                    memeFoyer = {
                        envoi.lancer(echec = { avis.dire(it.phrase(ressources), TonAvis.Erreur) }) {
                            liste.memeFoyer(cas)
                            avis.dire(ressources.getString(R.string.locataires_meme_foyer_enregistre))
                        }
                    },
                    partir = { depart = cas },
                )
            }
        }
    }
    depart?.let { ouvert ->
        FeuilleDepart(ouvert, liste, avis) {
            depart = null
            avis.feuilleFermee()
        }
    }
}

/** Ce qui attend le conseil, puis les foyers reconnus, repliés. */
@Composable
private fun Cas(liste: SecondsLocataires, carte: @Composable (SecondLocataire) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
        Intertitre(stringResource(R.string.locataires_seconds), ecartAuDessus = 0.dp)
        Discret(stringResource(R.string.locataires_seconds_explication))
        if (liste.aDecider.isEmpty()) Discret(stringResource(R.string.locataires_rien_a_confirmer))
        liste.aDecider.forEach { carte(it) }
        if (liste.foyers.isNotEmpty()) {
            SectionPliee(stringResource(R.string.locataires_memes_foyers, liste.foyers.size), ReperesLocataires.FOYERS) {
                Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) { liste.foyers.forEach { carte(it) } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteDuCas(cas: SecondLocataire, actif: Boolean, memeFoyer: () -> Unit, partir: () -> Unit) {
    Carte(Modifier.testTag(ReperesLocataires.cas(cas))) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Discret(situation(cas))
                cas.locataires.forEach { locataire ->
                    Column {
                        Text(locataire.nom, style = MaterialTheme.typography.titleMedium, color = LocalCouleurs.current.text)
                        Discret(situation(locataire))
                    }
                }
                PastilleTeinte(libelle(cas.hypothese), cas.hypothese.badge)
            }
            if (cas.compteAValider) {
                Discret(stringResource(R.string.locataires_valider_d_abord))
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cas.foyerAConfirmer) {
                        Geste(stringResource(R.string.locataires_meme_foyer), ReperesLocataires.memeFoyer(cas), actif, memeFoyer)
                    }
                    if (cas.partants.isNotEmpty()) {
                        Geste(stringResource(R.string.locataires_enregistrer_un_depart), ReperesLocataires.partir(cas), actif, partir)
                    }
                }
            }
        }
    }
}

/**
 * « Enregistrer un départ » : qui est parti, quel jour (aujourd'hui ou avant), et les lots qu'il rend, nommés AVANT de confirmer.
 * Un refus relit la liste : la feuille montre le cas relu ; s'il n'y est plus, ou que plus personne ne peut en être parti, elle se
 * ferme et l'avis dit pourquoi — on ne confirme pas un cas qui n'existe plus.
 */
@Composable
private fun FeuilleDepart(ouvert: SecondLocataire, liste: SecondsLocataires, avis: AvisDuGeste, fermer: () -> Unit) {
    val ressources = LocalResources.current
    val cas = liste.actuel(ouvert) ?: ouvert
    var choisi by rememberSaveable { mutableStateOf<String?>(null) }
    var sortie by remember { mutableStateOf<LocalDate>(aujourdhui()) }
    val parti = cas.parti(choisi)
    Feuille(
        R.string.locataires_enregistrer_un_depart, fermer, actif = parti != null, libelle = R.string.locataires_enregistrer_le_depart, danger = true,
        envoyer = {
            parti?.let {
                try {
                    liste.partir(cas, it, sortie)
                    avis.direApresFermeture(ressources.getString(R.string.locataires_depart_enregistre))
                } catch (refus: ErreurService.Refus) {
                    if (liste.actuel(cas)?.partants.orEmpty().isNotEmpty()) throw refus
                    avis.direApresFermeture(refus.phrase(ressources), TonAvis.Erreur)
                }
            }
        },
    ) {
        Libelle(stringResource(R.string.locataires_qui_est_parti))
        Column(Modifier.selectableGroup()) {
            cas.partants.forEach { Choix(it.nom, it.ref == parti?.ref) { choisi = it.ref } }
        }
        ChampDate(stringResource(R.string.locataires_date_du_depart), sortie, ReperesLocataires.DATE, maximum = aujourdhui()) { sortie = it }
        parti?.let { Discret(stringResource(R.string.locataires_lots_rendus, it.lots.joinToString(", "))) }
    }
}

/** Les lots, le propriétaire, et qui a confirmé le foyer. */
@Composable
private fun situation(cas: SecondLocataire): String = listOfNotNull(
    cas.lots.joinToString(", ").ifEmpty { null },
    cas.proprietaire?.let { stringResource(R.string.locataires_proprietaire, it) },
    cas.decideLe?.let {
        stringResource(R.string.locataires_confirme_par, FormatsDuSite.date(it), cas.decidePar ?: stringResource(R.string.locataires_conseil_syndical))
    },
).joinToString(Separateur.point)

/** Son arrivée si on la connaît, et son compte. */
@Composable
private fun situation(locataire: LocataireDuLot): String = listOfNotNull(
    locataire.arriveLe?.let { stringResource(R.string.locataires_arrivee_le, FormatsDuSite.date(it.toString())) },
    locataire.inscritLe?.let { stringResource(R.string.locataires_compte_cree_le, FormatsDuSite.date(it.toString())) }
        ?: stringResource(R.string.locataires_sans_compte),
    if (locataire.aValider) stringResource(R.string.locataires_compte_a_valider) else null,
).joinToString(Separateur.point)

@Composable
private fun libelle(hypothese: HypotheseLocataire): String = when (hypothese) {
    HypotheseLocataire.MemeFoyer -> stringResource(R.string.locataires_meme_foyer)
    HypotheseLocataire.Remplacement -> stringResource(R.string.locataires_remplacement_probable)
    HypotheseLocataire.AConfirmer -> stringResource(R.string.locataires_a_confirmer)
    HypotheseLocataire.Inconnue -> ReplisServis.ETAT
}

@Composable
private fun Discret(texte: String) = Text(texte, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)

/** Les repères des tests d'interface des locataires d'un même lot (#788). */
object ReperesLocataires {
    const val FOYERS = "cs.locataires.foyers"
    const val DATE = "cs.locataires.depart.date"
    const val SUCCESSIFS = "cs.locataires.successifs"
    fun cas(cas: SecondLocataire) = cas(cas.ancien.ref, cas.nouveau.ref)
    fun cas(ancien: String, nouveau: String) = "cs.locataires.$ancien.$nouveau"
    fun memeFoyer(cas: SecondLocataire) = "${cas(cas)}.meme-foyer"
    fun partir(cas: SecondLocataire) = "${cas(cas)}.depart"
}
