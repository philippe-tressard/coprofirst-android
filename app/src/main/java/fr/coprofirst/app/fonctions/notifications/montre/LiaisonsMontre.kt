// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.montre

import android.content.Context
import fr.coprofirst.app.commun.ReglagesAppareil
import fr.coprofirst.app.commun.ReglagesPreferences
import fr.coprofirst.app.session.AbonneSession
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * La liaison du téléphone à la montre Wear OS (#207, lot 2b), comme l'iPhone relie
 * l'Apple Watch : à l'OUVERTURE d'une résidence, si une montre joignable porte l'app, le
 * téléphone lui obtient un jeton de montre (émis, ou renouvelé s'il en a déjà un) et le lui
 * transmet avec l'adresse et le nom de la résidence ; à la FERMETURE, il le retire du serveur
 * et efface la montre.
 *
 * Abonnée au point d'accroche commun de la session (`AbonneSession`, #150, la liste de
 * `FabriqueParcoursEntree`) ; la résidence se reconnaît à son adresse, jamais à l'identité de
 * sa `SessionOuverte` (le parcours en crée une à chaque geste). Liaison éteinte
 * (`LiaisonMontre.ACTIF`, ici `actif`), ses deux gestes ne font rien.
 *
 * Sans montre, ou si Google Play services échoue ou ne répond pas (`BORNE`), le téléphone se
 * conduit comme sans liaison : aucune erreur, rien de visible, et le geste de session suit
 * (les abonnés suivants, la déconnexion) sans attendre plus que la borne.
 *
 * Seul l'identifiant de la montre se garde sur le téléphone (`MontresGardees`), jamais le
 * jeton : il ne fait que passer.
 *
 * La liaison dit aussi si la montre peut envoyer ses pages vues (#434, comme l'iPhone) : oui
 * seulement si l'installation honore le jeton à la mesure (coprofirst#3195, contrat 2.19.0, au
 * plancher depuis #447 : `Installation.sertLePlancher`) ET que le compte ne l'a pas refusée ;
 * un choix illisible vaut non.
 */
class LiaisonsMontre(
    fabriqueCanal: () -> CanalMontre,
    private val service: ServiceMontres,
    private val gardees: MontresGardees,
    private val actif: Boolean,
) : AbonneSession {
    /** Créé au premier geste seulement : liaison éteinte, rien ne touche Google Play services. */
    private val canal by lazy(fabriqueCanal)

    override suspend fun residenceOuverte(session: SessionOuverte) {
        if (!actif || !borne(false) { canal.montreJointe() }) return
        val adresse = session.installation.url
        val jeton = gardees.id(adresse)?.let { id -> renouvele(id, session) } ?: service.emettre(session)
        gardees.garder(adresse, jeton.id)
        val liaison = MessageLiaison.Liaison(adresse, session.installation.nom, jeton.jeton, jeton.expireLe.toString(), mesurePermise(session))
        borne(Unit) { canal.transmettre(liaison) }
    }

    /**
     * La montre peut-elle mesurer ? Le choix du compte ne se lit qu'à une installation qui dit
     * servir le plancher : un contrat absent ou illisible ne mesure pas.
     *
     * ⚠️ Divergence déclarée : l'iPhone transmet sa liaison avant d'avoir lu le compte, et y
     * permet la mesure tant qu'aucun refus n'est CONNU. Ici, la liaison lit elle-même le choix
     * (`GET /auth/me`) : un choix illisible ou non dit ferme la mesure, comme celle du téléphone
     * (`MesureAudience.mesurable`). Le défaut fermé l'emporte, et un compte qui n'a pas refusé
     * est mesuré de même sur les deux montres.
     */
    private suspend fun mesurePermise(session: SessionOuverte): Boolean {
        if (!session.installation.sertLePlancher) return false
        return try {
            service.refusMesure(session) == false
        } catch (_: ErreurService) {
            false
        }
    }

    /**
     * Appelée AVANT l'oubli des cookies (le DELETE part encore authentifié). Sur une session
     * refusée, le retrait peut échouer : la montre s'efface quand même, et le serveur fera
     * tomber le jeton (empreinte du compte, expiration).
     */
    override suspend fun residenceFermee(session: SessionOuverte) {
        if (!actif) return
        val adresse = session.installation.url
        val id = gardees.id(adresse) ?: return
        gardees.oublier(adresse)
        runCatching { service.retirer(id, session) }
        borne(Unit) { canal.transmettre(MessageLiaison.Effacement(adresse)) }
    }

    /**
     * Un geste vers Google Play services, borné : un échec ou un silence rend `defaut`. Un
     * dépassement ne se lève jamais en annulation — elle arrêterait le point d'accroche commun.
     */
    private suspend fun <T> borne(defaut: T, geste: suspend () -> T): T = try {
        withTimeoutOrNull(BORNE_MS) { geste() } ?: defaut
    } catch (annulee: CancellationException) {
        throw annulee
    } catch (_: Exception) {
        defaut
    }

    companion object {
        /** La liaison de l'app : Data Layer, client généré, préférences privées « montre ». */
        fun de(contexte: Context) = LiaisonsMontre(
            { CanalWearable(contexte.applicationContext) },
            ServiceMontresApi,
            MontresGardees(ReglagesPreferences(contexte.applicationContext, FICHIER)),
            LiaisonMontre.ACTIF,
        )

        /** Ce qu'un geste vers la montre peut attendre : au-delà, il compte pour échoué. */
        const val BORNE_MS = 5_000L

        /** Les préférences de la montre, exclues de toute sauvegarde comme le reste. */
        private const val FICHIER = "montre"
    }

    /** Un identifiant gardé que le serveur ne connaît plus (retiré, expiré, purgé) : on en émet un neuf. */
    private suspend fun renouvele(id: Int, session: SessionOuverte): JetonDeMontre? = try {
        service.renouveler(id, session)
    } catch (_: ErreurService.Introuvable) {
        null
    }
}

/** L'identifiant de la montre reliée, par résidence (son adresse) — jamais le jeton. */
class MontresGardees(private val reglages: ReglagesAppareil) {
    fun id(adresse: String): Int? = reglages.lire(PREFIXE + adresse)?.toIntOrNull()

    fun garder(adresse: String, id: Int) = reglages.ecrire(PREFIXE + adresse, id.toString())

    fun oublier(adresse: String) = reglages.ecrire(PREFIXE + adresse, null)

    private companion object {
        const val PREFIXE = "montre:"
    }
}
