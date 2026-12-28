// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import fr.coprofirst.api.modeles.BatimentPublic
import fr.coprofirst.api.modeles.ChangePasswordBody
import fr.coprofirst.api.modeles.DemandeModifCreate
import fr.coprofirst.api.modeles.DemandeModifRead
import fr.coprofirst.api.modeles.DemandeSuppressionCreate
import fr.coprofirst.api.modeles.MeUpdate
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.api.routes.AuthApi
import fr.coprofirst.app.commun.apercu.ServiceNoms
import fr.coprofirst.app.commun.apercu.ServiceNomsApi
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.session.VersionContrat
import kotlinx.serialization.json.Json

/**
 * Ce que l'écran Profil demande à la résidence ouverte, comme l'iOS (`ServiceProfil`,
 * `ServiceSuppressionCompte`). Les mots de passe ne partent qu'à l'hôte de la session
 * ouverte — confirmé par la garde de l'hôte à la connexion. Le nom tel qu'il sera affiché
 * (`ServiceNoms`, POST /noms/affiche) se lit sous la saisie de l'identité.
 */
interface ServiceProfil : ServiceNoms {
    /** GET /auth/me. */
    suspend fun moi(): UserRead

    /** PATCH /auth/me : l'identité ; `true` si un lien de confirmation est parti à une nouvelle adresse. */
    suspend fun modifierIdentite(saisie: SaisieIdentite, ancienne: String): Boolean

    /** POST /auth/change-password : un refus porte la phrase du serveur. */
    suspend fun changerMotDePasse(actuel: String, nouveau: String)

    /** PATCH /auth/me : la saisie d'une affaire du compte (`saisie_affaire`), pour tous ses appareils. */
    suspend fun choisirSaisie(mode: String)

    /** PATCH /auth/me : la langue de l'interface du compte, `fr` ou `en` (#470). */
    suspend fun choisirLangue(langue: String)

    /** PATCH /auth/me : « Ce que j'affiche » — le JSON des préférences et la restriction aux bâtiments. */
    suspend fun enregistrerPreferences(json: String, restreindre: Boolean)


    /** GET /auth/me/telemetrie : le JSON servi, mis en forme pour être partagé. */
    suspend fun exporterTelemetrie(): String

    /** DELETE /auth/me/telemetrie. */
    suspend fun effacerTelemetrie()

    /** GET /auth/me/demandes-modification. */
    suspend fun demandesModification(): List<DemandeModifRead>

    /** POST /auth/me/demande-modification : le conseil syndical valide. */
    suspend fun demanderModification(statut: String?, batiment: Int?, motif: String)

    /** GET /auth/batiments. */
    suspend fun batiments(): List<BatimentPublic>

    /**
     * GET /auth/demande-suppression : ma demande ouverte, le délai et ce qui sera effacé, SERVIS — ce que dit
     * l'effacement immédiat, si l'installation le sert (`VersionContrat.SUPPRESSION_IMMEDIATE`, #772).
     */
    suspend fun etatSuppression(): EtatSuppressionCompte

    /** POST /auth/demande-suppression : « Mot de passe incorrect. », « déjà en cours » sont des phrases du serveur. */
    suspend fun demanderSuppression(saisie: SaisieSuppression): IssueSuppression

    /** DELETE /auth/demande-suppression : retirée tant qu'elle n'est pas traitée. */
    suspend fun retirerDemandeSuppression()
}

/** Le Profil par le client GÉNÉRÉ, à travers la porte de la session ouverte. */
class ServiceProfilApi(private val session: SessionOuverte) : ServiceProfil, ServiceNoms by ServiceNomsApi(session) {
    private suspend fun <R> auth(requete: AuthApi.() -> R): R = session.appeler { base, client -> AuthApi(base, client).requete() }

    override suspend fun moi(): UserRead = auth { getAuthMe() }

    override suspend fun choisirSaisie(mode: String) {
        auth { patchAuthMe(MeUpdate(saisieAffaire = mode)) }
    }

    override suspend fun choisirLangue(langue: String) {
        auth { patchAuthMe(MeUpdate(langue = langue)) }
    }

    override suspend fun enregistrerPreferences(json: String, restreindre: Boolean) {
        auth { patchAuthMe(MeUpdate(preferencesNotifications = json, restreindreAMesBatiments = restreindre)) }
    }

    override suspend fun modifierIdentite(saisie: SaisieIdentite, ancienne: String): Boolean {
        auth { patchAuthMe(saisie.versMeUpdate(ancienne)) }
        return saisie.changeAdresse(ancienne)
    }

    override suspend fun changerMotDePasse(actuel: String, nouveau: String) =
        auth { postAuthChangePassword(ChangePasswordBody(motDePasseActuel = actuel, nouveauMotDePasse = nouveau)) }

    override suspend fun exporterTelemetrie(): String = JSON_LISIBLE.encodeToString(auth { getAuthMeTelemetrie() })

    override suspend fun effacerTelemetrie() = auth { deleteAuthMeTelemetrie() }

    override suspend fun demandesModification(): List<DemandeModifRead> = auth { getAuthMeDemandesModification() }

    override suspend fun demanderModification(statut: String?, batiment: Int?, motif: String) {
        auth { postAuthMeDemandeModification(DemandeModifCreate(statutSouhaite = statut, batimentIdSouhaite = batiment, motif = motif.nulSiVide())) }
    }

    override suspend fun batiments(): List<BatimentPublic> = auth { getAuthBatiments() }

    override suspend fun etatSuppression(): EtatSuppressionCompte {
        val immediat = session.installation.sert(VersionContrat.SUPPRESSION_IMMEDIATE)
        return EtatSuppressionCompte.depuis(auth { getAuthDemandeSuppression(effacementImmediat = true.takeIf { immediat }) }, immediat)
    }

    override suspend fun demanderSuppression(saisie: SaisieSuppression): IssueSuppression {
        val corps = DemandeSuppressionCreate(
            motDePasse = saisie.motDePasse,
            motif = saisie.motif.nulSiVide(),
            raison = saisie.raison,
            effacementImmediat = true.takeIf { saisie.immediat },
        )
        return IssueSuppression.de(auth { postAuthDemandeSuppression(corps) })
    }

    override suspend fun retirerDemandeSuppression() = auth { deleteAuthDemandeSuppression() }

    private companion object {
        val JSON_LISIBLE = Json { prettyPrint = true }
    }
}
