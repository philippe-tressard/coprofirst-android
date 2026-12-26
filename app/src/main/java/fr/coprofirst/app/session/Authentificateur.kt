// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import android.content.Context
import android.os.Build
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Ce qui présente une passkey (#638) : l'appareil, par Credential Manager ; un faux, en test.
 * Il reçoit les options du défi telles que le serveur les sert (JSON WebAuthn) et rend la
 * réponse de l'appareil telle que le site la rapporte (`PublicKeyCredential` en JSON).
 */
fun interface Authentificateur {
    /**
     * @return la réponse, ou `null` si la personne renonce (rien ne se dit) ;
     * @throws ErreurService `AucunePasskey` ou `PasskeyImpossible`.
     */
    suspend fun presenter(options: String): String?
}

/**
 * Credential Manager d'AndroidX, au service du SYSTÈME seul : Android 14 et plus
 * (`disponible`). En dessous, la passkey exigerait `credentials-play-services-auth`, que la
 * licence refuse (point 4) : la passkey y passe par le navigateur (#698, `VoiePasskey`).
 * Divergence déclarée (définitive) : l'iOS présente la passkey sur tous ses appareils ; ici,
 * Android 13 et moins ne le peut pas sans une bibliothèque de Google que la licence exclut.
 *
 * @param contexte celui d'une ACTIVITÉ : le système y pose sa feuille de choix.
 */
class AuthentificateurAppareil(private val contexte: Context) : Authentificateur {
    override suspend fun presenter(options: String): String? {
        val demande = GetCredentialRequest(listOf(GetPublicKeyCredentialOption(options)))
        val resultat = try {
            CredentialManager.create(contexte).getCredential(contexte, demande)
        } catch (annulation: CancellationException) {
            throw annulation
        } catch (_: GetCredentialCancellationException) {
            return null
        } catch (_: GetCredentialInterruptedException) {
            return null
        } catch (_: NoCredentialException) {
            throw ErreurService.AucunePasskey
        } catch (_: GetCredentialException) {
            throw ErreurService.PasskeyImpossible
        }
        return (resultat.credential as? PublicKeyCredential)?.authenticationResponseJson ?: throw ErreurService.PasskeyImpossible
    }

    companion object {
        /** Le service du système existe-t-il ici ? Android 14 (API 34) et plus. */
        val disponible: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    }
}
