// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import fr.coprofirst.api.modeles.DemandeSaisieIn
import fr.coprofirst.api.modeles.DemandeurOut
import fr.coprofirst.api.modeles.LigneRecherche
import fr.coprofirst.api.routes.AccesApi
import fr.coprofirst.api.modeles.AjoutStockIn
import fr.coprofirst.api.modeles.AncienIn
import fr.coprofirst.api.modeles.ApercuCanal
import fr.coprofirst.api.modeles.CodesIn
import fr.coprofirst.api.modeles.CommentaireIn
import fr.coprofirst.api.modeles.DemandeDetail
import fr.coprofirst.api.modeles.DemandeLigne
import fr.coprofirst.api.modeles.EntreeIn
import fr.coprofirst.api.modeles.FacturationIn
import fr.coprofirst.api.modeles.RefusIn
import fr.coprofirst.api.modeles.RemiseIn
import fr.coprofirst.api.modeles.StockAjoute
import fr.coprofirst.api.modeles.StockOut
import fr.coprofirst.api.NulsExplicites
import fr.coprofirst.app.fonctions.espacecs.CriteresFiches
import fr.coprofirst.app.fonctions.espacecs.ServiceFichesApi
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat

/**
 * Ce que le conseil demande au serveur pour traiter une demande de badge et tenir le stock (`/acces/demandes`, `/acces/stock`, contrat
 * 4.48.0, #812). Le serveur dit les étapes, leur ordre et celle qui est à faire ; chaque geste rend la demande telle qu'elle est
 * devenue, et refuse (409) ce qu'un autre membre du conseil a déjà fait.
 */
internal interface ServiceDemandes {
    /** L'installation traite une demande pas à pas ; sinon l'onglet garde le seul parc. */
    val offertes: Boolean

    /** Le conseil saisit une demande au nom de quelqu'un (contrat 4.52.0, #826). */
    val saisissables: Boolean

    /** Pour qui l'on peut saisir : les comptes ouverts, et ceux qu'un bail ou le fichier des lots nomme sans qu'ils attendent leur entrée. */
    suspend fun demandeurs(): List<LigneRecherche>

    /** Ses lots, et ce qu'un badge coûtera. */
    suspend fun demandeur(qui: LigneRecherche): DemandeurOut
    suspend fun saisir(demande: DemandeSaisieIn): DemandeDetail

    /** Efface la demande d'une personne sans compte : administrateur seul, et seulement si le serveur la dit effaçable. */
    suspend fun supprimer(demande: Int)

    /** Les demandes à traiter, les plus anciennes d'abord ; ou celles qui sont closes. */
    suspend fun lignes(closes: Boolean = false): List<DemandeLigne>
    suspend fun lire(demande: Int): DemandeDetail

    suspend fun desactiver(demande: Int, anciens: List<Int>): DemandeDetail
    suspend fun prendre(demande: Int, codes: List<String>): DemandeDetail
    suspend fun affecter(demande: Int): DemandeDetail
    suspend fun programmer(demande: Int): DemandeDetail
    suspend fun remettre(demande: Int, remise: RemiseIn): DemandeDetail

    /** Le courriel au syndic et le récapitulatif partent, et la demande se termine. `sansEnvoi` : le premier ne peut pas partir. */
    suspend fun facturer(demande: Int, centimes: Int?, sansEnvoi: Boolean): DemandeDetail
    suspend fun refuser(demande: Int, motif: String?): DemandeDetail

    /** Le commentaire du conseil, lu par lui seul ; `null` l'efface. */
    suspend fun commenter(demande: Int, commentaire: String?): DemandeDetail
    suspend fun envoyerSaListe(demande: Int): DemandeDetail

    suspend fun apercuFacturation(demande: Int, centimes: Int): ApercuCanal
    suspend fun apercuRecap(demande: Int, centimes: Int?): ApercuCanal

    suspend fun stock(): StockOut

    /** Ce que deviendraient ces codes, sans rien enregistrer. */
    suspend fun verifier(entrees: List<EntreeIn>): StockAjoute
    suspend fun ajouter(entrees: List<EntreeIn>): StockAjoute
    suspend fun apercuStock(): ApercuCanal
    suspend fun envoyerStock(): StockOut
}

internal class ServiceDemandesApi(private val session: SessionOuverte) : ServiceDemandes {
    override val offertes get() = session.installation.sert(VersionContrat.DEMANDES_DE_BADGE)

    override val saisissables get() = session.installation.sert(VersionContrat.SAISIE_DE_DEMANDE)

    override suspend fun demandeurs() = ServiceFichesApi(session).chercher(CriteresFiches()).lignes.orEmpty()
        .filter { if (it.sansCompte == true) it.attendSonEntree != true else it.compteOuvert == true }

    override suspend fun demandeur(qui: LigneRecherche) = route {
        qui.ficheSansCompte?.let { getAccesDemandesDemandeursSansCompteReference(it) } ?: getAccesDemandesDemandeursCompteId(qui.id)
    }

    override suspend fun saisir(demande: DemandeSaisieIn) = route { postAccesDemandes(demande) }

    override suspend fun supprimer(demande: Int) = route { deleteAccesDemandesDemandeId(demande) }

    private suspend fun <T> route(appel: AccesApi.() -> T): T = session.appeler { b, c -> AccesApi(b, c).appel() }

    override suspend fun lignes(closes: Boolean) =
        route { getAccesDemandes(if (closes) AccesApi.EtatGetAccesDemandes.CLOSES else AccesApi.EtatGetAccesDemandes.OUVERTES) }

    override suspend fun lire(demande: Int) = route { getAccesDemandesDemandeId(demande) }

    /** `desactive` : les deux cases de l'écran, que le serveur exige à `true`. */
    override suspend fun desactiver(demande: Int, anciens: List<Int>) =
        route { postAccesDemandesDemandeIdAncien(demande, AncienIn(desactive = true, objetIds = anciens)) }

    override suspend fun prendre(demande: Int, codes: List<String>) = route { postAccesDemandesDemandeIdCodes(demande, CodesIn(codes)) }

    override suspend fun affecter(demande: Int) = route { postAccesDemandesDemandeIdAffectation(demande) }

    override suspend fun programmer(demande: Int) = route { postAccesDemandesDemandeIdSite(demande) }

    override suspend fun remettre(demande: Int, remise: RemiseIn) = route { postAccesDemandesDemandeIdRemise(demande, remise) }

    override suspend fun facturer(demande: Int, centimes: Int?, sansEnvoi: Boolean) =
        route { postAccesDemandesDemandeIdFacturation(demande, FacturationIn(centimes, sansEnvoi)) }

    override suspend fun refuser(demande: Int, motif: String?) = route { postAccesDemandesDemandeIdRefus(demande, RefusIn(motif)) }

    override suspend fun commenter(demande: Int, commentaire: String?) = session.appeler { b, c ->
        AccesApi(b, NulsExplicites(c, setOf("commentaire"))).putAccesDemandesDemandeIdCommentaire(demande, CommentaireIn(commentaire))
    }

    override suspend fun envoyerSaListe(demande: Int) = route { postAccesDemandesDemandeIdListe(demande) }

    override suspend fun apercuFacturation(demande: Int, centimes: Int) = route { getAccesDemandesDemandeIdFacturationApercu(demande, centimes) }

    override suspend fun apercuRecap(demande: Int, centimes: Int?) = route { getAccesDemandesDemandeIdRecapApercu(demande, centimes) }

    override suspend fun stock() = route { getAccesStock() }

    override suspend fun verifier(entrees: List<EntreeIn>) = route { postAccesStock(AjoutStockIn(entrees, verifier = true)) }

    override suspend fun ajouter(entrees: List<EntreeIn>) = route { postAccesStock(AjoutStockIn(entrees, verifier = false)) }

    override suspend fun apercuStock() = route { getAccesStockApercu() }

    override suspend fun envoyerStock() = route { postAccesStockEnvoi() }
}
