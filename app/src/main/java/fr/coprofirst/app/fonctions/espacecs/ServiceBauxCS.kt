// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.NulsExplicites
import fr.coprofirst.api.modeles.ArrivantCreate
import fr.coprofirst.api.modeles.BailTerminer
import fr.coprofirst.api.modeles.BailUpdate
import fr.coprofirst.api.modeles.BienvenueIn
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.api.routes.FichesConseilApi
import fr.coprofirst.api.routes.LotsApi
import fr.coprofirst.app.commun.arrivee.ServiceArriveesApi
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.fonctions.monlot.Bail
import fr.coprofirst.app.fonctions.monlot.HistoriqueDesBaux
import fr.coprofirst.app.fonctions.monlot.LecteurDeBaux
import fr.coprofirst.app.fonctions.monlot.LotDuCompte
import fr.coprofirst.app.fonctions.monlot.QuiConfie
import fr.coprofirst.app.fonctions.monlot.ServiceAccesBail
import fr.coprofirst.app.fonctions.monlot.ServiceAccesBailApi
import fr.coprofirst.app.fonctions.monlot.lu
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Ce que l'onglet « Baux » de l'Espace CS demande (coprofirst#3918, #656) : les baux de la RÉSIDENCE, et les
 * gestes du conseil sur les arrivants (#636). Nés dans « Mes lots & accès », où le conseil les tenait parmi
 * ses propres lots ; Mes lots n'y lit plus que les baux du bailleur. Aucune route écrite ici : chacune est une
 * opération du client GÉNÉRÉ, et le serveur reste le seul juge.
 */
interface ServiceBauxCS : ServiceAccesBail {
    /** Tous les baux de la résidence, ceux sans bailleur compris : GET /bailleur/baux-du-conseil. */
    suspend fun baux(): List<Bail>

    /** Ce qui s'est fait sur chaque bail de la résidence, et les baux supprimés (#676). */
    val historiqueDesBaux: HistoriqueDesBaux

    /** Les locataires qui se sont suivis sur un lot (#788) ; `null` : l'installation ne les sert pas encore. */
    val locatairesDuLot: ServiceLocatairesDuLot?

    /** GET /lots/admin/tous : les lots de la résidence — nommer le lot d'un bail, choisir ceux d'un arrivant. */
    suspend fun tousLesLots(): List<LotDuCompte>

    /** Le bail d'un locataire inscrit, repris de ce qu'il a déclaré (#737) : son compte, son entrée, son lot. */
    suspend fun preparer(bail: BailAPreparer): SaisieArrivant

    /** POST /bailleur/arrivants : le locataire qui emménage ; le serveur termine le bail en cours du lot. Rend les baux créés. */
    suspend fun enregistrerArrivant(saisie: SaisieArrivant): List<Bail>

    /** PATCH /bailleur/arrivants/{id} : corriger un bail, qu'il ait un bailleur ou non. */
    suspend fun corrigerBail(bail: Int, correction: CorrectionBail)

    /**
     * La même route, pour un autre bail de la personne corrigée : son identité, ni sa sortie prévue ni ses notes ; `entree`
     * complète une date d'entrée que personne ne connaissait.
     */
    suspend fun corrigerPersonne(bail: Int, locataire: IdentiteLocataire, entree: LocalDate? = null)

    /**
     * POST /bailleur/arrivants/{id}/bienvenue : au fil, et au groupe WhatsApp si `auGroupe` ; rend s'il part au groupe —
     * la case cochée n'est pas l'envoi, la diffusion peut être éteinte. Une fois par personne : le serveur refuse le second.
     */
    suspend fun publierBienvenue(bail: Int, auGroupe: Boolean): Boolean

    /** La case du groupe s'ouvre cochée (#795) : l'installation l'annonce ainsi à ses résidents. */
    val groupeDAvance: Boolean

    /**
     * POST /bailleur/arrivants/{id}/terminer : terminer un bail (sortie réelle : aujourd'hui côté serveur si absente) ; rend le
     * bail, encore en cours si la sortie est à venir (#734).
     */
    suspend fun terminerBail(bail: Int, sortie: LocalDate?): Bail

    /** POST /bailleur/arrivants/{id}/annuler-sortie : le locataire reste ; refusé si un autre est attendu sur le lot. */
    suspend fun annulerSortie(bail: Int)
}

/** L'onglet « Baux » par le client généré, à travers LA porte de la résidence. */
class ServiceBauxCSApi(private val session: SessionOuverte) : ServiceBauxCS, ServiceAccesBail by ServiceAccesBailApi(session, QuiConfie.Conseil) {
    override val historiqueDesBaux = HistoriqueDesBaux(session, LecteurDeBaux.Conseil)
    override val locatairesDuLot = ServiceLocatairesDuLotApi.de(session)

    override suspend fun baux(): List<Bail> = session.appeler { b, c ->
        BailleurApi(b, c).getBailleurBauxDuConseil().map { it.lu() }
    }

    override suspend fun tousLesLots(): List<LotDuCompte> = session.appeler { b, c ->
        LotsApi(b, c).getLotsAdminTous().map { it.lu() }
    }

    override suspend fun preparer(bail: BailAPreparer): SaisieArrivant = coroutineScope {
        val dite = async { ServiceArriveesApi(session).lire(bail.compte) }
        val compte = session.appeler { b, c -> FichesConseilApi(b, c).getAdminFichesPersonnesCompteId(bail.compte).compte }
        SaisieArrivant(
            lotIds = setOfNotNull(bail.lot), dateEntree = dite.await().date,
            compte = CompteLocataire(compte.id, FormatsDuSite.nomServi(compte.nomAffiche)),
        )
    }

    override suspend fun enregistrerArrivant(saisie: SaisieArrivant): List<Bail> = session.appeler { b, c ->
        BailleurApi(b, c).postBailleurArrivants(
            saisie.locataire.pour { nom, prenom, courriel, telephone ->
                ArrivantCreate(
                    lotIds = saisie.lotIds.sorted(), locataireId = saisie.compte?.id, locataireNom = nom, locatairePrenom = prenom, locataireEmail = courriel, locataireTelephone = telephone,
                    dateEntree = saisie.dateEntree, dateSortiePrevue = saisie.dateSortiePrevue, notes = saisie.notes.nulSiVide(),
                )
            },
        ).map { it.lu() }
    }

    override suspend fun corrigerBail(bail: Int, correction: CorrectionBail) {
        val champs = if (correction.entreeTouchee) IDENTITE + PROPRE_AU_BAIL + ENTREE else IDENTITE + PROPRE_AU_BAIL
        corriger(bail, correction.locataire, champs) {
            copy(
                dateEntree = correction.dateEntree.takeIf { correction.entreeTouchee },
                dateSortiePrevue = correction.dateSortiePrevue, notes = correction.notes.nulSiVide(),
            )
        }
    }

    override suspend fun corrigerPersonne(bail: Int, locataire: IdentiteLocataire, entree: LocalDate?) =
        corriger(bail, locataire, IDENTITE) { copy(dateEntree = entree) }

    /** `champs` : ceux que cette correction écrit — vidés, ils partent à `null`, sinon le serveur garderait l'ancien. */
    private suspend fun corriger(bail: Int, locataire: IdentiteLocataire, champs: Set<String>, propre: BailUpdate.() -> BailUpdate) {
        val identite = locataire.pour { nom, prenom, courriel, telephone ->
            BailUpdate(locataireNom = nom, locatairePrenom = prenom, locataireEmail = courriel, locataireTelephone = telephone)
        }
        session.appeler { b, c -> BailleurApi(b, NulsExplicites(c, champs)).patchBailleurArrivantsBailId(bail, identite.propre()) }
    }

    override val groupeDAvance get() = session.installation.sert(VersionContrat.BIENVENUE_AU_GROUPE)

    override suspend fun publierBienvenue(bail: Int, auGroupe: Boolean): Boolean =
        session.appeler { b, c -> BailleurApi(b, c).postBailleurArrivantsBailIdBienvenue(bail, BienvenueIn(partagerWhatsapp = auGroupe)).whatsapp }

    override suspend fun terminerBail(bail: Int, sortie: LocalDate?): Bail =
        session.appeler { b, c -> BailleurApi(b, c).postBailleurArrivantsBailIdTerminer(bail, BailTerminer(sortie)).lu() }

    override suspend fun annulerSortie(bail: Int) {
        session.appeler { b, c -> BailleurApi(b, c).postBailleurArrivantsBailIdAnnulerSortie(bail) }
    }

    private companion object {
        val IDENTITE = setOf("locataire_prenom", "locataire_email", "locataire_telephone")
        const val ENTREE = "date_entree"
        val PROPRE_AU_BAIL = setOf("date_sortie_prevue", "notes")
    }
}
