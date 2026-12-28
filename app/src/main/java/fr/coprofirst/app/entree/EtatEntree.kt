// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.OuvertureResidence
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.LectureDisponible
import fr.coprofirst.app.session.OrigineAdresse
import fr.coprofirst.app.session.PreuveHote
import fr.coprofirst.app.session.ProtectionSession
import java.time.Instant

/**
 * Les écrans de l'entrée, dans leur ordre — ceux de l'app iOS (le sens du passage en
 * dépend). `Retour` : la dernière résidence, dont la session est gardée sous la biométrie
 * (`RetourView`) — une racine, comme l'accueil.
 */
enum class EcranEntree { Accueil, Retour, EnSavoirPlus, Demo, Connexion, Espace }

/** Ce qu'a rendu « Activer » sur la feuille de la session gardée. */
sealed interface IssueGarde {
    data class Gardee(val protection: ProtectionSession) : IssueGarde

    /** L'appareil n'a pas pu garder la session : le mot de passe, la prochaine fois. */
    data object Echec : IssueGarde
}

/** Ce que montrent les écrans de l'entrée. */
data class EtatEntree(
    val ecran: EcranEntree = EcranEntree.Accueil,
    /** Les écrans sous celui-ci, que le retour retrouve (la pile de navigation de l'iOS). */
    val pile: List<EcranEntree> = emptyList(),
    /** Le rôle de la démo choisi (« Conseil syndical ») : où lire son mot de passe public. */
    val aideDemo: String? = null,
    /** L'adresse saisie dans « Votre résidence ». */
    val saisie: String = "",
    /** La reconnaissance court. */
    val enCours: Boolean = false,
    /** La résidence reconnue à cette adresse — `null` tant qu'aucune ne l'est. */
    val reconnue: Installation? = null,
    /** Pourquoi la dernière reconnaissance n'a pas abouti. */
    val erreur: ErreurService? = null,
    val email: String = "",
    val motDePasse: String = "",
    val voirMotDePasse: Boolean = false,
    /** La connexion court. */
    val connexionEnCours: Boolean = false,
    /** Pourquoi la dernière connexion n'a pas abouti. */
    val erreurConnexion: ErreurService? = null,
    /** La confirmation de l'hôte, ouverte avant un premier mot de passe ou sa page (#698) — `null` sinon. */
    val confirmation: ConfirmationHote? = null,
    /** La résidence où une session est ouverte. */
    val ouverte: Installation? = null,
    /** Son ouverture : une résidence neuve à chacune (#407), et le compte lu avant si c'est par le mot de passe (#391). */
    val ouverture: OuvertureResidence? = null,
    /** L'utilisateur a choisi le mot de passe : la connexion ne redemande pas la biométrie. */
    val parMotDePasse: Boolean = false,
    /** La reprise d'une session gardée court (biométrie, puis POST /auth/refresh). */
    val repriseEnCours: Boolean = false,
    /** Pourquoi la dernière reprise n'a pas abouti (réseau…) ; la session reste gardée. */
    val erreurReprise: ErreurService? = null,
    /** La feuille « Garder la session ? », proposée une fois après la première connexion. */
    val proposerGarde: Boolean = false,
    /** Ce qu'a rendu « Activer » ; `null` : la question. */
    val issueGarde: IssueGarde? = null,
    val activationEnCours: Boolean = false,
    /**
     * La résidence est ouverte SANS réseau, sur sa dernière lecture gardée, à jour à cette
     * heure (#28) : on consulte, on n'agit pas. `null` : en ligne.
     */
    val consultation: Instant? = null,
    /** Sans réseau, la lecture gardée était trop ancienne : elle vient d'être effacée. */
    val lecturePerimee: Boolean = false,
    /** L'adresse lue dans un QR ou venue d'un lien, et d'où : elle se confirme TOUJOURS. */
    val venue: AdresseVenue? = null,
    /** L'écran qu'un lien d'application vise, en attente que sa résidence soit ouverte (#147). */
    val lien: LienEnAttente? = null,
    /** Une sortie dont le serveur n'a pas été joint (#177), dite sur la connexion jusqu'à la suivante. */
    val avisSortie: AvisSortie? = null,
    /** La page à ouvrir dans le navigateur (#698) ; l'écran l'ouvre, puis la rend (`pageOuverte`). */
    val pageAOuvrir: PageNavigateur? = null,
) {
    /**
     * La résidence s'ouvre — connexion, reprise, consultation hors ligne : chaque fois une
     * résidence neuve (#407), partie du compte s'il est déjà lu (#391), sinon elle le lit.
     */
    fun ouvrir(installation: Installation, ouverture: OuvertureResidence = OuvertureResidence(compte = null)): EtatEntree =
        copy(ouverte = installation, ouverture = ouverture, ecran = EcranEntree.Espace)

    /** Vers cet écran, celui-ci gardé pour le retour. */
    fun vers(suivant: EcranEntree): EtatEntree = copy(ecran = suivant, pile = pile + ecran)

    /**
     * La connexion, adresse et courriel pré-remplis. `empiler` : le retour ramène à l'écran
     * de retour (la session y reste gardée) ; sinon la connexion est la racine.
     */
    fun versLeMotDePasse(installation: Installation, retenu: String?, empiler: Boolean): EtatEntree =
        (if (empiler) vers(EcranEntree.Connexion) else copy(ecran = EcranEntree.Connexion, pile = emptyList())).copy(
            parMotDePasse = true, reconnue = installation, saisie = installation.adresse?.enSaisie ?: saisie, erreurReprise = null,
            email = retenu ?: email,
        )

    /** Vers la connexion d'une autre résidence (un lien, une notification) : l'ouverte est quittée sans être fermée. */
    fun versUneAutreResidence(enAttente: LienEnAttente?): EtatEntree = copy(
        ecran = EcranEntree.Connexion, pile = emptyList(), aideDemo = null,
        ouverte = null, ouverture = null, confirmation = null, venue = null,
        motDePasse = "", connexionEnCours = false, erreurConnexion = null, lien = enAttente,
    )

    /**
     * Revenu du navigateur (#698) : la connexion de la résidence demandée, quel que soit l'écran que le système
     * a rendu — l'app a pu être arrêtée pendant ce temps.
     */
    fun auRetourDuNavigateur(installation: Installation): EtatEntree = versUneAutreResidence(lien).copy(
        reconnue = installation, saisie = installation.adresse?.enSaisie ?: saisie, erreur = null, enCours = false, parMotDePasse = true,
    )

    /** Déconnecté de `ouverte` : sa connexion, reconnue et pré-remplie (`email` : son identifiant retenu). */
    fun deconnectee(ouverte: Installation, email: String?): EtatEntree = copy(
        ouverte = null, ouverture = null, ecran = EcranEntree.Connexion, parMotDePasse = true, proposerGarde = false, consultation = null,
        issueGarde = null, reconnue = ouverte, saisie = ouverte.adresse?.enSaisie ?: saisie,
        email = email ?: this.email, lien = null, pile = emptyList(),
    )

    /** « Changer de résidence » : la connexion vierge, l'ouverte quittée sans être fermée (#180). */
    fun versUneResidence(): EtatEntree = copy(
        ecran = EcranEntree.Connexion, pile = emptyList(), ouverte = null, ouverture = null, consultation = null, confirmation = null,
        venue = null, proposerGarde = false, issueGarde = null, lien = null, aideDemo = null, reconnue = null,
        saisie = "", email = "", motDePasse = "", parMotDePasse = false, connexionEnCours = false,
        erreurConnexion = null, avisSortie = null,
    )

    /** La résidence quittée sur un refus du serveur : la connexion dit pourquoi. */
    fun sessionQuittee(): EtatEntree = copy(
        ouverte = null, ouverture = null, consultation = null, proposerGarde = false, issueGarde = null,
        erreurConnexion = ErreurService.SessionExpiree,
    )

    /** Une reprise manquée faute de réseau : une lecture gardée ouvre la consultation (#28) ; sans lecture, `null`. */
    fun horsLigne(installation: Installation, lecture: LectureDisponible): EtatEntree? = when (lecture) {
        is LectureDisponible.Gardee -> ouvrir(installation).copy(repriseEnCours = false, consultation = lecture.aJourAu)
        LectureDisponible.Perimee -> copy(repriseEnCours = false, lecturePerimee = true)
        LectureDisponible.Aucune -> null
    }

    /** « Se connecter » répond : une résidence reconnue, un courriel, un mot de passe. */
    val connexionPossible: Boolean
        get() = reconnue != null && email.isNotBlank() && motDePasse.isNotEmpty() && !connexionEnCours

    /**
     * La résidence reconnue sert la connexion par passkey (#638, `Installation.offreLesPasskeys`). Par où
     * elle passe sur CET appareil se lit à part (`VoiePasskey`).
     */
    val passkeyServie: Boolean
        get() = reconnue?.offreLesPasskeys == true
}

/** Ce que la connexion dit d'une sortie sans réponse du serveur (`Parcours.avis` de l'iOS). */
enum class AvisSortie {
    /** « Se déconnecter » : la résidence n'a pas répondu. */
    SessionInjoignable,

    /** « Oublier toutes les résidences » : certaines n'ont pas répondu. */
    ResidencesInjoignables,

    /** « Supprimer définitivement mon compte » : c'est fait (#772). */
    CompteSupprime,
}

/** L'écran de confirmation de l'hôte : l'hôte, puis la preuve qu'il sert. */
data class ConfirmationHote(
    val installation: Installation,
    /** Le geste qui reprend une fois l'hôte confirmé. */
    val suite: SuiteConfirmation = SuiteConfirmation.MotDePasse,
    /** `null` tant que la vérification court. */
    val preuve: PreuveHote? = null,
    val secondAccord: Boolean = false,
) {
    /** « Me connecter à cette adresse » répond : preuve lue, et reconnue ou second accord. */
    val confirmable: Boolean get() = preuve != null && (preuve.reconnue || secondAccord)
}

/** Une adresse que l'utilisateur n'a pas écrite (QR, lien) et son origine, pour la garde de l'hôte. */
data class AdresseVenue(val adresse: AdresseInstallation, val origine: OrigineAdresse)

/**
 * L'écran qu'un lien vise dans SA résidence (`Parcours.porte.enAttente` de l'iOS) : il ne se
 * pose que dans la résidence à cette adresse — celui d'une autre résidence tombe.
 */
data class LienEnAttente(val adresse: AdresseInstallation, val destination: Destination)
