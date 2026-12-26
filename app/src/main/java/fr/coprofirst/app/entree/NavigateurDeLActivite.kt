// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.net.toUri

/** Ce que le navigateur a rendu. */
sealed interface IssueNavigateur {
    /** Une adresse de retour, à juger (`DemandeNavigateur.juger`). */
    class Retour(val lien: String) : IssueNavigateur

    /** La personne a fermé la page : rien ne se dit. */
    data object Fermee : IssueNavigateur

    /** Le navigateur ne s'est pas ouvert, ou n'a pas reconnu l'app comme celle de `coprofirst.fr`. */
    data object Echec : IssueNavigateur
}

/** Ce qui ouvre la page de la résidence (#698) : l'activité ; un faux, en test. */
interface NavigateurDeConnexion {
    /** Ce que permet le navigateur de l'appareil ; `null` : rien qui rende la main à l'app seule. */
    val moyen: MoyenNavigateur?

    fun ouvrir(page: PageNavigateur)
}

/** Posé par `ActiviteAccueil` ; absent des tests d'interface qui n'en ont pas besoin, et des aperçus. */
val LocalNavigateurDeConnexion = staticCompositionLocalOf<NavigateurDeConnexion?> { null }

/**
 * Le navigateur par défaut de l'appareil, qui a les passkeys de la personne : par Auth Tab s'il le connaît, sinon dans un
 * Custom Tab si le système confie `coprofirst.fr` à l'app. Sans l'un ni l'autre, une autre app pourrait
 * recevoir le code : le geste ne s'offre pas.
 *
 * À créer AVEC l'activité, avant son démarrage : le système rend le résultat d'Auth Tab à celle qu'il a recréée.
 */
class NavigateurDeLActivite(private val activite: ComponentActivity, private val rendu: (IssueNavigateur) -> Unit) : NavigateurDeConnexion {
    private val onglet = AuthTabIntent.registerActivityResultLauncher(activite) { resultat ->
        rendu(
            when (resultat.resultCode) {
                AuthTabIntent.RESULT_OK -> resultat.resultUri?.let { IssueNavigateur.Retour(it.toString()) } ?: IssueNavigateur.Echec
                AuthTabIntent.RESULT_CANCELED -> IssueNavigateur.Fermee
                else -> IssueNavigateur.Echec // vérification refusée ou trop longue
            },
        )
    }

    private val navigateur: String? get() = CustomTabsClient.getPackageName(activite, null)

    override val moyen: MoyenNavigateur?
        get() = when {
            navigateur?.let { CustomTabsClient.isAuthTabSupported(activite, it) } == true -> MoyenNavigateur.Onglet
            retourConfieALApp() -> MoyenNavigateur.Lien
            else -> null
        }

    override fun ouvrir(page: PageNavigateur) {
        val adresse = page.adresse.toUri()
        try {
            when (page.moyen) {
                MoyenNavigateur.Onglet -> AuthTabIntent.Builder().build().also { it.intent.setPackage(navigateur) }
                    .launch(onglet, adresse, DemandeNavigateur.HOTE_RETOUR, DemandeNavigateur.CHEMIN_RETOUR)
                MoyenNavigateur.Lien -> CustomTabsIntent.Builder().build().also { it.intent.setPackage(navigateur) }.launchUrl(activite, adresse)
            }
        } catch (_: ActivityNotFoundException) {
            rendu(IssueNavigateur.Echec)
        }
    }

    /** Le système ouvre-t-il l'adresse de retour dans l'app, et elle seule, sans demander ? */
    private fun retourConfieALApp(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) domaineVerifie()
        else {
            val retour = Intent(Intent.ACTION_VIEW, DemandeNavigateur.ADRESSE_RETOUR.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
            activite.packageManager.resolveActivity(retour, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == activite.packageName
        }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun domaineVerifie(): Boolean {
        val etat = activite.getSystemService(DomainVerificationManager::class.java)?.getDomainVerificationUserState(activite.packageName) ?: return false
        return etat.isLinkHandlingAllowed &&
            etat.hostToStateMap[DemandeNavigateur.HOTE_RETOUR] == DomainVerificationUserState.DOMAIN_STATE_VERIFIED
    }
}
