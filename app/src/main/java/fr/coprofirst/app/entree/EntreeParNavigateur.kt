// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.Connexion
import fr.coprofirst.app.session.Decouverte
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Les gestes de la passkey par le navigateur (#698), que l'écran de connexion appelle. */
interface ActionsNavigateur {
    /** « Se connecter avec une passkey », par la page de la résidence. */
    fun seConnecter(moyen: MoyenNavigateur)

    /** La résidence reconnue, relue : ce qu'on en sait peut dater d'une session d'avant sa mise à jour. */
    fun relireLaResidence()

    /** Aller à l'adresse que la résidence déclare : elle se découvre, puis se confirme. */
    fun allerA(adresse: AdresseInstallation)

    /** Pour les aperçus : aucun geste ne fait rien. */
    object Inertes : ActionsNavigateur {
        override fun seConnecter(moyen: MoyenNavigateur) = Unit
        override fun relireLaResidence() = Unit
        override fun allerA(adresse: AdresseInstallation) = Unit
    }
}

/**
 * La connexion par la page de la résidence, dans le navigateur (#698), pour les appareils qui ne savent pas
 * présenter une passkey eux-mêmes (`VoiePasskey`) : l'aller, puis le retour. Une partie de
 * `ParcoursEntree`, dont elle partage l'état : la connexion elle-même reste à lui ([entrerApres]).
 */
class EntreeParNavigateur internal constructor(
    private val etat: MutableStateFlow<EtatEntree>,
    private val portee: CoroutineScope,
    private val porte: PorteDeLHote,
    private val demande: DemandeNavigateur,
    private val connexion: Connexion,
    private val decouverte: Decouverte,
    /** Une adresse venue d'ailleurs : le champ la prend, la garde de l'hôte la confirmera. */
    private val recevoir: (AdresseInstallation) -> Unit,
    /** Une connexion (`false` si la personne renonce), puis l'ouverture de la résidence. */
    private val entrerApres: (Installation, suspend () -> Boolean) -> Unit,
) : ActionsNavigateur {
    /**
     * La garde de l'hôte d'abord, comme avant un mot de passe — la page d'un imitateur tromperait autant —,
     * puis la page de la résidence. La suite est au retour ([revenir]).
     */
    override fun seConnecter(moyen: MoyenNavigateur) {
        val installation = etat.value.takeIf { it.passkeyServie && !it.connexionEnCours }?.reconnue ?: return
        val adresse = installation.adresse ?: return
        if (!installation.sert(VersionContrat.CONNEXION_APP) || installation.adresseDeclareeAutre != null) return
        if (!porte.passer(installation, adresse, SuiteConfirmation.Navigateur(moyen))) return
        etat.update { it.copy(pageAOuvrir = demande.ouvrir(installation, moyen), erreurConnexion = null) }
    }

    /** L'écran a pris la page à ouvrir. */
    fun pageOuverte() = etat.update { it.copy(pageAOuvrir = null) }

    /** Ce que le navigateur a rendu ; la demande s'oublie dans tous les cas. */
    fun rendu(issue: IssueNavigateur) {
        when (issue) {
            is IssueNavigateur.Retour -> revenir(issue.lien)
            IssueNavigateur.Fermee -> Unit
            IssueNavigateur.Echec -> dire(ErreurService.NavigateurSansRetour)
        }
        oublier()
    }

    /** L'adresse de retour : jugée d'abord (`DemandeNavigateur.juger`), le code n'est envoyé qu'ensuite, une fois. */
    fun revenir(lien: String) {
        when (val retour = demande.juger(lien)) {
            is RetourNavigateur.Accepte -> {
                etat.update { it.auRetourDuNavigateur(retour.installation) }
                entrerApres(retour.installation) {
                    connexion.ouvrirParCode(retour.installation, retour.code, retour.verificateur)
                    true
                }
            }
            RetourNavigateur.Refuse -> dire(ErreurService.NavigateurSansRetour)
            RetourNavigateur.Etranger -> Unit
        }
    }

    /** Une autre connexion commence : le retour d'une page restée ouverte ne la double pas. */
    fun oublier() = demande.oublier()

    override fun relireLaResidence() {
        val connue = etat.value.reconnue ?: return
        portee.launch {
            val servie = decouverte.relire(connue)
            etat.update { if (it.reconnue == connue) it.copy(reconnue = servie) else it }
        }
    }

    override fun allerA(adresse: AdresseInstallation) = recevoir(adresse)

    private fun dire(erreur: ErreurService) = etat.update { it.copy(erreurConnexion = erreur) }
}
