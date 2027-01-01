// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.infrastructure.ClientException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient

/**
 * La résidence où une session est ouverte, et LA porte de ses requêtes : le service de
 * chaque menu appelle le client généré par `appeler`, sur la session HTTP de l'hôte
 * (ses cookies), hors du fil principal, et toute erreur en sort en `ErreurService`.
 *
 * ```
 * interface ServiceProfil { suspend fun moi(): UserRead }
 * class ServiceProfilApi(private val session: SessionOuverte) : ServiceProfil {
 *     override suspend fun moi() = session.appeler { base, client -> AuthApi(base, client).getAuthMe() }
 * }
 * ```
 * Le renouvellement d'une session expirée se fait ici, et ici seulement (#13) : sur un
 * 401, POST /auth/refresh par LA porte (`Renouvellement`), puis la requête se rejoue UNE
 * fois ; un renouvellement refusé, ou un second 401, sort en `SessionExpiree`. Ce refus
 * qui tient efface la session de l'appareil et se signale (`SessionsParHote.refusees`) : l'app quitte la
 * résidence (#201, `SessionsRefusees` de l'iOS). Sans réponse du serveur, rien ne se
 * signale. Aucun service n'a à s'en soucier.
 */
class SessionOuverte private constructor(
    val installation: Installation,
    private val sessions: SessionsParHote,
    private val fond: CoroutineDispatcher,
    /** Les fichiers de `/uploads/` qu'elle lit se gardent-ils pour la consultation hors ligne ? `sansGarderLesFichiers` : non. */
    val garde: Boolean,
    private val baseApi: (AdresseInstallation) -> String,
) {
    constructor(
        installation: Installation,
        sessions: SessionsParHote,
        fond: CoroutineDispatcher = Dispatchers.IO,
        baseApi: (AdresseInstallation) -> String = { it.baseApi },
    ) : this(installation, sessions, fond, garde = true, baseApi)

    private val adresse: AdresseInstallation = requireNotNull(installation.adresse) { "adresse non normalisée" }

    /**
     * La même session, dont aucun fichier de `/uploads/`, ne serait-ce qu'affiché, ne se garde sur l'appareil (#873) : celle des
     * pages réservées (`PageDeNavigation.reservee`, posée par `RegistreDesMenus.Ecran`), qui ne se consultent pas hors ligne. Un
     * document servi par sa route se garde comme avant. Une seule : un écran s'en souvient par elle.
     */
    val sansGarderLesFichiers: SessionOuverte by lazy { if (garde) SessionOuverte(installation, sessions, fond, garde = false, baseApi) else this }

    /** Le client de l'hôte ; sans garder les fichiers, chaque requête le dit à la porte des lectures, avant elle. */
    private fun client(): OkHttpClient =
        sessions.client(adresse).let { if (garde) it else it.newBuilder().apply { interceptors().add(0, FichierNonGarde.marque) }.build() }

    /** @throws ErreurService toujours ce type : chaque échec a sa phrase. */
    suspend fun <R> appeler(requete: (base: String, client: Call.Factory) -> R): R = withContext(fond) {
        val base = baseApi(adresse)
        try {
            val avant = sessions.renouvellement.releve(adresse.cleCoffre)
            var envoi = false
            val client = client().newBuilder()
                .addInterceptor { envoi = envoi || EnvoisEnVol.compte(it.request()); it.proceed(it.request()) }.build()
            try {
                requete(base, client)
            } catch (refus: Exception) {
                // Comme `rejouerSurRefus` de l'iOS.
                if (!estExpiree(refus)) throw refus
                // Un envoi refusé n'a pas encore sa réponse : il compte le temps du renouvellement et du rejeu (#823).
                EnvoisEnVol.pendant(envoi) {
                    if (!renouveler(base, avant)) {
                        sessions.signalerRefus(adresse)
                        throw refus
                    }
                    try {
                        requete(base, client())
                    } catch (encore: Exception) {
                        if (estExpiree(encore)) {
                            sessions.oublierLaSession(adresse)
                            sessions.signalerRefus(adresse)
                        }
                        throw encore
                    }
                }
            }
        } catch (annulation: CancellationException) {
            throw annulation
        } catch (erreur: Exception) {
            throw ErreurService.depuis(erreur)
        }
    }

    /** Un 401 du client généré, ou d'une lecture hors contrat (un fichier protégé, qui le dit `SessionExpiree`). */
    private fun estExpiree(refus: Exception) =
        (refus as? ClientException)?.statusCode == 401 || refus == ErreurService.SessionExpiree

    private suspend fun renouveler(base: String, depuis: Int): Boolean =
        sessions.renouvellement.renouveler(adresse.cleCoffre, depuis) { sessions.rafraichir(adresse, base) }
}
