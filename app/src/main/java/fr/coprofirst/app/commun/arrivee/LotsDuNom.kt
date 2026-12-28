// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.LotsDuNomConfirmes
import fr.coprofirst.api.routes.AdminApi
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.LigneACocher
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat

/** Les lots que le nom de la personne ne suffit pas à lui attribuer, et qui d'autre porte ce nom (`LotsDuNom`, coprofirst#4231). */
data class LotsAuNom(val lots: List<LotPropose>, val porteurs: List<PorteurDuNom> = emptyList()) {
    /** Une autre personne a aussi le même prénom : la question ne se pose plus de la même façon. */
    val homonyme: Boolean get() = porteurs.any { it.identique }
}

/** Une autre personne du même nom de famille ; `identique` : du même prénom aussi. */
data class PorteurDuNom(val nom: String, val lots: List<String>, val identique: Boolean)

/** Ce que le CONSEIL confirme (`require_cs_or_admin`) : le serveur ne rattache pas seul un lot au seul nom de famille. */
interface ServiceLotsDuNom {
    /** GET /admin/utilisateurs/{id}/lots-du-nom. */
    suspend fun lire(compte: Int): LotsAuNom

    /** POST /admin/utilisateurs/{id}/lots-du-nom/confirmer : ces lots sont les siens ; rend ceux qui restent proposés. Un compte en attente est refusé (409). */
    suspend fun confirmer(compte: Int, lots: Collection<Int>): LotsAuNom
}

class ServiceLotsDuNomApi private constructor(private val session: SessionOuverte) : ServiceLotsDuNom {
    override suspend fun lire(compte: Int) = session.appeler { b, c -> AdminApi(b, c).getAdminUtilisateursUtilisateurIdLotsDuNom(compte).lus() }

    override suspend fun confirmer(compte: Int, lots: Collection<Int>) = session.appeler { b, c ->
        AdminApi(b, c).postAdminUtilisateursUtilisateurIdLotsDuNomConfirmer(compte, LotsDuNomConfirmes(lots.sorted())).lus()
    }

    companion object {
        /** `null` : cette installation ne les sert pas, et l'écran reste celui d'avant. */
        fun pour(session: SessionOuverte): ServiceLotsDuNom? =
            ServiceLotsDuNomApi(session).takeIf { session.installation.sert(VersionContrat.LOTS_DU_NOM) }
    }
}

private fun fr.coprofirst.api.modeles.LotsDuNom.lus() = LotsAuNom(
    lots = lignes.map { LotPropose(it.importId, it.nomDuLot, it.nomDuFichier) },
    porteurs = porteurs.map { PorteurDuNom(it.nomAffiche, it.lots, it.identique) },
)

/** Ces lots pour un compte, et ceux que le conseil a cochés : aucun d'avance. L'état vit au-dessus de l'écran qui le montre. */
@Stable
class LotsDuNomDuCompte(private val service: ServiceLotsDuNom, val compte: Int, val chargeur: Chargeur<LotsAuNom>) {
    private var coches by mutableStateOf(emptySet<Int>())

    /** `null` : pas encore lus, ou illisibles. */
    val lus: LotsAuNom? get() = (chargeur.etat as? EtatChargement.Pret)?.valeur

    /**
     * Les lots cochés, parmi ceux qui se voient. `null` tant que la liste n'est pas montrée : la validation part alors sans
     * eux, et l'annonce du serveur dit qu'il en reste à confirmer. Vide : le conseil les a vus, et aucun n'est à elle.
     */
    val retenus: Set<Int>? get() = lus?.lots?.map { it.ligne }?.filter { it in coches }?.toSet()

    fun retenir(ligne: Int, retenu: Boolean) {
        coches = if (retenu) coches + ligne else coches - ligne
    }

    suspend fun rattacher() = relireSiRefuse { chargeur.etat = EtatChargement.Pret(service.confirmer(compte, retenus.orEmpty())) }

    /** Un refus dit que la liste a changé (« relisez-les ») : elle se relit, sans quitter l'écran. */
    suspend fun <T> relireSiRefuse(geste: suspend () -> T): T = try {
        geste()
    } catch (refus: ErreurService.Refus) {
        chargeur.relire()
        throw refus
    }
}

/** `null` : l'installation ne sert pas ces lots (`service` absent). */
@Composable
fun rememberLotsDuNom(service: ServiceLotsDuNom?, compte: Int, cle: Any? = Unit): LotsDuNomDuCompte? {
    if (service == null) return null
    val chargeur = rememberChargement({ service.lire(compte) }, compte to cle)
    return remember(chargeur) { LotsDuNomDuCompte(service, compte, chargeur) }
}

/** Les lots à cocher et qui d'autre porte ce nom (`LotsDuNom.svelte`) ; rien quand il n'y en a pas. Illisibles, ils se disent sans rien bloquer autour. */
@Composable
fun LotsDuNom(lots: LotsDuNomDuCompte) {
    when (val etat = lots.chargeur.etat) {
        EtatChargement.EnCours -> Unit
        is EtatChargement.Echec -> Column(Modifier.testTag(ReperesArrivee.NOM_ILLISIBLE), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Note(stringResource(R.string.arrivee_nom_illisible))
            MessageErreur(etat.erreur, reessayer = lots.chargeur::reessayer)
        }
        is EtatChargement.Pret -> if (etat.valeur.lots.isNotEmpty()) {
            LotsProposes(
                stringResource(if (etat.valeur.homonyme) R.string.arrivee_nom_question_homonyme else R.string.arrivee_nom_question),
                etat.valeur.lots, lots.retenus.orEmpty(), ReperesArrivee::lotDuNom, lots::retenir,
            )
            Porteurs(etat.valeur.porteurs)
        }
    }
}

@Composable
private fun Porteurs(porteurs: List<PorteurDuNom>) {
    if (porteurs.isEmpty()) return
    val aucun = stringResource(R.string.fiches_aucun_lot)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Note(stringResource(R.string.arrivee_nom_porteurs))
        porteurs.forEach { Note(it.nom + Separateur.tiret + it.lots.joinToString(", ").ifEmpty { aucun }) }
    }
}

/**
 * Des lots du fichier du syndic proposés au conseil (`LignesProposees.svelte`) : au nom de la société déclarée, ou au seul nom
 * de famille. Le nom du fichier est à côté, et aucun n'est coché d'avance — c'est le conseil qui confirme.
 */
@Composable
internal fun LotsProposes(question: String, lots: List<LotPropose>, retenus: Set<Int>, repere: (Int) -> String, retenir: (Int, Boolean) -> Unit) {
    if (lots.isEmpty()) return
    Note(question)
    lots.forEach { lot ->
        LigneACocher(lot.nomDuLot + Separateur.tiret + lot.nomDuFichier, lot.ligne in retenus, Modifier.testTag(repere(lot.ligne))) { retenir(lot.ligne, it) }
    }
}
