// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.CommandeAccesCreate
import fr.coprofirst.api.modeles.DeclarerBadgeBody
import fr.coprofirst.api.modeles.PersonneExterieureBody
import fr.coprofirst.api.modeles.SignalerPerduBody
import fr.coprofirst.api.routes.AccesApi
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.api.routes.LotsApi
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.plan.ServicePlan
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import fr.coprofirst.app.session.facultative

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

    /** GET /bailleur/mes-locations : TOUS les baux du locataire, terminés compris (contrat 4.5.0, #676) ; son échec se dit. */
    suspend fun mesLocations(): LocationsLues

    /** Ce qui s'est fait sur les baux, lu par leur bailleur ou par leur locataire ; `null` : une installation plus ancienne (#676). */
    val historiqueDuBailleur: HistoriqueDesBaux?
    val historiqueDuLocataire: HistoriqueDesBaux?

    /** GET /bailleur/mes-baux : les baux du copropriétaire, ceux de SES lots (#656 : le conseil lit les siens en Espace CS). */
    suspend fun mesBaux(): List<Bail>

    /** Les badges de ses baux, que le bailleur lit (#667), remet à son locataire et reprend (#681). */
    val badgesDuBailleur: ServiceAccesBail

    /** « Ma fiche » et son PDF (#696) ; `null` : une installation plus ancienne ne les sert pas. */
    val maFiche: ServiceMaFiche?

    /** Les étages dessinés de MES lots (#660) ; `null` : une installation plus ancienne ne sert pas le plan. */
    val plan: ServicePlan?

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

    /** PUT /acces/{type_cle}/{id}/personne-exterieure : confier le badge à cette personne, ou corriger sa fiche. */
    suspend fun confier(acces: AccesDetenu, personne: PersonneExterieure)

    /** DELETE /acces/{type_cle}/{id}/personne-exterieure : la personne a rendu le badge, sa fiche s'efface. */
    suspend fun reprendre(acces: AccesDetenu)
}

/** « Mes lots & accès » par le client généré, à travers LA porte de la résidence. */
class ServiceMonLotApi(private val session: SessionOuverte) : ServiceMonLot {
    override val historiqueDuBailleur = session.historiqueDesBaux(LecteurDeBaux.Bailleur)
    override val historiqueDuLocataire = session.historiqueDesBaux(LecteurDeBaux.Locataire)

    override suspend fun mesLocations(): LocationsLues {
        if (!session.installation.sert(VersionContrat.HISTORIQUE_DU_BAIL)) return LocationsLues.NonServies
        return try {
            LocationsLues.Lues(session.appeler { b, c -> BailleurApi(b, c).getBailleurMesLocations().map { it.lu() } })
        } catch (erreur: ErreurService) {
            LocationsLues.Illisibles(erreur)
        }
    }

    override suspend fun mesLots() = session.appeler { b, c -> LotsApi(b, c).getLotsMesLots() }
        .map { it.lu(session.installation.sert(VersionContrat.NOM_DU_LOT)) }

    /** « Pas de bail » est un 200 qui porte `null` (ou un 404) : ce n'est pas une erreur, comme l'iOS (`facultative`). */
    override suspend fun monBail(): BailDuLocataire? = session.appeler { b, c ->
        BailleurApi(b, c).getBailleurMonBailWithHttpInfo(accessToken = null).facultative()?.lu()
    }

    override suspend fun mesBaux(): List<Bail> = session.appeler { b, c -> BailleurApi(b, c).getBailleurMesBaux().map { it.lu() } }

    override val badgesDuBailleur: ServiceAccesBail = ServiceAccesBailApi(session, QuiConfie.Bailleur)

    override val maFiche: ServiceMaFiche? = if (session.installation.sert(VersionContrat.MA_FICHE)) ServiceMaFiche(session) else null

    override val plan: ServicePlan? = ServicePlan.de(session)

    override suspend fun mesAcces(type: TypeAcces) = session.appeler { b, c ->
        val api = AccesApi(b, c)
        val geste = session.installation.sert(VersionContrat.PERSONNE_EXTERIEURE)
        when (type) {
            TypeAcces.Vigik -> api.getAccesMesVigiks()
            TypeAcces.Telecommande -> api.getAccesMesTelecommandes()
        }.map { it.lu(type, geste, session.installation.sert(VersionContrat.BADGES_SOUS_BAIL)) }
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
