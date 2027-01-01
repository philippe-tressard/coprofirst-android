// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.DemandeLigne
import fr.coprofirst.api.modeles.StatutCommande
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AuxDeuxBords
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.EnTeteQuiSeMontre
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Nom
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.acces.DemandesDeBadge
import fr.coprofirst.app.commun.acces.EtatDeDemande
import fr.coprofirst.app.commun.acces.raisonDite
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet
import fr.coprofirst.app.commun.onglets.lignesDOnglet

/** Les repères des demandes et du stock (#812) ; l'app iOS prend les mêmes (coprofirst-ios#908). */
object ReperesDemandes {
    const val CLOSES = "cs.demandes.closes"
    const val VIDE = "cs.demandes.vide"
    const val SAISIR = "cs.demandes.saisir"
    const val SAISIR_DEMANDEUR = "cs.demandes.saisir.demandeur"
    fun saisirPour(rang: Int) = "cs.demandes.saisir.demandeur.$rang"
    const val SAISIR_ENREGISTRER = "cs.demandes.saisir.enregistrer"
    const val SAISIR_ABANDONNER = "cs.demandes.saisir.abandonner"
    fun carte(demande: Int) = "cs.demande.$demande"
    fun etape(demande: Int, cle: String) = "cs.demande.$demande.etape.$cle"

    /** Un geste de la demande dépliée ; il n'y en a qu'une. */
    fun geste(nom: String) = "cs.demande.$nom"
    fun code(code: String) = "cs.demande.code.$code"
    fun ancien(id: Int) = "cs.demande.ancien.$id"
    fun remettant(id: Int) = "cs.demande.remettant.$id"
    fun lieu(code: String) = "cs.demande.lieu.$code"
    const val RECHERCHE = "cs.demande.recherche"
    const val APERCU = "cs.demande.apercu.envoyer"

    const val STOCK = "cs.stock"
    const val STOCK_AJOUTER = "cs.stock.ajouter"
    const val STOCK_ENVOYER = "cs.stock.envoyer"
    const val STOCK_ENREGISTRER = "cs.stock.enregistrer"
    const val STOCK_ABANDONNER = "cs.stock.abandonner"
    fun stockLigne(cle: String) = "cs.stock.$cle"
    fun stockCase(cle: String) = "cs.stock.case.$cle"
}

/**
 * « Demandes à traiter » (`DemandesATraiter.svelte`, coprofirst#4370, #812), au-dessus de la liste des badges : les demandes ouvertes,
 * les plus anciennes d'abord, et celles qui sont closes, lues quand on les demande. Une seule carte dépliée à la fois.
 */
internal fun LazyListScope.demandesATraiter(gestes: GestesDemandes, sur: SurDemande) {
    val lues = gestes.lues
    // Le titre et son geste en un seul bloc : les rangs de `RangsDesDemandes` n'en comptent qu'un.
    blocDOnglet("demandes") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TitreDeBloc(stringResource(R.string.demandes_a_traiter))
            if (gestes.service.saisissables) {
                val enLigne = gesteEnLigne()
                BoutonContour(R.string.demandes_saisir, enLigne.modifier.testTag(ReperesDemandes.SAISIR), actif = enLigne.actif) { gestes.vue.saisie = true }
            }
        }
    }
    chargementDOnglet(lues.ouvertes, squelette = { SqueletteDemande() }, cle = "-demandes") { ouvertes ->
        lesDemandes(ouvertes, R.string.demandes_aucune, "ouvertes", gestes, sur)
        blocDOnglet("demandes-closes") {
            val vue = gestes.vue
            EnTeteDepliable(
                vue.closes, stringResource(if (vue.closes) R.string.avis_replier else R.string.avis_deplier), vue::basculerCloses, Modifier.testTag(ReperesDemandes.CLOSES),
            ) {
                val compte = lues.closes.lu()?.let { Separateur.point + it.size }.orEmpty()
                Libelle(stringResource(R.string.demandes_closes) + compte, Modifier.weight(1f))
            }
        }
        if (gestes.vue.closes) {
            chargementDOnglet(lues.closes, squelette = { SqueletteDemande() }, cle = "-closes") { closes ->
                lesDemandes(closes.orEmpty(), R.string.demandes_aucune_close, "closes", gestes, sur)
            }
        }
    }
}

/**
 * Le rang de la carte d'une demande dans la liste, et celui du stock qui suit : `demandesATraiter` les pose dans cet ordre. `tete` : ce
 * qui précède.
 */
internal class RangsDesDemandes(private val tete: Int, private val ouvertes: List<DemandeLigne>?, private val closes: List<DemandeLigne>?, closesVues: Boolean) {
    private val dOuvertes = blocs(ouvertes)

    /** Le titre, les ouvertes, puis l'en-tête des closes et les siennes. */
    val stock: Int = tete + 1 + dOuvertes + if (ouvertes == null) 0 else 1 + if (closesVues) blocs(closes) else 0

    fun de(demande: Int): Int? = rang(ouvertes, demande)?.let { tete + 1 + it } ?: rang(closes, demande)?.let { tete + 2 + dOuvertes + it }

    /** Une liste vide, pas lue ou illisible le dit en un bloc. */
    private fun blocs(liste: List<DemandeLigne>?) = liste.orEmpty().size.coerceAtLeast(1)

    private fun rang(liste: List<DemandeLigne>?, demande: Int) = liste.orEmpty().indexOfFirst { it.id == demande }.takeIf { it >= 0 }
}

private fun LazyListScope.lesDemandes(demandes: List<DemandeLigne>, @StringRes vide: Int, cle: String, gestes: GestesDemandes, sur: SurDemande) {
    if (demandes.isEmpty()) blocDOnglet("vide-$cle") { Precision(stringResource(vide), Modifier.testTag(ReperesDemandes.VIDE)) }
    lignesDOnglet(demandes, { "$cle-${it.id}" }) { CarteDemande(it, gestes, sur) }
}

/** Repliée : quoi, pour quel lot, qui, pourquoi, où elle en est ; dépliée, ses étapes (`CarteDemande.svelte`). */
@Composable
private fun CarteDemande(demande: DemandeLigne, gestes: GestesDemandes, sur: SurDemande) {
    val ouverte = gestes.vue.ouverte == demande.id
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EnTeteQuiSeMontre(
                ouverte, stringResource(if (ouverte) R.string.avis_replier else R.string.avis_deplier),
                { gestes.vue.basculer(demande.id) }, ReperesDemandes.carte(demande.id),
            ) {
                AuxDeuxBords(ecart = 4.dp) {
                    Nom(DemandesDeBadge.objet(demande.quantite, demande.typeLibelle) + Separateur.tiret + demande.lot)
                    EtatDeDemande(demande)
                }
                if (demande.sansCompte == true) PastilleTeinte(stringResource(R.string.espacecs_badges_sans_compte), "badge-gray", compacte = true)
                Note(listOf(demande.demandeurNom, stringResource(R.string.demandes_motif, raisonDite(demande.raison?.value))).joinToString(Separateur.point))
                Note(FormatsDuSite.date(demande.creeLe.toInstant()))
                demande.commentaire?.takeIf { !ouverte && it.isNotBlank() }?.let { Precision(it) }
            }
            if (ouverte) CorpsDemande(demande.id, gestes, sur)
        }
    }
}

@Composable
private fun SqueletteDemande() = Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
    repeat(2) {
        Carte {
            Nom(stringResource(R.string.squelette_demandeur))
            Note(stringResource(R.string.squelette_batiment))
        }
    }
}

/** Une demande encore à traiter. */
internal val StatutCommande.ouverte: Boolean get() = this == StatutCommande.EN_ATTENTE

/** Ce que l'écran sait de plus que la demande. */
internal class SurDemande(
    /** Le nom de la résidence : l'une des deux affectations se fait ici. */
    val nomIci: String,
    /** Le compte connecté : la remise le propose d'abord. */
    val moi: Int?,
    /** Le rôle servi : effacer une demande est à l'administrateur seul. */
    val administrateur: Boolean,
    /** L'onglet sur le site, pour une étape que l'app ne connaît pas. */
    val lienDuSite: String?,
)
