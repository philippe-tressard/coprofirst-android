// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.ArrivantCreate
import fr.coprofirst.api.modeles.BailTerminer
import fr.coprofirst.api.modeles.BailUpdate
import fr.coprofirst.api.modeles.CommandeAccesCreate
import fr.coprofirst.api.modeles.DeclarerBadgeBody
import fr.coprofirst.api.modeles.PersonneExterieureBody
import fr.coprofirst.api.modeles.SignalerPerduBody
import fr.coprofirst.api.routes.AccesApi
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.api.routes.LotsApi
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import fr.coprofirst.app.session.facultative
import java.time.LocalDate

/**
 * Ce que « Mes lots & accès » demande à la résidence (#18), comme l'iOS (`ServiceAcces`).
 * Aucune route n'est écrite ici : chacune est une opération du client GÉNÉRÉ. Un geste
 * n'est OFFERT qu'au rôle que la route accepte (`DroitsMonLot`) ; le serveur reste le
 * seul juge, et un refus s'affiche avec sa phrase (`ErreurService.Refus`).
 */
interface ServiceMonLot {
    /** GET /lots/mes-lots : les lots du COMPTE, et seulement eux (jamais ceux d'un voisin). */
    suspend fun mesLots(): List<LotDuCompte>

    /** GET /bailleur/mon-bail : le bail du locataire, `null` sans bail. */
    suspend fun monBail(): BailDuLocataire?

    /**
     * GET /bailleur/mes-baux (copropriétaire) ou /bailleur/tous-les-baux (conseil) ; le conseil d'une
     * installation qui sert les arrivants lit /bailleur/baux-du-conseil, qui sert aussi les baux sans bailleur.
     */
    suspend fun baux(tous: Boolean): List<Bail>

    /** Cette installation sert-elle les arrivants du conseil (contrat 3.19.0, #636) ? */
    val arrivantsServis: Boolean

    /** GET /bailleur/baux-du-conseil : tous les baux, ceux sans bailleur compris (conseil, administration). */
    suspend fun bauxDuConseil(): List<Bail>

    /** GET /lots/admin/tous : tous les lots de la résidence, pour choisir ceux de l'arrivant (conseil, administration). */
    suspend fun tousLesLots(): List<LotDuCompte>

    /** POST /bailleur/arrivants : le locataire qui emménage ; le serveur termine le bail en cours du lot. */
    suspend fun enregistrerArrivant(saisie: SaisieArrivant)

    /** PATCH /bailleur/arrivants/{id} : corriger un bail, qu'il ait un bailleur ou non. */
    suspend fun corrigerBail(bail: Int, correction: CorrectionBail)

    /** POST /bailleur/arrivants/{id}/terminer : terminer un bail (sortie réelle : aujourd'hui côté serveur si absente). */
    suspend fun terminerBail(bail: Int, sortie: LocalDate?)

    /** GET /acces/mes-vigiks ou /acces/mes-telecommandes : ce que l'on détient. */
    suspend fun mesAcces(type: TypeAcces): List<AccesDetenu>

    /** GET /bailleur/mes-acces-recus : ce que le bailleur a confié au locataire. */
    suspend fun accesRecus(): List<AccesDetenu>

    /** POST /acces/commandes : demander un accès pour un de SES lots. */
    suspend fun demander(demande: DemandeAcces)

    /** POST /acces/declarer-badge : signaler un accès déjà détenu. Rend `import_resolu`. */
    suspend fun declarer(type: TypeAcces, code: String): Boolean

    /** PATCH /acces/{vigiks|telecommandes}/{id}/perdu. */
    suspend fun signalerPerdu(acces: AccesDetenu)

    /** POST /bailleur/baux/{id}/recuperer-acces : reprendre ce qu'on a confié. */
    suspend fun recupererAcces(bail: Int)

    /** PUT /acces/{type_cle}/{id}/personne-exterieure : confier le badge à cette personne, ou corriger sa fiche. */
    suspend fun confier(acces: AccesDetenu, personne: PersonneExterieure)

    /** DELETE /acces/{type_cle}/{id}/personne-exterieure : la personne a rendu le badge, sa fiche s'efface. */
    suspend fun reprendre(acces: AccesDetenu)
}

/** « Mes lots & accès » par le client généré, à travers LA porte de la résidence. */
class ServiceMonLotApi(private val session: SessionOuverte) : ServiceMonLot {
    override suspend fun mesLots() = session.appeler { b, c -> LotsApi(b, c).getLotsMesLots().map { it.lu() } }

    /** « Pas de bail » est un 200 qui porte `null` (ou un 404) : ce n'est pas une erreur, comme l'iOS (`facultative`). */
    override suspend fun monBail(): BailDuLocataire? = session.appeler { b, c ->
        BailleurApi(b, c).getBailleurMonBailWithHttpInfo(accessToken = null).facultative()?.lu()
    }

    override suspend fun baux(tous: Boolean): List<Bail> =
        if (tous && arrivantsServis) {
            bauxDuConseil()
        } else {
            session.appeler { b, c ->
                val api = BailleurApi(b, c)
                (if (tous) api.getBailleurTousLesBaux() else api.getBailleurMesBaux()).map { it.lu() }
            }
        }

    override val arrivantsServis: Boolean get() = session.installation.sert(VersionContrat.ARRIVANTS)

    override suspend fun bauxDuConseil(): List<Bail> = session.appeler { b, c ->
        BailleurApi(b, c).getBailleurBauxDuConseil().map { it.lu() }
    }

    override suspend fun enregistrerArrivant(saisie: SaisieArrivant) {
        session.appeler { b, c ->
            BailleurApi(b, c).postBailleurArrivants(
                saisie.locataire.pour { nom, prenom, courriel, telephone ->
                    ArrivantCreate(saisie.lotIds.sorted(), saisie.dateEntree, nom, prenom, courriel, telephone, dateSortiePrevue = saisie.dateSortiePrevue, notes = saisie.notes.nulSiVide())
                },
            )
        }
    }

    override suspend fun corrigerBail(bail: Int, correction: CorrectionBail) {
        session.appeler { b, c ->
            BailleurApi(b, c).patchBailleurArrivantsBailId(
                bail,
                correction.locataire.pour { nom, prenom, courriel, telephone ->
                    BailUpdate(locataireNom = nom, locatairePrenom = prenom, locataireEmail = courriel, locataireTelephone = telephone, dateSortiePrevue = correction.dateSortiePrevue, notes = correction.notes.nulSiVide())
                },
            )
        }
    }

    override suspend fun terminerBail(bail: Int, sortie: LocalDate?) {
        session.appeler { b, c -> BailleurApi(b, c).postBailleurArrivantsBailIdTerminer(bail, BailTerminer(sortie)) }
    }

    override suspend fun tousLesLots(): List<LotDuCompte> = session.appeler { b, c ->
        LotsApi(b, c).getLotsAdminTous().map { it.lu() }
    }

    override suspend fun mesAcces(type: TypeAcces) = session.appeler { b, c ->
        val api = AccesApi(b, c)
        val geste = session.installation.sert(VersionContrat.PERSONNE_EXTERIEURE)
        when (type) {
            TypeAcces.Vigik -> api.getAccesMesVigiks()
            TypeAcces.Telecommande -> api.getAccesMesTelecommandes()
        }.map { it.lu(type, geste) }
    }

    override suspend fun accesRecus() = session.appeler { b, c -> BailleurApi(b, c).getBailleurMesAccesRecus().map { it.lu() } }

    override suspend fun demander(demande: DemandeAcces) {
        val lot = requireNotNull(demande.lotId) { "un lot est exigé (l'écran le vérifie)" }
        val motif = demande.motif.trim().ifEmpty { null }
        session.appeler { b, c ->
            AccesApi(b, c).postAccesCommandes(CommandeAccesCreate(lot, demande.type.code, demande.quantite, motif))
        }
    }

    override suspend fun declarer(type: TypeAcces, code: String) = session.appeler { b, c ->
        AccesApi(b, c).postAccesDeclarerBadge(DeclarerBadgeBody(type.code, code)).importResolu
    }

    override suspend fun signalerPerdu(acces: AccesDetenu) {
        session.appeler { b, c ->
            val api = AccesApi(b, c)
            if (acces.type == TypeAcces.Telecommande.code) {
                api.patchAccesTelecommandesTcIdPerdu(acces.id, SignalerPerduBody())
            } else {
                api.patchAccesVigiksVigikIdPerdu(acces.id, SignalerPerduBody())
            }
        }
    }

    override suspend fun recupererAcces(bail: Int) {
        session.appeler { b, c -> BailleurApi(b, c).postBailleurBauxBailIdRecupererAcces(bail) }
    }

    override suspend fun confier(acces: AccesDetenu, personne: PersonneExterieure) {
        val saisie = personne.saisie()
        session.appeler { b, c ->
            AccesApi(b, c).putAccesTypeCleObjetIdPersonneExterieure(
                acces.id, acces.type, PersonneExterieureBody(saisie.fonction, saisie.nom, saisie.telephone, saisie.courriel),
            )
        }
    }

    override suspend fun reprendre(acces: AccesDetenu) {
        session.appeler { b, c -> AccesApi(b, c).deleteAccesTypeCleObjetIdPersonneExterieure(acces.id, acces.type) }
    }
}

/** Le statut d'une ressource absente : « pas de bail ». */
