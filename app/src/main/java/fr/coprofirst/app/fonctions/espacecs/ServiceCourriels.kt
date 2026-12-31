// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.JournalCourriels
import fr.coprofirst.api.routes.CourrielsAffairesApi
import fr.coprofirst.app.commun.LibelleTeinte
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.session.SessionOuverte
import java.time.Instant

/**
 * Ce que l'onglet « Courriels affaires » demande, comme l'iOS (`ServiceCourrielsCS`) : le
 * journal de la relève des messages reçus à l'adresse des affaires. Jamais le texte d'un
 * message ; l'expéditeur n'est lu en entier que par l'administrateur — le serveur ne
 * l'envoie pas au conseil.
 */
interface ServiceCourriels {
    /** GET /courriels-affaires : les derniers messages, ou ceux que la demande retient. */
    suspend fun journal(demande: DemandeCourriels = DemandeCourriels()): JournalDeReleve
}

/** Ce qu'on cherche au journal (contrat 4.55.0, #833) : vide, rien ne part au serveur. */
data class DemandeCourriels(val mots: String = "", val verdict: VerdictCherche? = null) {
    val cherche: Boolean get() = mots.isNotEmpty() || verdict != null
}

/** Les verdicts que le contrat sait filtrer, dans son ordre : ce qui attend un geste d'abord. */
typealias VerdictCherche = CourrielsAffairesApi.VerdictGetCourrielsAffaires

/** Ceux que le filtre propose : tous, sauf la valeur de repli du client généré, qui ne s'envoie jamais. */
internal val VERDICTS_CHERCHES = VerdictCherche.entries - VerdictCherche.UNKNOWN_DEFAULT_OPEN_API

class ServiceCourrielsApi(private val session: SessionOuverte) : ServiceCourriels {
    override suspend fun journal(demande: DemandeCourriels) = session.appeler { b, c ->
        CourrielsAffairesApi(b, c).getCourrielsAffaires(q = demande.mots.ifEmpty { null }, verdict = demande.verdict).lu()
    }
}

/**
 * Le journal, du plus récent au plus ancien. `limite` n'est pas la longueur de la liste : un message encore à classer y reste au-delà
 * (contrat 4.55.0) ; une recherche en rend au plus autant.
 */
data class JournalDeReleve(val limite: Int, val messages: List<CourrielReleve>)

data class CourrielReleve(
    val id: Int,
    val releveLe: Instant?,
    val envoyeLe: Instant?,
    val expediteur: String,
    val objet: String,
    /** `accepte`, `relance`, `refuse`, `ignore` ou `a_classer` (`TablesEspaceCS.verdicts`). */
    val decision: String,
    val motif: String,
    val ticketId: Int? = null,
    /** Le numéro de l'affaire (`TK-E00066`), quand le message en a rejoint une. */
    val affaire: String? = null,
    /** Le statut d'un message « à classer » : `a_classer`, ou ce que le conseil en a fait (`TablesEspaceCS.classements`). */
    val classement: String? = null,
) {
    /** Une fois classé, un message dit son issue, comme sur le site ; il se filtre avec elle. */
    val verdict: LibelleTeinte
        get() = (if (classement == null || classement == A_CLASSER) TablesEspaceCS.verdicts[decision] else TablesEspaceCS.classements[classement])
            ?: LibelleTeinte.brut(ReplisServis.ETAT)

    private companion object {
        const val A_CLASSER = "a_classer"
    }
}

internal fun JournalCourriels.lu() = JournalDeReleve(
    limite,
    messages.map {
        CourrielReleve(
            it.id, it.releveLe.toInstant(), it.envoyeLe?.toInstant(), it.expediteur, it.objet, it.decision, it.motif,
            it.ticketId, it.affaire, it.aClasser?.statut,
        )
    },
)
