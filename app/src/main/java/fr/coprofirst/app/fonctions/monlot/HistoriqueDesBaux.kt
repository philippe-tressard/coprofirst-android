// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.BailSupprimeOut
import fr.coprofirst.api.modeles.CommentaireBail
import fr.coprofirst.api.modeles.GesteBailOut
import fr.coprofirst.api.modeles.LotSansBailOut
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant

/**
 * Un geste fait sur un bail (`GesteBailOut`) : la phrase et ses précisions arrivent composées, dans la langue du lecteur ;
 * sans auteur, personne ne l'a fait à la main (la fin du bail rend un badge). `commentaire` : les mots de son auteur, en texte brut (#716).
 */
data class GesteFait(val texte: String, val precisions: List<String>, val auteur: String?, val le: Instant, val commentaire: String? = null)

/** Un historique qui n'a plus de carte où se lire (`HistoriqueRange` du site) : l'objet, puis ce qui s'y est fait. */
sealed interface HistoriqueRange {
    val lot: String
    val historique: List<GesteFait>
}

/** Un bail qui n'existe plus, et ce qui s'y est fait (`BailSupprimeOut`). */
data class BailSupprime(val id: Int, override val lot: String, val supprimeLe: Instant, override val historique: List<GesteFait>) : HistoriqueRange

/** Un lot loué sans bail, rendu ou retiré (`LotSansBailOut`, coprofirst#4055) ; `locataire` : tu quand c'est lui qui lit. */
data class LotRendu(override val lot: String, val locataire: String?, override val historique: List<GesteFait>) : HistoriqueRange

/** Qui lit : ses routes (`gestesBail` de `bail.ts`). Le serveur tait au locataire les notes de son bailleur. */
enum class LecteurDeBaux(
    val historique: BailleurApi.(Int) -> List<GesteBailOut>,
    val supprimes: BailleurApi.() -> List<BailSupprimeOut>,
    val rendus: BailleurApi.() -> List<LotSansBailOut>,
    val commenter: BailleurApi.(Int, CommentaireBail) -> Unit,
) {
    Bailleur(
        { getBailleurBauxBailIdHistorique(it) }, { getBailleurBauxSupprimes() },
        { getBailleurLotsRendus() }, { bail, mots -> postBailleurBauxBailIdCommentaires(bail, mots) },
    ),
    Conseil(
        { getBailleurArrivantsBailIdHistorique(it) }, { getBailleurBauxSupprimesDuConseil() },
        { getBailleurLotsRendusDuConseil() }, { bail, mots -> postBailleurArrivantsBailIdCommentaires(bail, mots) },
    ),
    Locataire(
        { getBailleurMesLocationsBailIdHistorique(it) }, { getBailleurMesLocationsSupprimees() },
        { getBailleurMesLotsRendus() }, { bail, mots -> postBailleurMesLocationsBailIdCommentaires(bail, mots) },
    ),
}

/** L'historique des baux qu'un lecteur voit (coprofirst#3974, #676), par le client généré. */
class HistoriqueDesBaux(private val session: SessionOuverte, private val lecteur: LecteurDeBaux) {
    /** GET …/{id}/historique, dans l'ordre servi. */
    suspend fun duBail(bail: Int): List<GesteFait> =
        session.appeler { b, c -> lecteur.historique(BailleurApi(b, c), bail).map { it.lu() } }

    /** Les baux supprimés, chacun avec son historique entier : ils n'ont plus de carte où le lire. */
    suspend fun supprimes(): List<BailSupprime> =
        session.appeler { b, c -> lecteur.supprimes(BailleurApi(b, c)).map { it.lu() } }

    /** Commenter un bail et lire les lots rendus (coprofirst#4055, #716) : une installation plus ancienne ne les sert pas. */
    val sertLesCommentaires: Boolean = session.installation.sert(VersionContrat.LOTS_RENDUS)

    /** Les lots loués sans bail, rendus ou retirés : sans bail, ils n'ont pas de carte où le lire. Aucun quand rien ne les sert. */
    suspend fun lotsRendus(): List<LotRendu> =
        if (sertLesCommentaires) session.appeler { b, c -> lecteur.rendus(BailleurApi(b, c)).map { it.lu() } } else emptyList()

    /** POST …/{id}/commentaires : un mot daté, lu des deux parties et du conseil, qui ne se modifie pas. */
    suspend fun commenter(bail: Int, commentaire: String) =
        session.appeler { b, c -> lecteur.commenter(BailleurApi(b, c), bail, CommentaireBail(commentaire)) }
}

private fun GesteBailOut.lu() = GesteFait(texte, precisions.orEmpty(), auteur, le.toInstant(), commentaire?.nulSiVide())

private fun BailSupprimeOut.lu() = BailSupprime(bailId, lotNom, supprimeLe.toInstant(), historique.map { it.lu() })

private fun LotSansBailOut.lu() = LotRendu(lotNom, locataire?.nulSiVide(), historique.map { it.lu() })
