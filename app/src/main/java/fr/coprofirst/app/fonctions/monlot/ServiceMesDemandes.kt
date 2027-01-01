// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.CommandeSuivie
import fr.coprofirst.api.modeles.ConditionsCommande
import fr.coprofirst.api.routes.AccesApi
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat

/** Ce qu'une personne suit de ses demandes de badge (contrat 4.48.0, #812) : le serveur dit où en est chacune, et ne sert que les siennes. */
interface ServiceMesDemandes {
    /** L'installation sait suivre une demande, et en lire le motif ; sinon le formulaire d'avant, et rien à suivre. */
    val offertes: Boolean

    /** GET /acces/commandes/conditions : le prix de chaque type, et si le bailleur sera facturé. */
    suspend fun conditions(lot: Int): ConditionsCommande

    /** GET /acces/mes-commandes. */
    suspend fun lire(): List<CommandeSuivie>

    /** POST /acces/mes-commandes/{id}/liste-verifiee : « Ma liste est à jour ». */
    suspend fun listeVerifiee(demande: Int): CommandeSuivie
}

class ServiceMesDemandesApi(private val session: SessionOuverte) : ServiceMesDemandes {
    override val offertes get() = session.installation.sert(VersionContrat.DEMANDES_DE_BADGE)

    override suspend fun conditions(lot: Int) = session.appeler { b, c -> AccesApi(b, c).getAccesCommandesConditions(lot) }

    override suspend fun lire() = session.appeler { b, c -> AccesApi(b, c).getAccesMesCommandes() }

    override suspend fun listeVerifiee(demande: Int) = session.appeler { b, c -> AccesApi(b, c).postAccesMesCommandesCommandeIdListeVerifiee(demande) }
}
