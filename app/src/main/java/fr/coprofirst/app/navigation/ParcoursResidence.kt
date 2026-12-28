// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.coprofirst.api.modeles.OptOutTelemetrieBody
import fr.coprofirst.api.modeles.Revue
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.api.routes.AuthApi
import fr.coprofirst.api.routes.NotificationsApi
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.RolesConnus
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import fr.coprofirst.app.session.audience.MesureAudience
import fr.coprofirst.app.session.audience.ReponseMesure
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Ce que la navigation lit du compte, et ce qu'elle lui demande : GET /auth/me, le nombre de ses alertes non lues, ses réponses. */
interface ServiceCompte {
    suspend fun moi(): UserRead

    /**
     * PATCH /auth/me/opt-out-telemetrie : la réponse à la question de la mesure d'audience (#757), dans les deux sens. `anonyme` :
     * elle a été donnée au texte qui annonce le comptage sans le nom (#769) ; sinon le champ ne part pas, et un « Non » ne compte rien.
     */
    suspend fun repondreMesure(accepte: Boolean, anonyme: Boolean)

    /** POST /auth/question-mesure/fermer : la question fermée sans réponse, que le serveur ne repose plus (coprofirst#4255). */
    suspend fun fermerLaQuestion()

    /** POST /auth/question-mesure/plus-tard (greffée) : ni réponse ni refus, le serveur la repose à la connexion suivante (#769). */
    suspend fun reporterLaQuestion()

    /** GET /auth/passkeys et GET /auth/identites : ce qui ouvre le compte sans mot de passe (#758). Les deux ou rien : le serveur refuse une réponse partielle. */
    suspend fun moyensDEntree(): List<MoyenDEntree>

    /** POST /auth/moyens-d-entree/revue (greffée) : une réponse par ligne ; le compte relu revient. */
    suspend fun repondreAuxMoyens(motDePasse: String, reponses: Map<MoyenDEntree, Boolean>): UserRead

    /** Compté sur GET /notifications : aucune route ne sert ce nombre seul (l'iOS de même). */
    suspend fun nonLues(): Int
}

class ServiceCompteApi(private val session: SessionOuverte) : ServiceCompte {
    override suspend fun moi(): UserRead = session.appeler { base, client -> AuthApi(base, client).getAuthMe() }

    override suspend fun repondreMesure(accepte: Boolean, anonyme: Boolean) {
        val reponse = OptOutTelemetrieBody(!accepte, anonyme = true.takeIf { anonyme })
        session.appeler { base, client -> AuthApi(base, client).patchAuthMeOptOutTelemetrie(reponse) }
    }

    override suspend fun fermerLaQuestion() {
        session.appeler { base, client -> AuthApi(base, client).postAuthQuestionMesureFermer() }
    }

    override suspend fun reporterLaQuestion() {
        session.appeler { base, client -> AuthApi(base, client).postAuthQuestionMesurePlusTard() }
    }

    override suspend fun moyensDEntree(): List<MoyenDEntree> = session.appeler { base, client ->
        AuthApi(base, client).run { getAuthPasskeys().map { it.lu() } + getAuthIdentites().map { it.lu() } }
    }

    override suspend fun repondreAuxMoyens(motDePasse: String, reponses: Map<MoyenDEntree, Boolean>): UserRead {
        val (gardes, retires) = reponses.keys.partition { reponses[it] == true }
        val revue = Revue(motDePasse, gardes.map { it.designe() }, retires.map { it.designe() })
        return session.appeler { base, client -> AuthApi(base, client).postAuthMoyensDEntreeRevue(revue) }
    }

    override suspend fun nonLues(): Int =
        session.appeler { base, client -> NotificationsApi(base, client).getNotifications().count { !it.lue } }
}

/** GET /auth/me, `null` sur un échec : rien ne s'en bloque, le serveur tranche de toute façon. */
suspend fun ServiceCompte.moiOuRien(): UserRead? = try {
    moi()
} catch (_: ErreurService) {
    null
}

/**
 * Une ouverture de la résidence : chacune en ouvre une neuve (`id`, #407) — le parcours d'une
 * ouverture précédente du même hôte, gardé par l'activité, ne resservirait ni ses droits ni sa
 * porte. `compte` : lu AVANT d'ouvrir, à une connexion par le mot de passe (#391) ; `null`
 * sinon, et la résidence le lit.
 */
data class OuvertureResidence(val compte: UserRead?, val id: String = UUID.randomUUID().toString())

/** Ce que montre la barre d'une résidence ouverte. */
data class EtatResidence(
    /** L'identifiant de la page ouverte, ou [PLUS]. */
    val onglet: String,
    /** Les droits du compte ; avant la lecture du profil, aucun outil réservé. */
    val droits: DroitsOnglet = DroitsOnglet(),
    /** Ce que le compte a répondu à la mesure d'audience ; `null` tant que ce n'est pas lu. */
    val reponseMesure: ReponseMesure? = null,
    /**
     * La question doit-elle se poser à cette ouverture (coprofirst#4255) ? Jugé au premier compte lu frais, comme le site à
     * son ouverture : une relecture en cours d'usage, ou la réponse, peut la retirer, jamais la faire surgir. `null` tant que rien n'est lu.
     */
    val questionServie: Boolean? = null,
    /** Elle revient à qui avait répondu, parce que ce que « Non » veut dire a changé (#769) : la fenêtre le dit. */
    val questionReposee: Boolean = false,
    /** La question fermée ou remise, à cette ouverture ; rien n'en est gardé sur l'appareil. */
    val questionFermee: Boolean = false,
    /** L'identifiant du compte ici (`id` de GET /auth/me) : « votre compte » d'une fiche (#538) ; `null` tant qu'il n'est pas lu. */
    val idDuCompte: Int? = null,
    /** Le compte lu l'a été en consultation hors ligne : la question attend une lecture fraîche, sa réponse a pu être donnée ailleurs (#757). */
    val compteGarde: Boolean = false,
    /** Le statut et les rôles du compte ici (GET /auth/me), pour « Vous êtes ici » (#180) ; `null` tant qu'ils ne sont pas lus. */
    val roles: RolesConnus? = null,
    /** La saisie d'une affaire du compte (`saisie_affaire_effective`, #178) ; `null` tant qu'elle n'est pas lue. */
    val saisieAffaire: String? = null,
    /** Le logement du compte (`libelle_logement`, #181), en tête du fil ; `null` sans lot servi. */
    val logement: String? = null,
    /**
     * Le mot de passe est temporaire (`mot_de_passe_a_changer` de GET /auth/me, #371) : la
     * résidence n'ouvre que « Choisir votre mot de passe » et la déconnexion. Faux tant que le
     * compte n'est pas lu — le serveur refuse de toute façon le reste (403).
     */
    val motDePasseAChanger: Boolean = false,
    /**
     * L'administrateur inscrit après coprofirst v4.17.0 doit enregistrer sa passkey
     * (`passkey_a_enregistrer` de GET /auth/me, greffé, #638) : la résidence n'ouvre que sa porte —
     * l'enregistrement se fait sur le site — et la déconnexion. Faux tant que le compte n'est pas
     * lu, et sur une installation qui ne le sert pas : le serveur refuse de toute façon le reste.
     */
    val passkeyAEnregistrer: Boolean = false,
    /**
     * Le mot de passe vient d'être réinitialisé, et des passkeys ou des comptes Google et Apple ouvrent encore le compte
     * (`moyens_a_revoir`, #758) : ce qu'il garde se demande à la connexion, jamais à la reprise d'une session gardée, comme
     * le site. Il ne ferme rien : « Plus tard » laisse entrer, et la question revient à la connexion suivante.
     */
    val moyensARevoir: Boolean = false,
    /**
     * La langue choisie par le compte (`langue` de GET /auth/me, #470) : `fr`, `en`, ou `null`
     * pour suivre l'appareil. Elle n'a de sens que lue ([langueLue]) — la racine l'applique.
     */
    val langueDuCompte: String? = null,
    val langueLue: Boolean = false,
) {
    /** Le compte refuse-t-il la mesure d'audience ? `null` tant qu'il n'est pas lu. */
    val refusMesure: Boolean? get() = reponseMesure?.refusee

    /** La question de la mesure s'affiche-t-elle à cette ouverture ? */
    val questionAPoser: Boolean get() = questionServie == true && !questionFermee && !compteGarde

    companion object {
        const val PLUS = "plus"
    }
}

/**
 * La résidence ouverte : la barre (ses pages, filtrées par les droits du compte), la page
 * choisie — comme `OngletsView` et `Parcours.pagesDeLaBarre` de l'iOS. Le profil lu à la
 * connexion (`lu`, #391) fait l'état dès la première image — la porte d'un mot de passe
 * temporaire, la barre du compte ; sans lui, il se relit à l'ouverture, et un échec laisse la
 * barre sans les outils réservés, sans rien bloquer. Le nombre de non lues de la cloche se
 * relit aussi (`relireNonLues`, dans `compteur`).
 */
class ParcoursResidence(
    val session: SessionOuverte,
    private val compte: ServiceCompte,
    private val compteur: CompteurNonLues = CompteurNonLues.partage,
    lu: UserRead? = null,
) : ViewModel() {
    private val pages get() = session.installation.pages   // relue : la langue peut changer (#474)
    private val _etat = MutableStateFlow(EtatResidence(onglet = pages.firstOrNull()?.id ?: EtatResidence.PLUS))
    val etat: StateFlow<EtatResidence> = _etat.asStateFlow()

    init {
        if (lu != null) {
            appliquer(lu)
            _etat.update { it.copy(moyensARevoir = lu.moyensARevoir == true) }
        } else {
            viewModelScope.launch { relireDroits() }
        }
    }

    /**
     * Relit les droits du compte (GET /auth/me) — à l'ouverture, et depuis un écran après un
     * geste qui les change (un rôle qu'on se retire : `ContexteDeMenu.relireDroits`, #87),
     * comme `rafraichirProfil` de l'iOS. La barre et les onglets suivent aussitôt. Un échec
     * garde les droits d'avant ; le serveur tranche de toute façon. Rend le compte relu, `null`
     * sur un échec : la porte du mot de passe temporaire le dit (#371), un écran qui relit à son
     * ouverture (Mes lots, comme `AccesView` de l'iOS) lit ce compte-là, le sien étant d'avant
     * la relecture (#538) ; les autres appelants l'ignorent.
     */
    suspend fun relireDroits(): UserRead? {
        // Sans profil : les droits d'avant restent (ceux de tous, à l'ouverture).
        val garde = horsLigne
        val moi = compte.moiOuRien() ?: return null
        appliquer(moi, garde || horsLigne)
        return moi
    }

    private var horsLigne = false

    /** La consultation hors ligne commence, ou finit : le compte lu dans les lectures gardées se relit alors au serveur (#757). */
    suspend fun consulter(horsLigne: Boolean) {
        this.horsLigne = horsLigne
        if (horsLigne) _etat.update { it.copy(compteGarde = true) } else if (_etat.value.compteGarde) relireDroits()
    }

    private fun appliquer(moi: UserRead, garde: Boolean = false) {
        val roles = RolesConnus(moi.statut.value, (moi.roles.orEmpty() + moi.role.value).distinct())
        _etat.update {
            it.copy(
                droits = DroitsOnglet.depuis(moi), idDuCompte = moi.id, roles = roles,
                reponseMesure = ReponseMesure.lue(moi, session.installation), compteGarde = garde, questionReposee = moi.telemetrieQuestionReposee == true,
                questionServie = if (garde) it.questionServie else it.questionServie != false && doitSePoser(moi),
                saisieAffaire = moi.saisieAffaireEffective, logement = moi.libelleLogement?.takeIf { l -> l.isNotBlank() },
                motDePasseAChanger = moi.motDePasseAChanger == true,
                passkeyAEnregistrer = moi.passkeyAEnregistrer == true,
                // Répondu ici ou ailleurs, la question tombe ; une relecture ne la pose pas.
                moyensARevoir = it.moyensARevoir && moi.moyensARevoir == true,
                langueDuCompte = moi.langue?.takeIf { l -> l.isNotBlank() }, langueLue = true,
            )
        }
    }

    /**
     * La réponse à la question de la mesure d'audience (#757) ; `anonyme` : le texte affiché annonçait le comptage sans le nom (#769). Elle se note dès que le serveur l'a prise, sans attendre la
     * relecture du compte, qui peut manquer : un « Non » vaut aussitôt. Partie, elle va au bout même si l'écran se quitte :
     * le serveur tiendrait sinon un « Non » que l'app ignore.
     */
    suspend fun repondreMesure(accepte: Boolean, anonyme: Boolean, mesure: MesureAudience?) {
        val enregistrer = suspend {
            compte.repondreMesure(accepte, anonyme)
            _etat.update { it.copy(reponseMesure = ReponseMesure.de(accepte, anonyme), questionServie = false) }
        }
        withContext(NonCancellable) { if (mesure != null) mesure.repondre(enregistrer) else enregistrer() }
        relireDroits()
    }

    /** Le serveur le dit depuis la 4.63.0 ; avant, la question se pose tant que le compte n'y a pas répondu (#757). */
    private fun doitSePoser(moi: UserRead): Boolean =
        moi.telemetrieQuestionReposee == true || moi.telemetrieADemander == true && (!serveurRetientLaQuestion || moi.telemetrieQuestionAPoser == true)

    private val serveurRetientLaQuestion get() = session.installation.sert(VersionContrat.QUESTION_MESURE)

    /**
     * La personne ferme la fenêtre sans répondre : le serveur ne repose plus la question (coprofirst#4255), et rien n'est
     * accepté. Un échec ne se dit pas : elle reviendrait simplement une autre fois. Avant la 4.63.0, elle revient à
     * l'ouverture suivante.
     */
    fun fermerLaQuestion() = quitterLaQuestion { compte.fermerLaQuestion() }

    /** « Plus tard » (#769) : elle revient à la connexion suivante, et rien ne change d'ici là. */
    fun reporterLaQuestion() = quitterLaQuestion { compte.reporterLaQuestion() }

    private fun quitterLaQuestion(dire: suspend () -> Unit) {
        remettreLaQuestion()
        if (!serveurRetientLaQuestion) return
        viewModelScope.launch {
            try {
                withContext(NonCancellable) { dire() }
            } catch (_: ErreurService) {
                // Tu, voir plus haut.
            }
        }
    }

    /** Un écran demandé par un lien ou une notification passe devant : personne n'a fermé la question, elle attend l'ouverture suivante. */
    fun remettreLaQuestion() = _etat.update { it.copy(questionFermee = true) }

    suspend fun moyensDEntree(): List<MoyenDEntree> = compte.moyensDEntree()

    /** Ce que la personne garde et retire (#758). Partie, la réponse va au bout même si l'écran se quitte. */
    suspend fun repondreAuxMoyens(motDePasse: String, reponses: Map<MoyenDEntree, Boolean>) =
        withContext(NonCancellable) { appliquer(compte.repondreAuxMoyens(motDePasse, reponses)) }

    /** « Plus tard » : la question des moyens d'entrer attend la connexion suivante. */
    fun remettreLesMoyens() = _etat.update { it.copy(moyensARevoir = false) }

    /** Les pages de la barre, pour ces droits : les 4 premières, puis « Plus » pour les autres. */
    fun pagesOuvertes(droits: DroitsOnglet): List<PageDeNavigation> = PagesOuvertes.filtrer(pages, droits)

    fun choisir(onglet: String) = _etat.update { it.copy(onglet = onglet) }

    /** Relit le nombre de non lues de la cloche (l'ouverture de la résidence). */
    suspend fun relireNonLues() = compteur.relire(session.installation.url) { compte.nonLues() }

    companion object {
        /** Le nombre de pages dans la barre ; les suivantes vont dans « Plus » (l'iOS en montre 4). */
        const val VISIBLES = 4
    }
}
