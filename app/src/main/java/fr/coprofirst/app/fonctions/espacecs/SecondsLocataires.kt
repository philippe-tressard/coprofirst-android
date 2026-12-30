// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.runtime.Stable
import fr.coprofirst.api.modeles.DepartDeLocataire
import fr.coprofirst.api.modeles.DeuxLocataires
import fr.coprofirst.api.modeles.LocataireLu
import fr.coprofirst.api.modeles.SecondLocataireLu
import fr.coprofirst.api.routes.AdminApi
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.relireSiRefuse
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant
import java.time.LocalDate

/** L'un des deux locataires d'un lot. `ref` le désigne dans les gestes ; `lots` : ceux que son départ rendrait. */
data class LocataireDuLot(
    val ref: String,
    val nom: String,
    val arriveLe: LocalDate?,
    val inscritLe: LocalDate?,
    val aValider: Boolean,
    val lots: List<String>,
)

/** Ce que le serveur suppose, et la teinte que le site lui donne ; `Inconnue` : une installation plus récente en sert une autre. */
enum class HypotheseLocataire(val badge: String) {
    MemeFoyer("badge-green"),
    Remplacement("badge-orange"),
    AConfirmer("badge-gray"),
    Inconnue("badge-gray"),
}

/** Deux locataires sur les mêmes lots (`SecondLocataireLu`, coprofirst#4323) : une même famille, ou l'un à la place de l'autre. */
data class SecondLocataire(
    val ancien: LocataireDuLot,
    val nouveau: LocataireDuLot,
    val hypothese: HypotheseLocataire,
    val lots: List<String>,
    val proprietaire: String?,
    val aDecider: Boolean,
    val decideLe: Instant?,
    val decidePar: String?,
) {
    val locataires: List<LocataireDuLot> get() = listOf(ancien, nouveau)

    /** Le compte du nouveau est encore à valider : aucun geste avant, le serveur les refuserait. Celui de l'ancien n'en ferme aucun. */
    val compteAValider: Boolean get() = nouveau.aValider

    /** Un foyer déjà confirmé ne se confirme pas deux fois ; son départ, lui, reste possible. */
    val foyerAConfirmer: Boolean get() = aDecider && !compteAValider

    /** Qui peut être parti : celui dont un lot serait rendu. Vide : aucun départ à enregistrer. */
    val partants: List<LocataireDuLot> get() = if (compteAValider) emptyList() else locataires.filter { it.lots.isNotEmpty() }

    /** Celui que la feuille retient : le choix fait, sinon l'ancien ; personne si le retenu ne peut pas être parti — jamais l'autre à sa place. */
    fun parti(choisi: String?): LocataireDuLot? = (choisi ?: ancien.ref).let { ref -> partants.firstOrNull { it.ref == ref } }

    fun estLeMeme(autre: SecondLocataire): Boolean = ancien.ref == autre.ancien.ref && nouveau.ref == autre.nouveau.ref
}

/** Un lot qui a changé de locataire (`LocatairesDuLot`), du plus récent au plus ancien. */
data class LocatairesSuivis(val lot: String, val locataires: List<LocataireSuivi>)

data class LocataireSuivi(val nom: String, val depuis: LocalDate?, val jusquAu: LocalDate?, val enPlace: Boolean)

/** Ce que le CONSEIL et l'administration lisent et disent des locataires d'un même lot (`require_cs_or_admin`). Chaque geste rend la liste à jour. */
interface ServiceLocatairesDuLot {
    /** GET /admin/seconds-locataires. */
    suspend fun seconds(): List<SecondLocataire>

    /** POST /admin/seconds-locataires/meme-foyer. */
    suspend fun memeFoyer(cas: SecondLocataire): List<SecondLocataire>

    /** POST /admin/seconds-locataires/depart. */
    suspend fun partir(cas: SecondLocataire, parti: LocataireDuLot, sortie: LocalDate): List<SecondLocataire>

    /** GET /admin/locataires-successifs. */
    suspend fun successifs(): List<LocatairesSuivis>
}

class ServiceLocatairesDuLotApi private constructor(private val session: SessionOuverte) : ServiceLocatairesDuLot {
    override suspend fun seconds() = lire { getAdminSecondsLocataires() }

    override suspend fun memeFoyer(cas: SecondLocataire) = lire {
        postAdminSecondsLocatairesMemeFoyer(DeuxLocataires(ancien = cas.ancien.ref, nouveau = cas.nouveau.ref))
    }

    override suspend fun partir(cas: SecondLocataire, parti: LocataireDuLot, sortie: LocalDate) = lire {
        postAdminSecondsLocatairesDepart(DepartDeLocataire(ancien = cas.ancien.ref, nouveau = cas.nouveau.ref, parti = parti.ref, dateSortie = sortie))
    }

    override suspend fun successifs() = session.appeler { b, c ->
        AdminApi(b, c).getAdminLocatairesSuccessifs().map { lot ->
            LocatairesSuivis(lot.lotNom, lot.locataires.map { LocataireSuivi(it.nomAffiche, it.depuis, it.jusquAu, it.enPlace) })
        }
    }

    private suspend fun lire(appel: AdminApi.() -> List<SecondLocataireLu>) =
        session.appeler { b, c -> AdminApi(b, c).appel().map { it.lu() } }

    companion object {
        /** `null` : l'installation ne les sert pas encore, et l'écran n'en dit rien. */
        fun de(session: SessionOuverte): ServiceLocatairesDuLot? =
            ServiceLocatairesDuLotApi(session).takeIf { session.installation.sert(VersionContrat.LOCATAIRES_DU_LOT) }
    }
}

private fun LocataireLu.lu() = LocataireDuLot(ref, nomAffiche, arriveLe, inscritLe, aValider == true, lots)

private fun SecondLocataireLu.lu() = SecondLocataire(
    ancien.lu(), nouveau.lu(),
    when (hypothese) {
        SecondLocataireLu.Hypothese.MEME_FOYER -> HypotheseLocataire.MemeFoyer
        SecondLocataireLu.Hypothese.REMPLACEMENT -> HypotheseLocataire.Remplacement
        SecondLocataireLu.Hypothese.A_CONFIRMER -> HypotheseLocataire.AConfirmer
        SecondLocataireLu.Hypothese.UNKNOWN_DEFAULT_OPEN_API -> HypotheseLocataire.Inconnue
    },
    lots, proprietaire, aDecider, decideLe?.toInstant(), decidePar,
)

/** Les cas lus et les deux gestes du conseil. Un refus dit que la situation a changé : la liste se relit, puis il se dit. */
@Stable
class SecondsLocataires(private val service: ServiceLocatairesDuLot, val chargeur: Chargeur<List<SecondLocataire>>) {
    val cas: List<SecondLocataire> get() = (chargeur.etat as? EtatChargement.Pret)?.valeur.orEmpty()
    val aDecider: List<SecondLocataire> get() = cas.filter { it.aDecider }
    val foyers: List<SecondLocataire> get() = cas.filterNot { it.aDecider }

    /** Ce cas tel qu'il est maintenant ; `null` : une relecture l'a retiré. */
    fun actuel(ouvert: SecondLocataire): SecondLocataire? = cas.firstOrNull(ouvert::estLeMeme)

    suspend fun memeFoyer(cas: SecondLocataire) = geste { service.memeFoyer(cas) }

    suspend fun partir(cas: SecondLocataire, parti: LocataireDuLot, sortie: LocalDate) = geste { service.partir(cas, parti, sortie) }

    private suspend fun geste(faire: suspend () -> List<SecondLocataire>) =
        chargeur.relireSiRefuse(service::seconds) { chargeur.etat = EtatChargement.Pret(faire()) }
}
