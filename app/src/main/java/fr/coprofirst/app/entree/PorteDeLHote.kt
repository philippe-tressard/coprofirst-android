// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.GardeHote
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.OrigineAdresse
import fr.coprofirst.app.session.PreuveHote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Le geste que la confirmation de l'hôte a suspendu, et qui reprend une fois l'hôte confirmé. */
sealed interface SuiteConfirmation {
    data object MotDePasse : SuiteConfirmation

    /** La page de la résidence, dans le navigateur (#698) : une page imitée y tromperait autant. */
    data class Navigateur(val moyen: MoyenNavigateur) : SuiteConfirmation
}

/**
 * LA porte d'un hôte, avant de lui envoyer un mot de passe ou d'ouvrir sa page : la règle est dans
 * `GardeHote`, la feuille dans `FeuilleConfirmationHote`. Sortie de `ParcoursEntree` avec son second geste (#698).
 */
internal class PorteDeLHote(
    private val etat: MutableStateFlow<EtatEntree>,
    private val garde: GardeHote,
    private val portee: CoroutineScope,
    private val lirePreuve: suspend (AdresseInstallation) -> PreuveHote,
) {
    /** Peut-on y aller tout de suite ? Sinon la confirmation s'ouvre, RIEN ne part. */
    fun passer(installation: Installation, adresse: AdresseInstallation, suite: SuiteConfirmation): Boolean {
        // L'origine d'une adresse venue d'un QR ou d'un lien vaut tant que le champ la porte.
        val origine = etat.value.venue?.takeIf { it.adresse == adresse }?.origine ?: OrigineAdresse.Saisie
        if (!garde.exigeConfirmation(adresse, origine)) return true
        etat.update { it.copy(confirmation = ConfirmationHote(installation, suite)) }
        portee.launch {
            val preuve = lirePreuve(adresse)
            etat.update { e -> e.copy(confirmation = e.confirmation?.takeIf { it.installation == installation }?.copy(preuve = preuve)) }
        }
        return false
    }

    /** « Me connecter à cette adresse » : ce qui reprend, ou `null` si l'hôte n'est pas confirmé. */
    fun confirmer(): SuiteConfirmation? {
        val confirmation = etat.value.confirmation ?: return null
        val adresse = confirmation.installation.adresse ?: return null
        if (!garde.confirmer(adresse, confirmation.preuve, confirmation.secondAccord)) return null
        etat.update { it.copy(confirmation = null) }
        return confirmation.suite
    }

    fun basculerSecondAccord() = etat.update { e -> e.copy(confirmation = e.confirmation?.let { it.copy(secondAccord = !it.secondAccord) }) }

    fun renoncer() = etat.update { it.copy(confirmation = null) }
}
