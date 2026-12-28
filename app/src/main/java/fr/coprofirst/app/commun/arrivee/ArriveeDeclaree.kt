// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import fr.coprofirst.api.modeles.NatureBien
import fr.coprofirst.api.modeles.StatutUtilisateur
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.nulSiVide
import java.time.LocalDate

/**
 * L'arrivée ou l'achat qu'une personne déclare (coprofirst#4130, #737), tel que le serveur le rend — à elle, ou au
 * conseil, qui y lit en plus les lots suggérés, ceux de la société et la `version`. Une réponse absente reste
 * « non précisé » : jamais une réponse supposée.
 */
data class ArriveeDeclaree(
    /** Faux : rien n'a été répondu. */
    val renseignee: Boolean = false,
    /** Le conseil a tout traité : il ne reste que les « oui » et les « non ». */
    val traitee: Boolean = false,
    val emmenage: Boolean? = null,
    val achat: Boolean? = null,
    /** La date de l'achat, ou le début du bail. */
    val date: LocalDate? = null,
    val ancien: String? = null,
    /** Un lot est déjà rattaché : l'ancien copropriétaire ne se demande plus. */
    val ancienInutile: Boolean = false,
    val aPlusieurs: Boolean? = null,
    val interphone: String? = null,
    /** La démarche d'arrivée est envoyée : le nom de l'interphone est dans son dossier. */
    val interphoneInutile: Boolean = false,
    val societe: String? = null,
    val biens: List<BienDeclare> = emptyList(),
    /** Les lots que le fichier du syndic met au nom de la société, proposés au conseil seul. */
    val lotsDeSociete: List<LotPropose> = emptyList(),
    /** Ce que le conseil renvoie pour compléter : le serveur refuse si la personne a répondu depuis. */
    val version: String = "",
)

/** Un logement, une cave, un parking déclarés ; `lots` : ceux que son numéro désigne, au conseil seul. */
data class BienDeclare(
    val id: Int,
    /** Le code servi : une nature née après cette version se dit par son repli, jamais par son code. */
    val nature: String,
    val numero: String? = null,
    val traite: Boolean = false,
    val lots: List<LotSuggere> = emptyList(),
) {
    /** « Cave 12 ». */
    fun nom(texte: (Int) -> String): String = listOfNotNull(NatureBien.decode(nature).nom(texte), numero?.nulSiVide()).joinToString(" ")
}

data class LotSuggere(val id: Int, val nom: String)

/** Une ligne du fichier des lots, au nom de la société déclarée ou au seul nom de famille : proposée, jamais appliquée. */
data class LotPropose(val ligne: Int, val nomDuLot: String, val nomDuFichier: String)

/** Les natures qu'on peut déclarer, dans l'ordre du site. */
internal val NATURES = listOf(NatureBien.LOGEMENT, NatureBien.CAVE, NatureBien.PARKING)

internal fun NatureBien?.nom(texte: (Int) -> String): String = when (this) {
    NatureBien.LOGEMENT -> texte(R.string.arrivee_logement)
    NatureBien.CAVE -> texte(R.string.arrivee_cave)
    NatureBien.PARKING -> texte(R.string.arrivee_parking)
    NatureBien.UNKNOWN_DEFAULT_OPEN_API, null -> ReplisServis.TYPE
}

/**
 * Ce qu'on demande à ce profil (`questionsDe` du site). Emménager et acheter sont deux questions : un bailleur achète
 * sans emménager. Syndic, mandataire, aidant et statut inconnu : rien.
 */
data class QuestionsDArrivee(val emmenage: Boolean, val achat: Boolean) {
    val aucune: Boolean get() = !emmenage && !achat

    /** Qui emménage sans pouvoir acheter : un bail, et non une vente. */
    val bail: Boolean get() = emmenage && !achat

    /** La date et les biens se demandent à qui achète, et au locataire qui emménage. */
    fun concerneUnBien(emmenage: Boolean?, achat: Boolean?): Boolean = if (this.achat) achat == true else this.emmenage && emmenage == true

    val libelleDate: Int get() = if (achat) R.string.arrivee_date_achat else R.string.arrivee_debut_bail

    companion object {
        /** `statut` : le code servi. */
        fun de(statut: String): QuestionsDArrivee = when (StatutUtilisateur.decode(statut)) {
            StatutUtilisateur.LOCATAIRE -> QuestionsDArrivee(emmenage = true, achat = false)
            StatutUtilisateur.COPROPRIÉTAIRE_RÉSIDENT -> QuestionsDArrivee(emmenage = true, achat = true)
            StatutUtilisateur.COPROPRIÉTAIRE_BAILLEUR -> QuestionsDArrivee(emmenage = false, achat = true)
            else -> QuestionsDArrivee(emmenage = false, achat = false)
        }
    }
}

/** Une réponse relue : son libellé, puis sa valeur. */
data class LigneDArrivee(val libelle: Int, val valeur: String)

/**
 * Les réponses, une ligne chacune, dans l'ordre du site (`lignesDeLArrivee`). `pourLeConseil` : il lit aussi
 * « non précisé », et la société — que la personne règle avec ses informations personnelles. Une déclaration traitée
 * ne garde que ses « oui » et ses « non ».
 */
fun ArriveeDeclaree.lignes(questions: QuestionsDArrivee, pourLeConseil: Boolean, texte: (Int) -> String): List<LigneDArrivee> {
    val ouiNon = { v: Boolean? -> v?.let { texte(if (it) R.string.avis_oui else R.string.avis_non) } }
    val bien = !traitee && questions.concerneUnBien(emmenage, achat)
    val achete = !traitee && achat == true
    val lues: List<Triple<Boolean, Int, String?>> = listOf(
        Triple(questions.emmenage, R.string.arrivee_emmenagement_recent, ouiNon(emmenage)),
        Triple(questions.achat, R.string.arrivee_achat_recent, ouiNon(achat)),
        Triple(bien, questions.libelleDate, date?.let { FormatsDuSite.date(it.toString()) }),
        Triple(achete && !ancienInutile, R.string.arrivee_ancien, ancien),
        Triple(achete, R.string.arrivee_achat_a_plusieurs, ouiNon(aPlusieurs)),
        Triple(bien, R.string.arrivee_biens, biens.joinToString(", ") { it.nom(texte) }),
        Triple(questions.achat && pourLeConseil, R.string.arrivee_societe_proprietaire, societe),
        Triple(emmenage == true && interphone?.nulSiVide() != null, R.string.arrivee_nom_interphone, interphone),
    )
    return lues.filter { it.first }.mapNotNull { (_, libelle, valeur) ->
        (valeur?.nulSiVide() ?: texte(R.string.arrivee_non_precise).takeIf { pourLeConseil })?.let { LigneDArrivee(libelle, it) }
    }
}
