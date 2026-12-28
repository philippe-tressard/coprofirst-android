// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import fr.coprofirst.api.modeles.ChoixRaison
import fr.coprofirst.api.modeles.DemandeSuppressionRead
import fr.coprofirst.api.modeles.EtatDemandeSuppression
import fr.coprofirst.api.modeles.MeUpdate
import fr.coprofirst.api.modeles.RaisonSuppression
import fr.coprofirst.api.modeles.StatutDemandeSuppression
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.commun.ConstantesDuServeur
import fr.coprofirst.app.commun.texte.nulSiVide
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.Instant

/**
 * Ce qu'on corrige de son identité (PATCH /auth/me), comme l'iOS (`SaisieIdentite`).
 * Changer d'adresse demande le mot de passe actuel ; la nouvelle ne vaut qu'une fois confirmée.
 */
data class SaisieIdentite(
    val prenom: String = "",
    val nom: String = "",
    val email: String = "",
    val telephone: String = "",
    val societe: String = "",
    val fonction: String = "",
    val motDePasseActuel: String = "",
) {
    /** L'adresse change-t-elle ? Comparée sans casse ni espaces autour, comme le site. */
    fun changeAdresse(ancienne: String): Boolean = email.trim().lowercase() != ancienne.trim().lowercase()

    /** Prénom, nom et adresse sont obligatoires ; une nouvelle adresse demande le mot de passe. */
    fun complete(ancienne: String): Boolean =
        listOf(prenom, nom, email).all { it.isNotBlank() } && (!changeAdresse(ancienne) || motDePasseActuel.isNotEmpty())

    /** Le corps envoyé : l'adresse et le mot de passe seulement si l'adresse change. */
    fun versMeUpdate(ancienne: String): MeUpdate {
        val nouvelle = changeAdresse(ancienne)
        return MeUpdate(
            prenom = prenom.trim(),
            nom = nom.trim(),
            email = if (nouvelle) email.trim() else null,
            motDePasseActuel = if (nouvelle) motDePasseActuel else null,
            telephone = telephone.nulSiVide(),
            societe = societe.nulSiVide(),
            fonction = fonction.nulSiVide(),
        )
    }

    companion object {
        fun depuis(moi: UserRead) = SaisieIdentite(
            prenom = moi.prenom, nom = moi.nom, email = moi.email,
            telephone = moi.telephone.orEmpty(), societe = moi.societe.orEmpty(), fonction = moi.fonction.orEmpty(),
        )
    }
}

/** Ce qui manque encore pour changer de mot de passe, dans l'ordre du site ; `null` : prêt. */
enum class AttenteMotDePasse { Actuel, Nouveau, Confirmation }

/**
 * Comme l'iOS (`MotDePasseView.attente`) : le mot de passe actuel, puis un nouveau d'au moins
 * la longueur du SERVEUR (`ConstantesDuServeur.LONGUEUR_MIN_MOT_DE_PASSE`, générée, #47),
 * comptée comme lui en caractères (points de code), puis la même confirmation.
 */
fun attenteMotDePasse(actuel: String, nouveau: String, confirmation: String): AttenteMotDePasse? = when {
    actuel.isEmpty() -> AttenteMotDePasse.Actuel
    nouveau.codePointCount(0, nouveau.length) < ConstantesDuServeur.LONGUEUR_MIN_MOT_DE_PASSE -> AttenteMotDePasse.Nouveau
    nouveau != confirmation -> AttenteMotDePasse.Confirmation
    else -> null
}

/**
 * Ma demande de suppression ouverte (`DemandeSuppressionRead`, coprofirst#2699). `inconnue` : un
 * statut que l'app ne connaît pas (#424), ni ouvert ni clos — il se dit « à voir sur le site »,
 * sans geste offert, jamais comme aucune demande, qui rouvrirait le formulaire (#446).
 */
data class DemandeSuppressionCompte(val creeLe: Instant, val delaiJours: Int?, val inconnue: Boolean = false)

/**
 * GET /auth/demande-suppression, comme l'iOS (`EtatSuppressionCompte`) : ma demande
 * OUVERTE (une demande traitée ou retirée n'en est plus une), le délai annoncé et ce qui
 * sera effacé — SERVIS : l'app ne les écrit nulle part. `immediat` (#772) : l'installation efface
 * aussitôt, à qui l'annonce ; tout l'écran en dépend — ses textes, les raisons proposées, ce qui part.
 */
data class EtatSuppressionCompte(
    val demande: DemandeSuppressionCompte?,
    val delaiJours: Int?,
    val consequences: List<String>,
    val immediat: Boolean = false,
    /** Les raisons servies, dans la langue de l'interface ; un code que l'app ne connaît pas (#424) ne se renverrait pas. */
    val raisons: List<ChoixRaison> = emptyList(),
) {
    companion object {
        fun depuis(lu: EtatDemandeSuppression, immediat: Boolean = false) = EtatSuppressionCompte(
            demande = lu.demande?.takeIf { it.statut == StatutDemandeSuppression.OUVERTE || it.statut == StatutDemandeSuppression.UNKNOWN_DEFAULT_OPEN_API }
                ?.let(::demande),
            delaiJours = lu.delaiAnnonceJours,
            consequences = lu.consequences,
            immediat = immediat,
            raisons = lu.raisons.orEmpty().filter { it.code != RaisonSuppression.UNKNOWN_DEFAULT_OPEN_API },
        )

        private fun demande(lu: DemandeSuppressionRead) =
            DemandeSuppressionCompte(lu.creeLe.toInstant(), lu.delaiAnnonceJours, lu.statut == StatutDemandeSuppression.UNKNOWN_DEFAULT_OPEN_API)
    }
}

/** Ce qui part à la suppression ; `raison` et `motif` sont facultatifs, `immediat` : le texte lu disait « sans retour arrière ». */
data class SaisieSuppression(val motDePasse: String, val motif: String, val raison: RaisonSuppression?, val immediat: Boolean)

/** Ce que le serveur en a fait. */
enum class IssueSuppression {
    /** Le compte n'existe plus : la session se ferme. */
    Efface,

    /** La démonstration accepte le geste et garde ses comptes. */
    Conserve,

    /** L'administration traitera la demande. */
    Demandee;

    companion object {
        fun de(lu: DemandeSuppressionRead): IssueSuppression = when {
            lu.compteEfface == true -> Efface
            lu.statut == StatutDemandeSuppression.TRAITEE -> Conserve
            else -> Demandee
        }
    }
}

/**
 * Les préférences de notification lues dans le JSON du compte (`preferences_notifications`),
 * comme l'iOS (`LecturePreferences`) : pour chaque clé que le serveur connaît
 * (`ConstantesDuServeur.defautsPreferences`), la valeur réglée, sinon le défaut du SERVEUR —
 * et la liste des clés jamais réglées (« réglage par défaut »). Un JSON illisible vaut `{}`.
 */
data class LecturePreferences(val valeurs: Map<String, Boolean>, val heritees: Set<String>) {
    fun avec(cle: String, valeur: Boolean) = copy(valeurs = valeurs + (cle to valeur))

    /** Le JSON enregistré : toutes les clés, réglées désormais, dans l'ordre alphabétique — une case tue y garde sa valeur. */
    val json: String get() = JsonObject(valeurs.toSortedMap().mapValues { JsonPrimitive(it.value) }).toString()

    companion object {
        /** La case e-mail « Des autres bâtiments », la seule que l'écran puisse taire (#733). */
        const val AUTRES_PAR_COURRIEL = "autres_batiments_mail"

        fun depuis(json: String?): LecturePreferences {
            val lues = runCatching { Json.parseToJsonElement(json.orEmpty()) as? JsonObject }.getOrNull().orEmpty()
            val reglees = ConstantesDuServeur.defautsPreferences.keys.mapNotNull { cle ->
                (lues[cle] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull?.let { cle to it }
            }.toMap()
            return LecturePreferences(
                valeurs = ConstantesDuServeur.defautsPreferences + reglees,
                heritees = ConstantesDuServeur.defautsPreferences.keys - reglees.keys,
            )
        }
    }
}
