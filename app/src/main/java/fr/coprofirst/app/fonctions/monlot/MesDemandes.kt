// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.CommandeAccesCreate.Raison
import fr.coprofirst.api.modeles.CommandeSuivie
import fr.coprofirst.api.modeles.CommandeSuivie.Suivi
import fr.coprofirst.api.modeles.ConditionsCommande
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AuxDeuxBords
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.BoutonDeCarte
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.EnteteRequis
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.LocalHorsLigne
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Nom
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.acces.DemandesDeBadge
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.acces.raisonDite
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.ErreurService

/** Les repères du suivi d'une demande (#812) ; l'app iOS prend les mêmes (coprofirst-ios#908). */
object ReperesMesDemandes {
    fun demande(id: Int) = "acces.demande.$id"
    fun listeAJour(id: Int) = "acces.demande.$id.liste"
    fun raison(code: String) = "acces.demande.raison.$code"
    const val COMMENTAIRE = "acces.demande.commentaire"
    const val FACTURATION = "acces.demande.facturation"
}

/**
 * « Mes demandes » (`MesDemandesAcces.svelte`, coprofirst#4370, #812) : ce qu'on a demandé, où ça en est, et où retrouver le badge
 * remis. Les deux types ensemble, sous chaque onglet : on suit une demande, pas un type. Rien de demandé : la section se tait. Quand le
 * conseil demande de relire la liste de ses badges, la réponse se donne ici ; elle ne retient pas la demande.
 *
 * 🔒 Lues au serveur seul : hors ligne, la section se tait — ces demandes et leurs commentaires ne se gardent pas sur l'appareil.
 */
@Composable
internal fun MesDemandes(service: ServiceMesDemandes, version: Int, avis: AvisDuGeste) {
    if (!service.offertes || LocalHorsLigne.current.consultation != null) return
    val chargeur = rememberChargement(service::lire, version)
    val envoi = rememberEnvoi()
    val ressources = LocalResources.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (val lues = chargeur.etat) {
            EtatChargement.EnCours -> Unit
            is EtatChargement.Echec -> {
                Intertitre(stringResource(R.string.demandes_mes_demandes))
                Precision(stringResource(R.string.demandes_mes_illisibles))
                MessageErreur(lues.erreur, reessayer = chargeur::reessayer)
            }
            is EtatChargement.Pret -> if (lues.valeur.isNotEmpty()) {
                Intertitre(stringResource(R.string.demandes_mes_demandes))
                Carte {
                    lues.valeur.forEachIndexed { rang, demande ->
                        if (rang > 0) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = LocalCouleurs.current.border)
                        LigneSuivie(demande, envoi.enCours) {
                            envoi.lancer(echec = { avis.dire(it.phrase(ressources), TonAvis.Erreur) }) {
                                val maj = service.listeVerifiee(demande.id)
                                (chargeur.etat as? EtatChargement.Pret)?.valeur?.let { liste ->
                                    chargeur.etat = EtatChargement.Pret(liste.map { if (it.id == maj.id) maj else it })
                                }
                                avis.dire(ressources.getString(R.string.demandes_liste_merci))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** La teinte de l'état, servi avec son libellé ; un état que cette version ne connaît pas garde le sien, en gris. */
private fun Suivi.teinte(): String = when (this) {
    Suivi.EN_PREPARATION -> "badge-blue"
    Suivi.REMISE, Suivi.TERMINEE -> "badge-green"
    Suivi.REFUSEE -> "badge-red"
    Suivi.RECUE, Suivi.UNKNOWN_DEFAULT_OPEN_API -> "badge-gray"
}

@Composable
private fun LigneSuivie(demande: CommandeSuivie, enCours: Boolean, listeAJour: () -> Unit) {
    Column(Modifier.fillMaxWidth().animateContentSize().testTag(ReperesMesDemandes.demande(demande.id)), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AuxDeuxBords(ecart = 4.dp) {
                Nom(DemandesDeBadge.objet(demande.quantite, demande.typeLibelle) + Separateur.tiret + demande.lot)
                PastilleTeinte(demande.suiviLibelle, demande.suivi.teinte(), compacte = true)
            }
            Note(
                listOfNotNull(
                    stringResource(R.string.demandes_demande_le, FormatsDuSite.date(demande.creeLe.toInstant())),
                    demande.raison?.let { stringResource(R.string.demandes_motif, raisonDite(it.value)) },
                    demande.codes.joinToString(", ").ifEmpty { null },
                ).joinToString(Separateur.point),
            )
            demande.remise?.takeIf { it.isNotBlank() }?.let { Precision(it) }
            demande.motif?.takeIf { it.isNotBlank() }?.let { Precision(it) }
            demande.motifRefus?.let { Precision(stringResource(R.string.demandes_motif_du_refus, it)) }
        }
        if (demande.aVerifier == true) {
            EncartAvertissement {
                Text(stringResource(R.string.demandes_a_verifier), color = LocalCouleurs.current.warningTexte)
                val enLigne = gesteEnLigne()
                BoutonDeCarte(
                    R.string.demandes_liste_a_jour, enLigne.modifier.testTag(ReperesMesDemandes.listeAJour(demande.id)),
                    actif = enLigne.actif, enCours = enCours, onClick = listeAJour,
                )
            }
        }
    }
}

/** Pourquoi, et une précision (`FormulaireDemandeAcces.svelte`) : le motif est requis, le commentaire se lit par le demandeur et le conseil. */
@Composable
internal fun MotifEtCommentaire(raison: Raison?, choisir: (Raison) -> Unit, commentaire: String, ecrire: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EnteteRequis(stringResource(R.string.monlot_motif), vide = raison == null)
        FlowCapsules(Modifier.selectableGroup(), espace = 8.dp) {
            DemandesDeBadge.raisons.forEach { (valeur, libelle) ->
                Pastille(stringResource(libelle), raison == valeur, Modifier.testTag(ReperesMesDemandes.raison(valeur.value)), role = Role.RadioButton) { choisir(valeur) }
            }
        }
    }
    OutlinedTextField(
        value = commentaire,
        onValueChange = { ecrire(it.take(DemandesDeBadge.COMMENTAIRE_MAX)) },
        label = { Text(stringResource(R.string.espacecs_badges_commentaire)) },
        placeholder = { Text(stringResource(R.string.demandes_commentaire_indication)) },
        supportingText = { Text(stringResource(R.string.demandes_commentaire_aide)) },
        minLines = 2,
        maxLines = 6,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().testTag(ReperesMesDemandes.COMMENTAIRE),
    )
}

/**
 * Ce que le syndic facturera, et à qui : lu avant d'envoyer. Illisible, l'encart se tait — il n'annonce pas « gratuit » —, et l'envoi
 * reste possible.
 */
@Composable
internal fun AnnonceDeFacturation(service: ServiceMesDemandes, lot: Int?, type: TypeAcces, quantite: Int) {
    var conditions by remember { mutableStateOf<ConditionsCommande?>(null) }
    LaunchedEffect(lot) {
        conditions = null
        conditions = try {
            lot?.let { service.conditions(it) }
        } catch (_: ErreurService) {
            null
        }
    }
    val annonce = conditions?.annonce(type, quantite) ?: return
    val montant = annonce.centimes?.let { FormatsDuSite.montant(it / 100.0) }
    EncartAvertissement(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.testTag(ReperesMesDemandes.FACTURATION)) {
        val couleur = LocalCouleurs.current.warningTexte
        val titre = when {
            !annonce.auBailleur -> stringResource(R.string.demandes_vous_facturera, montant.orEmpty())
            montant == null -> stringResource(R.string.demandes_bailleur)
            else -> stringResource(R.string.demandes_bailleur_montant, montant)
        }
        Note(titre, couleur = couleur, fort = true)
        if (annonce.auBailleur) Note(stringResource(R.string.demandes_bailleur_suite), couleur = couleur)
    }
}
