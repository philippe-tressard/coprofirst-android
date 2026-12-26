// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.commun.ChaineGardee
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.LecturesGardees
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Base64

/** La page de la résidence à ouvrir dans le navigateur. */
data class PageNavigateur(val adresse: String, val moyen: MoyenNavigateur)

/** Ce que vaut une adresse de retour. */
internal sealed interface RetourNavigateur {
    /** Celle de LA demande en cours. Sans `toString` parlant : le code et son secret ne s'écrivent nulle part. */
    class Accepte(val installation: Installation, val code: String, val verificateur: String) : RetourNavigateur

    /** Aucune demande ne l'attend, ou elle répond à une autre : rien à en dire. */
    data object Etranger : RetourNavigateur

    /** Elle répond à la demande, mais trop tard, d'une autre résidence que celle ouverte, ou sans code. */
    data object Refuse : RetourNavigateur
}

/**
 * La demande de connexion confiée au navigateur (#698, coprofirst#3905 ; spec de coprofirst,
 * `specs/architecture/connexion-app-par-navigateur.md`) : la page de la résidence présente la passkey, puis
 * ramène à l'app un code à usage unique. L'app garde un secret dont la page n'a que le condensé (PKCE,
 * RFC 7636) : le code seul n'ouvre rien.
 *
 * - UNE demande à la fois, oubliée au retour, à la fermeture, à une autre connexion, ou après cinq minutes.
 * - [garde] est l'état d'instance que le système conserve : il peut arrêter l'app pendant que le navigateur
 *   est devant. Jamais un fichier, un réglage, ni un journal.
 * - Tout passe par le FRAGMENT des adresses : il ne part à aucun serveur.
 */
class DemandeNavigateur(
    private val garde: ChaineGardee = EnMemoire(),
    /** Le temps depuis le démarrage de l'appareil, en ms : changer l'heure n'y change rien. */
    private val horloge: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    @Serializable
    private class Gardee(val installation: Installation, val verificateur: String, val etat: String, val depuis: Long)

    /** Une demande neuve, qui remplace celle d'avant : la page à ouvrir. */
    fun ouvrir(installation: Installation, moyen: MoyenNavigateur): PageNavigateur {
        val demande = Gardee(installation, tirer(), tirer(), horloge())
        garde.ecrire(Json.encodeToString(demande))
        // Dans un Custom Tab, un lien suivi sans geste resterait au navigateur : la page attend un toucher.
        val attendUnToucher = if (moyen == MoyenNavigateur.Lien) "&voie=lien" else ""
        return PageNavigateur("${installation.url}$PAGE#defi=${condense(demande.verificateur)}&state=${demande.etat}$attendUnToucher", moyen)
    }

    fun oublier() = garde.ecrire("")

    /**
     * L'adresse de retour, jugée : sa demande (`state`), puis la résidence qui a émis le code (`iss`), égale
     * À LA LETTRE à celle ouverte. Celle d'une autre demande ne touche pas à celle qui attend.
     */
    internal fun juger(lien: String): RetourNavigateur {
        val recu = parametres(lien) ?: return RetourNavigateur.Etranger
        val demande = garde.lire()?.takeIf { it.isNotEmpty() }?.let { runCatching { Json.decodeFromString<Gardee>(it) }.getOrNull() }
        if (demande == null || recu["state"] != demande.etat) return RetourNavigateur.Etranger
        oublier()
        val code = recu["code"].orEmpty()
        val aTemps = horloge() - demande.depuis in 0..DUREE_MS
        if (!aTemps || recu["iss"] != demande.installation.url || code.isEmpty()) return RetourNavigateur.Refuse
        return RetourNavigateur.Accepte(demande.installation, code, demande.verificateur)
    }

    /** Rien ne survit à l'objet : la demande des tests et des aperçus. */
    private class EnMemoire : ChaineGardee {
        private var valeur: String? = null
        override fun lire() = valeur
        override fun ecrire(valeur: String) { this.valeur = valeur }
    }

    companion object {
        /** La page de la résidence qui présente la passkey pour l'app. */
        private const val PAGE = "/auth/connexion-app"

        /**
         * L'adresse de retour, que `coprofirst.fr` déclare à cette app seule (`assetlinks.json`) — la constante du
         * serveur (`auth/remise_app`), que le contrat ne publie pas ; le manifeste la réclame par son propre filtre.
         */
        const val HOTE_RETOUR = "coprofirst.fr"
        const val CHEMIN_RETOUR = "/app/retour"
        const val ADRESSE_RETOUR = "https://$HOTE_RETOUR$CHEMIN_RETOUR"

        const val DUREE_MS = 5 * 60 * 1000L

        private val alea = SecureRandom()

        /** 32 octets tirés, en base64url sans bourrage : 43 caractères, la forme que la page exige. */
        private fun tirer(): String = base64(ByteArray(32).also(alea::nextBytes))

        /** Le condensé du secret, celui que le serveur recalcule (PKCE, méthode S256). */
        internal fun condense(verificateur: String) = base64(LecturesGardees.condense(verificateur))

        private fun base64(octets: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(octets)

        /** Ce lien est-il une adresse de retour ? Il ne désigne alors aucune résidence. */
        fun estUnRetour(lien: String): Boolean = parametres(lien) != null

        /** Les paramètres du fragment, ou `null` si ce n'est pas l'adresse de retour ; un nom répété ne vaut rien. */
        private fun parametres(lien: String): Map<String, String>? {
            val uri = runCatching { URI(lien) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true) || !uri.rawAuthority.equals(HOTE_RETOUR, ignoreCase = true)) return null
            if (uri.path != CHEMIN_RETOUR) return null
            return uri.rawFragment.orEmpty().split('&').groupBy({ it.substringBefore('=') }, { it.substringAfter('=', "") })
                .mapNotNull { (nom, valeurs) -> valeurs.singleOrNull()?.let { v -> runCatching { nom to URLDecoder.decode(v, "UTF-8") }.getOrNull() } }
                .toMap()
        }
    }
}
