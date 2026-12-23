// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.AccesDuBailOut
import fr.coprofirst.api.modeles.AccesOut
import fr.coprofirst.api.modeles.RemiseAccesOut
import fr.coprofirst.api.modeles.TransfertAccesIn
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant

/** Une remise ou un retour (`RemiseAccesOut`) ; sans auteur, le retour vient de la fin du bail. */
data class RemiseDeBadge(val code: String, val remis: Boolean, val auteur: String?, val le: Instant)

/**
 * Qui confie les badges d'un bail : ses routes (`accesDuBailleur` et `accesDuConseil` d'`acces-bail.ts`), et les baux dont
 * il décide (`peutConfier`). Le bailleur confie les siens, de tous ses lots (#681) ; le conseil, ceux du lot du bail, tant
 * qu'aucun copropriétaire n'y est inscrit (#664).
 */
enum class QuiConfie(
    internal val parBail: BailleurApi.() -> List<AccesDuBailOut>,
    internal val lire: BailleurApi.(Int) -> List<AccesOut>,
    internal val remettre: BailleurApi.(Int, TransfertAccesIn) -> List<AccesOut>,
    /** Sans corps, le serveur reprend TOUT. */
    internal val rendre: BailleurApi.(Int, TransfertAccesIn?) -> List<AccesOut>,
    internal val historique: BailleurApi.(Int) -> List<RemiseAccesOut>,
    val decide: (Bail) -> Boolean,
) {
    Bailleur(
        { getBailleurAccesDesBaux() },
        { getBailleurBauxBailIdAcces(it) },
        { bail, choix -> postBailleurBauxBailIdTransfererAcces(bail, choix) },
        { bail, choix -> postBailleurBauxBailIdRecupererAcces(bail, transfertAccesIn = choix) },
        { getBailleurBauxBailIdAccesHistorique(it) },
        { it.enCours && !it.sansBailleur },
    ),
    Conseil(
        { getBailleurAccesDesBauxDuConseil() },
        { getBailleurArrivantsBailIdAcces(it) },
        { bail, choix -> postBailleurArrivantsBailIdRemettreAcces(bail, choix) },
        { bail, choix -> postBailleurArrivantsBailIdRendreAcces(bail, transfertAccesIn = choix) },
        { getBailleurArrivantsBailIdAccesHistorique(it) },
        { it.enCours && it.accesParLeConseil },
    ),
}

/**
 * Les badges d'un bail, que son bailleur ou le conseil remet au locataire ou reprend (coprofirst#3934, #664, #681). Le serveur
 * décide de ce qui se remet et à qui ; son refus s'affiche tel quel. Il ignore un badge qui n'est plus à qui le confie :
 * chaque geste rend donc le nombre de badges qui ont CHANGÉ de main, jamais celui qu'on a demandé.
 */
interface ServiceAccesBail {
    /** Cette installation sert-elle les badges d'un bail et leur historique (contrat 3.36.0) ? Sinon, rien ne s'offre. */
    val badgesServis: Boolean

    /** Qui regarde peut-il remettre et reprendre les badges de ce bail (`peutConfier`) ? Sinon, il les lit. */
    fun decide(bail: Bail): Boolean

    /** GET /bailleur/acces-des-baux, ou …-du-conseil : les badges de tous les baux en cours, à montrer sous chacun (contrat 3.39.0, #667). */
    suspend fun badgesDesBaux(): BadgesDesBaux

    /** Les badges candidats, avec ce que le serveur dit de leur remise à CE bail. */
    suspend fun badges(bail: Int): List<BadgeDuBail>

    /** Les badges choisis vont au locataire ; rend le nombre de ceux qui y sont ALLÉS. */
    suspend fun remettre(bail: Int, choix: List<BadgeDuBail>): Int

    /** Les badges choisis reviennent ; rend le nombre de ceux qui sont REVENUS. */
    suspend fun reprendre(bail: Int, choix: List<BadgeDuBail>): Int

    /** La même route, sans rien nommer : TOUS les badges du bail reviennent. */
    suspend fun toutReprendre(bail: Int): Int

    /** Les remises et les retours, le plus récent d'abord. */
    suspend fun historique(bail: Int): List<RemiseDeBadge>

    /** « Auto » (`affecterAuto`) : remettre d'un geste les badges que le serveur recommande ; rend le nombre de ceux qui sont partis. */
    suspend fun affecterRecommandes(bail: Int): Int {
        val recommandes = badges(bail).filter { it.recommande && it.eligible && !it.chezLocataire }
        return if (recommandes.isEmpty()) 0 else remettre(bail, recommandes)
    }
}

/** Les badges d'un bail par le client généré, à travers LA porte de la résidence. */
class ServiceAccesBailApi(private val session: SessionOuverte, private val qui: QuiConfie) : ServiceAccesBail {
    override val badgesServis: Boolean get() = session.installation.sert(VersionContrat.BADGES_DU_BAIL)

    override fun decide(bail: Bail): Boolean = qui.decide(bail)

    override suspend fun badgesDesBaux(): BadgesDesBaux = session.badgesDesBaux(qui.parBail)

    override suspend fun badges(bail: Int): List<BadgeDuBail> =
        session.appeler { b, c -> qui.lire(BailleurApi(b, c), bail).map { it.duBail(session.installation.sert(VersionContrat.BADGES_SOUS_BAIL)) } }

    override suspend fun remettre(bail: Int, choix: List<BadgeDuBail>): Int =
        session.appeler { b, c -> qui.remettre(BailleurApi(b, c), bail, choix.nommes()).size }

    override suspend fun reprendre(bail: Int, choix: List<BadgeDuBail>): Int {
        // Un choix vide se lirait « tous les badges du bail » : il ne part jamais.
        require(choix.isNotEmpty()) { "aucun badge choisi" }
        return session.appeler { b, c -> qui.rendre(BailleurApi(b, c), bail, choix.nommes()).size }
    }

    override suspend fun toutReprendre(bail: Int): Int =
        session.appeler { b, c -> qui.rendre(BailleurApi(b, c), bail, null).size }

    override suspend fun historique(bail: Int): List<RemiseDeBadge> =
        session.appeler { b, c -> qui.historique(BailleurApi(b, c), bail).map { it.lue() } }
}

private fun List<BadgeDuBail>.nommes(): TransfertAccesIn {
    val (vigiks, telecommandes) = partition { it.type == TypeAcces.Vigik.code }
    return TransfertAccesIn(vigikIds = vigiks.map { it.id }, tcIds = telecommandes.map { it.id })
}

private fun RemiseAccesOut.lue() = RemiseDeBadge(code, remis = geste == "remis", auteur = auteur, le = le.toInstant())
