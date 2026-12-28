// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.api.infrastructure.ClientException
import fr.coprofirst.api.modeles.CodeAEchanger
import fr.coprofirst.api.modeles.LoginRequest
import fr.coprofirst.api.modeles.PasskeyPresentee
import fr.coprofirst.api.routes.AuthApi
import fr.coprofirst.app.navigation.OuvertureResidence
import fr.coprofirst.app.navigation.ServiceCompteApi
import fr.coprofirst.app.navigation.moiOuRien
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.ConnectionPool
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/**
 * La connexion à une installation : POST /auth/login par le client généré, sur la
 * session HTTP de l'hôte (les jetons y restent, en cookies, en mémoire). Seule la garde
 * de l'hôte l'appelle : aucun écran n'envoie un mot de passe sans y être passé.
 */
class Connexion(
    private val sessions: SessionsParHote = SessionsParHote(),
    private val fond: CoroutineDispatcher = Dispatchers.IO,
    private val baseApi: (AdresseInstallation) -> String = { it.baseApi },
    /** L'installation déclare-t-elle l'app pour ses passkeys ? `null` : inconnu. Lu après un échec seulement. */
    private val passkeysDeclarees: suspend (AdresseInstallation) -> Boolean? = { PreuveHote.passkeysDeclarees(it) },
) {
    /**
     * @throws ErreurService toujours ce type : chaque échec a sa phrase. Un 403 vient APRÈS le
     * mot de passe reconnu (compte en attente, adresse à vérifier, passkey exigée de
     * l'administrateur, coprofirst#3775) : sa phrase servie se dit telle quelle, jamais
     * « identifiants refusés » (#638), comme l'iOS — elle ne se compare à rien (#500).
     */
    suspend fun connecter(installation: Installation, email: String, motDePasse: String) {
        val api = auth(installation)
        enFond({ refus ->
            when (refus.statusCode) {
                403 -> ErreurService.refus(refus) ?: ErreurService.IdentifiantsRefuses
                401, 422 -> ErreurService.IdentifiantsRefuses
                else -> null
            }
        }) { api.postAuthLogin(LoginRequest(email.trim(), motDePasse)) }
    }

    /**
     * Se connecter avec une PASSKEY (#638), comme le site : le défi (POST /auth/passkeys/connexion/defi,
     * public, sans adresse), que l'appareil signe, puis la preuve (POST /auth/passkeys/connexion), qui
     * ouvre la même session que le mot de passe, en cookies de l'hôte. Aucun secret ne part : une
     * passkey est liée à son domaine, l'appareil ne la présente qu'à lui — d'où, ici, pas de garde de
     * l'hôte. Les refus du serveur (passkey non reconnue, indisponible à cette adresse, compte en
     * attente) disent leur phrase servie. Garde, comme l'iOS : un défi dont le domaine (`rpId`) n'est pas
     * l'hôte appelé ne se signe pas — l'app est associée à plusieurs domaines, et un faux serveur
     * relaierait sinon le défi d'un vrai pour en obtenir la preuve.
     * @return `false` si la personne renonce sur l'appareil : rien ne s'est ouvert, rien ne se dit.
     * @throws ErreurService toujours ce type.
     */
    suspend fun connecterParPasskey(installation: Installation, authentificateur: Authentificateur): Boolean {
        val api = auth(installation)
        val defi = enFond { api.postAuthPasskeysConnexionDefi() }
        val domaine = (defi["rpId"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (!domaine.equals(installation.adresse?.let { URI(it.url).host }, ignoreCase = true)) throw ErreurService.PasskeyImpossible
        val reponse = presenter(installation, authentificateur, JsonObject(defi.mapValues { it.value ?: JsonNull }).toString()) ?: return false
        val preuve = runCatching { Json.parseToJsonElement(reponse).jsonObject }.getOrElse { throw ErreurService.PasskeyImpossible }
        enFond { api.postAuthPasskeysConnexion(PasskeyPresentee(preuve)) }
        return true
    }

    /**
     * L'appareil présente la passkey. Il refuse celles d'une installation qui ne déclare pas l'app, sous des formes
     * qui n'en disent rien — un échec, « aucune passkey », parfois un renoncement : la déclaration se relit
     * alors, et l'écran dit ce qui manque (#698).
     */
    private suspend fun presenter(installation: Installation, authentificateur: Authentificateur, options: String): String? {
        val issue = runCatching { authentificateur.presenter(options) }
        val erreur = issue.exceptionOrNull()
        if (erreur != null && erreur !is ErreurService || issue.getOrNull() != null) return issue.getOrThrow()
        if (installation.adresse?.let { passkeysDeclarees(it) } == false) throw ErreurService.PasskeysNonDeclarees
        return issue.getOrThrow()
    }

    /**
     * Ouvrir la session contre le code que le navigateur a rapporté (#698, POST /auth/app/session) : la même que
     * celle du mot de passe, en cookies de l'hôte. Il part UNE fois, sans nouvel essai, celui d'OkHttp compris
     * (`EnvoiUnique`) — sur une connexion neuve : une ancienne, fermée par le serveur, perdrait le seul envoi.
     * Si la réponse se perd, la personne recommence.
     * @throws ErreurService toujours ce type ; un refus dit sa phrase servie.
     */
    suspend fun ouvrirParCode(installation: Installation, code: String, verificateur: String) {
        val adresse = installation.adresse ?: throw ErreurService.Inattendue
        val client = sessions.client(adresse).newBuilder()
            .retryOnConnectionFailure(false).connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS)).addInterceptor(EnvoiUnique).build()
        enFond { AuthApi(baseApi(adresse), client).postAuthAppSession(CodeAEchanger(code = code, codeVerifier = verificateur)) }
    }

    private fun auth(installation: Installation): AuthApi {
        val adresse = installation.adresse ?: throw ErreurService.Inattendue
        return AuthApi(baseApi(adresse), sessions.client(adresse))
    }

    /**
     * Un appel d'entrée, hors du fil principal : chaque échec devient une `ErreurService` — d'abord
     * celle que `refus` donne au refus du serveur, puis 429 (trop d'essais), puis la règle commune.
     */
    private suspend fun <T> enFond(refus: (ClientException) -> ErreurService? = { null }, appel: () -> T): T = withContext(fond) {
        try {
            appel()
        } catch (annulation: CancellationException) {
            throw annulation
        } catch (erreur: ClientException) {
            throw refus(erreur) ?: if (erreur.statusCode == 429) ErreurService.TropDEssais else ErreurService.depuis(erreur)
        } catch (erreur: Exception) {
            throw ErreurService.depuis(erreur)
        }
    }

    /**
     * Le compte (GET /auth/me), lu sitôt connecté et AVANT d'ouvrir la résidence (#391, comme
     * `Parcours.ouvrirApresLeCompte` de l'iOS) ; sans compte s'il ne se lit pas — rien ne s'en bloque.
     */
    suspend fun lireLeCompte(installation: Installation) =
        OuvertureResidence(ServiceCompteApi(SessionOuverte(installation, sessions, fond, baseApi)).moiOuRien())

    /** Une session est gardée sur l'appareil pour cette résidence (sans rien lire). */
    fun aUneSessionGardee(installation: Installation): Boolean =
        installation.adresse?.let { sessions.gardees.contient(it.cleCoffre) } == true

    /**
     * « Activer » : la session ouverte se garde sur l'appareil (son jeton de
     * rafraîchissement), sous la meilleure protection qu'il offre — rendue pour que l'écran
     * la dise ; `null` si rien n'a pu être gardé. Comme `activerFaceID` de l'iOS.
     */
    suspend fun garder(installation: Installation): ProtectionSession? {
        val adresse = installation.adresse ?: return null
        val jeton = sessions.cookie(adresse, SessionsParHote.JETON_RAFRAICHISSEMENT) ?: return null
        return withContext(fond) {
            sessions.gardees.garder(adresse.cleCoffre, jeton)?.takeIf { sessions.gardees.contient(adresse.cleCoffre) }
        }
    }

    /**
     * Rouvre une session gardée : la biométrie (ou le code) déverrouille le jeton, puis
     * POST /auth/refresh par LA porte du renouvellement — le jeton neuf y remplace l'ancien.
     * @throws ReprisePerdue quand rien ne se rouvre plus (jeton refusé, biométrie changée) :
     *   la session gardée est effacée ;
     * @throws RepriseAnnulee quand l'utilisateur renonce : elle reste gardée ;
     * @throws ErreurService pour le reste (réseau…) : elle reste gardée.
     */
    suspend fun reprendre(installation: Installation, deverrouillage: Deverrouillage) {
        val adresse = installation.adresse ?: throw ReprisePerdue
        val cle = adresse.cleCoffre
        val jeton = when (val lecture = sessions.gardees.lire(cle, deverrouillage)) {
            is LectureSession.Jeton -> lecture.valeur
            LectureSession.Annulee -> throw RepriseAnnulee
            LectureSession.Perdue -> throw ReprisePerdue
        }
        val base = baseApi(adresse)
        val renouvelee = withContext(fond) {
            try {
                sessions.poserJeton(adresse, base, jeton)
                sessions.renouvellement.renouveler(cle) { sessions.rafraichir(adresse, base) }
            } catch (annulation: CancellationException) {
                throw annulation
            } catch (erreur: IOException) {
                throw ErreurService.depuis(erreur)
            } catch (erreur: RuntimeException) {
                throw ErreurService.depuis(erreur)
            }
        }
        // Refusée : `rafraichir` a déjà tout effacé.
        if (!renouvelee) throw ReprisePerdue
    }

    /**
     * Entrer sans réseau, la biométrie passée (la reprise a échoué faute de réseau) : la
     * dernière lecture gardée s'ouvre en CONSULTATION — plus rien ne part vers cet hôte,
     * hors la reprise de sa session. Une lecture trop ancienne est effacée, et dite.
     */
    fun consulterHorsLigne(installation: Installation): LectureDisponible {
        val adresse = installation.adresse ?: return LectureDisponible.Aucune
        return sessions.lectures?.consulter(adresse.cleCoffre) ?: LectureDisponible.Aucune
    }

    /**
     * Le réseau est revenu : la session se rouvre sans redemander la biométrie (le jeton lu
     * à l'entrée attend dans la session HTTP), et la consultation se referme. Un refus du
     * serveur efface la session gardée et les lectures, et lève `ReprisePerdue`.
     */
    suspend fun reprendreEnLigne(installation: Installation) {
        val adresse = installation.adresse ?: throw ReprisePerdue
        val base = baseApi(adresse)
        val renouvelee = withContext(fond) {
            try {
                sessions.renouvellement.renouveler(adresse.cleCoffre) { sessions.rafraichir(adresse, base) }
            } catch (annulation: CancellationException) {
                throw annulation
            } catch (erreur: Exception) {
                throw ErreurService.depuis(erreur)
            }
        }
        if (!renouvelee) throw ReprisePerdue
        sessions.lectures?.quitterLaConsultation(adresse.cleCoffre)
    }

    /**
     * Se déconnecter : le serveur révoque la session ; quoi qu'il réponde, l'app
     * l'oublie, session gardée comprise — une déconnexion ne se refuse pas. Rend `true` si
     * le serveur a répondu (#177, `ServiceAPI.deconnecter` de l'iOS) : 200, ou 401 — la
     * session y était déjà morte, rien de plus à révoquer ; `false` s'il n'a pas été joint
     * (réseau, 5xx…) : il la révoquera à son expiration.
     */
    suspend fun deconnecter(installation: Installation): Boolean {
        val adresse = installation.adresse ?: return true
        return withContext(fond) {
            val atteint = try {
                AuthApi(baseApi(adresse), sessions.client(adresse)).postAuthLogout()
                true
            } catch (annulee: CancellationException) {
                throw annulee
            } catch (refus: ClientException) {
                refus.statusCode == 401
            } catch (_: Exception) {
                false
            }
            sessions.oublierLaSession(adresse)
            atteint
        }
    }

    /** Le serveur a déjà fermé la session avec le compte (#772) : elle s'oublie ici, sans un appel de plus. */
    fun oublier(installation: Installation) {
        installation.adresse?.let(sessions::oublierLaSession)
    }
}

/** L'utilisateur a renoncé à déverrouiller : la session reste gardée, rien ne se dit. */
data object RepriseAnnulee : Exception()

/** La session gardée ne se rouvre plus : le mot de passe, courriel pré-rempli. */
data object ReprisePerdue : Exception()
