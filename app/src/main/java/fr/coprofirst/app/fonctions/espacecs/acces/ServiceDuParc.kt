// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.acces

import fr.coprofirst.api.modeles.AccesAdminOut
import fr.coprofirst.api.modeles.ChoixAccesOut
import fr.coprofirst.api.modeles.PorteProposee
import fr.coprofirst.api.routes.AccesApi
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.api.routes.FichesConseilApi
import fr.coprofirst.api.routes.FichesConseilApi.ObjetGetAdminFichesRecherche
import fr.coprofirst.api.routes.LotsApi
import fr.coprofirst.app.commun.OptionDeListe
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.perimetres.ArbreDesPerimetres
import fr.coprofirst.app.commun.perimetres.Perimetre
import fr.coprofirst.app.commun.perimetres.ServicePerimetresApi
import fr.coprofirst.app.commun.pieces.Ouverture
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.espacecs.DetenteursPossibles
import fr.coprofirst.app.fonctions.espacecs.detenteursPossibles
import fr.coprofirst.app.fonctions.monlot.Bail
import fr.coprofirst.app.fonctions.monlot.lu
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.Call
import java.io.File

/** Un lot à choisir : son nom, son copropriétaire d'après le fichier des lots, et sa nature servie. */
internal data class LotAChoisir(val id: Int, val nom: String, val coproprietaire: String, val rang: Int?, val type: String?) {
    /** « Alix EXEMPLE — Place 104 » (`libelleLotPourBadge`) : le nom d'abord, c'est lui qu'on cherche. */
    val libelle: String get() = if (coproprietaire.isBlank()) nom else coproprietaire + Separateur.tiret + nom
}

/** Ce que la saisie d'un accès PROPOSE (`propositions-acces.ts`) : qui, quel lot, quelles portes. */
internal class PropositionsAcces(
    private val detenteurs: DetenteursPossibles,
    val lots: List<LotAChoisir>,
    val baux: List<Bail>,
    /** Ce que chaque type d'accès a le droit d'ouvrir ; le serveur l'oppose aussi à l'écriture. */
    private val choix: Map<String, ChoixAccesOut>,
    val arbre: ArbreDesPerimetres,
) {
    val comptes: List<OptionDeListe> get() = detenteurs.comptes
    val prestataires: List<OptionDeListe> get() = detenteurs.prestataires

    /** Un Vigik suit son lot ; une télécommande a ses accès fixes — dit par le serveur, jamais par le nom du type. */
    fun suitLeLot(type: TypeAcces): Boolean = choix[type.code]?.suitLeLot ?: true

    /** Les portes à proposer, au rang servi, puis celles que l'accès ouvre déjà : on doit pouvoir les lui retirer. */
    fun portes(type: TypeAcces, ouvertes: Set<String>): List<Perimetre> {
        val permises = choix[type.code]?.codes.orEmpty().ifEmpty { Perimetre.aSaisir(arbre.noeuds).map { it.code } }
        return (permises + arbre.noeuds.map { it.code }.filter { it in ouvertes }).distinct().mapNotNull(arbre::noeud)
    }

    fun nomDuLot(lot: Int?): String? = lots.firstOrNull { it.id == lot }?.nom

    /** Les lots de la nature du badge d'abord, puis par copropriétaire — le rang servi —, ceux sans nom connu en fin (`lotsPourBadge`). */
    fun lotsPour(type: TypeAcces): List<LotAChoisir> {
        val nature = if (type == TypeAcces.Vigik) "appartement" else "parking"
        return lots.sortedWith(compareBy({ it.type != nature }, { it.rang ?: Int.MAX_VALUE }))
    }
}

/** Ce que le parc demande à la résidence (#821, #855). Le serveur réserve l'écriture et l'export au conseil, et la suppression à l'administrateur. */
internal interface ServiceDuParc {
    suspend fun propositions(): PropositionsAcces

    /** GET /acces/admin/portes-proposees : ce que les lots justifient — une proposition, jamais posée d'office. */
    suspend fun portesProposees(porteur: Int?, lot: Int?): List<PorteProposee>

    /** POST /acces/admin/{type} : un accès que le conseil remet en main propre ; le serveur prévient son porteur. */
    suspend fun enregistrer(type: TypeAcces, saisie: SaisieAcces): AccesAdminOut

    /** PATCH /acces/admin/{type}/{id} : l'accès tel qu'il est désormais. */
    suspend fun corriger(type: TypeAcces, id: Int, saisie: SaisieAcces): AccesAdminOut

    /** DELETE /acces/admin/{type}/{id}. */
    suspend fun supprimer(type: TypeAcces, id: Int)

    /** GET /acces/admin/{type}/export.xlsx : le parc d'UN type, en classeur, confié à l'app de l'appareil qui sait l'ouvrir. */
    fun exporter(ouverture: Ouverture, type: TypeAcces, titre: String)
}

internal class ServiceDuParcApi(private val session: SessionOuverte) : ServiceDuParc {
    override suspend fun propositions(): PropositionsAcces = coroutineScope {
        // Les comptes et les prestataires d'hier aussi : un badge peut être resté chez l'un d'eux.
        val detenteurs = async { session.detenteursPossibles(anciens = true) }
        val choix = async { session.appeler { b, c -> AccesApi(b, c).getAccesAdminChoixAcces() } }
        val natures = async { session.appeler { b, c -> LotsApi(b, c).getLotsAdminTous() }.associate { it.id to it.type } }
        val lots = async { session.appeler { b, c -> FichesConseilApi(b, c).getAdminFichesRecherche(objet = ObjetGetAdminFichesRecherche.LOTS) } }
        val baux = async { session.appeler { b, c -> BailleurApi(b, c).getBailleurBauxDuConseil() }.map { it.lu() } }
        val perimetres = async { ServicePerimetresApi(session).perimetres() }
        PropositionsAcces(
            detenteurs.await(),
            lots.await().lignes.orEmpty().filterNot { it.sansCompte == true }.map { LotAChoisir(it.id, it.titre, it.coproprietaire.orEmpty(), it.rangCoproprietaire, natures.await()[it.id]) },
            baux.await(), choix.await(), ArbreDesPerimetres(perimetres.await()),
        )
    }

    override suspend fun portesProposees(porteur: Int?, lot: Int?) =
        session.appeler { b, c -> AccesApi(b, c).getAccesAdminPortesProposees(porteur, lot) }

    override suspend fun enregistrer(type: TypeAcces, saisie: SaisieAcces) =
        session.appeler { b, c -> AccesApi(b, c).postAccesAdminTypeCle(type.code, saisie.corps()) }

    override suspend fun corriger(type: TypeAcces, id: Int, saisie: SaisieAcces) =
        session.appeler { b, c -> AccesApi(b, c).patchAccesAdminTypeCleObjetId(id, type.code, saisie.corps()) }

    override suspend fun supprimer(type: TypeAcces, id: Int) {
        session.appeler { b, c -> AccesApi(b, c).deleteAccesAdminTypeCleObjetId(id, type.code) }
    }

    override fun exporter(ouverture: Ouverture, type: TypeAcces, titre: String) = "${type.code}.xlsx".let { nom ->
        ouverture.fichier(EXPORT, type.code, nom, nom, titre, compose = true) { base, client -> classeur(base, client, type) }
    }

    internal fun classeur(base: String, client: Call.Factory, type: TypeAcces): File = AccesApi(base, client).getAccesAdminTypeCleExportXlsx(type.code)

    internal companion object {
        private const val EXPORT = "parc"

        /** La clé de l'export d'un type, celle d'`Ouverture.enCours`. */
        fun cleDExport(type: TypeAcces) = Ouverture.cleFichier(EXPORT, type.code)
    }
}
