// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.ArrivantCreate
import fr.coprofirst.api.modeles.BailTerminer
import fr.coprofirst.api.modeles.BailUpdate
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.api.routes.LotsApi
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.fonctions.monlot.Bail
import fr.coprofirst.app.fonctions.monlot.LotDuCompte
import fr.coprofirst.app.fonctions.monlot.lu
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.time.LocalDate

/**
 * Ce que l'onglet « Baux » de l'Espace CS demande (coprofirst#3918, #656) : les baux de la RÉSIDENCE, et les
 * gestes du conseil sur les arrivants (#636). Nés dans « Mes lots & accès », où le conseil les tenait parmi
 * ses propres lots ; Mes lots n'y lit plus que les baux du bailleur. Aucune route écrite ici : chacune est une
 * opération du client GÉNÉRÉ, et le serveur reste le seul juge.
 */
interface ServiceBauxCS {
    /** Cette installation sert-elle les arrivants du conseil (contrat 3.19.0, #636) ? Sinon, la liste est en lecture. */
    val arrivantsServis: Boolean

    /**
     * Tous les baux de la résidence : GET /bailleur/baux-du-conseil, qui sert aussi ceux sans bailleur ; une
     * installation qui ne sert pas les arrivants n'a que GET /bailleur/tous-les-baux.
     */
    suspend fun baux(): List<Bail>

    /** GET /lots/admin/tous : les lots de la résidence — nommer le lot d'un bail, choisir ceux d'un arrivant. */
    suspend fun tousLesLots(): List<LotDuCompte>

    /** POST /bailleur/arrivants : le locataire qui emménage ; le serveur termine le bail en cours du lot. */
    suspend fun enregistrerArrivant(saisie: SaisieArrivant)

    /** PATCH /bailleur/arrivants/{id} : corriger un bail, qu'il ait un bailleur ou non. */
    suspend fun corrigerBail(bail: Int, correction: CorrectionBail)

    /** POST /bailleur/arrivants/{id}/terminer : terminer un bail (sortie réelle : aujourd'hui côté serveur si absente). */
    suspend fun terminerBail(bail: Int, sortie: LocalDate?)
}

/** L'onglet « Baux » par le client généré, à travers LA porte de la résidence. */
class ServiceBauxCSApi(private val session: SessionOuverte) : ServiceBauxCS {
    override val arrivantsServis: Boolean get() = session.installation.sert(VersionContrat.ARRIVANTS)

    override suspend fun baux(): List<Bail> = session.appeler { b, c ->
        val api = BailleurApi(b, c)
        if (arrivantsServis) api.getBailleurBauxDuConseil().map { it.lu() } else api.getBailleurTousLesBaux().map { it.lu() }
    }

    override suspend fun tousLesLots(): List<LotDuCompte> = session.appeler { b, c ->
        LotsApi(b, c).getLotsAdminTous().map { it.lu() }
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
}
