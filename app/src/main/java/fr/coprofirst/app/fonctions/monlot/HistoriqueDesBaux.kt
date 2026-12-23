// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.BailSupprimeOut
import fr.coprofirst.api.modeles.GesteBailOut
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant

/**
 * Un geste fait sur un bail (`GesteBailOut`) : la phrase et ses précisions arrivent composées, dans la langue du lecteur ;
 * sans auteur, personne ne l'a fait à la main (la fin du bail rend un badge).
 */
data class GesteFait(val texte: String, val precisions: List<String>, val auteur: String?, val le: Instant)

/** Un bail qui n'existe plus, et ce qui s'y est fait (`BailSupprimeOut`). */
data class BailSupprime(val id: Int, val lot: String, val supprimeLe: Instant, val historique: List<GesteFait>)

/** Qui lit : ses deux routes (`gestesBail` de `bail.ts`). Le serveur tait au locataire les notes de son bailleur. */
enum class LecteurDeBaux(
    val historique: BailleurApi.(Int) -> List<GesteBailOut>,
    val supprimes: BailleurApi.() -> List<BailSupprimeOut>,
) {
    Bailleur({ getBailleurBauxBailIdHistorique(it) }, { getBailleurBauxSupprimes() }),
    Conseil({ getBailleurArrivantsBailIdHistorique(it) }, { getBailleurBauxSupprimesDuConseil() }),
    Locataire({ getBailleurMesLocationsBailIdHistorique(it) }, { getBailleurMesLocationsSupprimees() }),
}

/** L'historique des baux qu'un lecteur voit (contrat 4.5.0, coprofirst#3974, #676), par le client généré. */
class HistoriqueDesBaux internal constructor(private val session: SessionOuverte, private val lecteur: LecteurDeBaux) {
    /** GET …/{id}/historique, dans l'ordre servi. */
    suspend fun duBail(bail: Int): List<GesteFait> =
        session.appeler { b, c -> lecteur.historique(BailleurApi(b, c), bail).map { it.lu() } }

    /** Les baux supprimés, chacun avec son historique entier : ils n'ont plus de carte où le lire. */
    suspend fun supprimes(): List<BailSupprime> =
        session.appeler { b, c -> lecteur.supprimes(BailleurApi(b, c)).map { it.lu() } }
}

/** `null` : une installation plus ancienne, dont aucune de ces routes n'est appelée. */
fun SessionOuverte.historiqueDesBaux(lecteur: LecteurDeBaux): HistoriqueDesBaux? =
    if (installation.sert(VersionContrat.HISTORIQUE_DU_BAIL)) HistoriqueDesBaux(this, lecteur) else null

private fun GesteBailOut.lu() = GesteFait(texte, precisions.orEmpty(), auteur, le.toInstant())

private fun BailSupprimeOut.lu() = BailSupprime(bailId, lotNom, supprimeLe.toInstant(), historique.map { it.lu() })
