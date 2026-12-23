// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.AccesOut
import fr.coprofirst.api.modeles.RemiseAccesOut
import fr.coprofirst.api.modeles.TransfertAccesIn
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.time.Instant

/** Un badge ou une télécommande du lot d'un bail (`AccesOut`), et ce que le serveur dit de sa remise à CE bail. */
data class BadgeDuBail(
    val id: Int,
    val type: String,
    val code: String,
    val statut: String,
    val lotLibelle: String?,
    val lotType: String?,
    val chezLocataire: Boolean,
    val bailId: Int?,
    /** `eligible_transfert` : il peut partir avec ce bail ; sinon `motif` dit pourquoi, dans les mots du serveur. */
    val eligible: Boolean,
    val recommande: Boolean,
    val motif: String?,
) {
    /** Un badge et une télécommande peuvent porter le même numéro : la famille les distingue. */
    val cle: String get() = "$type.$id"

    /** Remis au titre de CE bail : ce que « tout récupérer » reprend (`confies` du serveur), même perdu ou inactif. */
    fun detenu(bail: Int): Boolean = chezLocataire && bailId == bail

    /** `isSelectable` de `ModaleAccesBail.svelte` : admis par le serveur, et pas en main d'un autre bail. */
    fun choisissable(bail: Int): Boolean = eligible && (!chezLocataire || detenu(bail))
}

/** Une remise ou un retour (`RemiseAccesOut`) ; sans auteur, le retour vient de la fin du bail. */
data class RemiseDeBadge(val code: String, val remis: Boolean, val auteur: String?, val le: Instant)

/**
 * Les badges du LOT d'un bail, que le conseil remet au locataire ou reprend (coprofirst#3934, #664) : `accesDuConseil`
 * du site. Le serveur décide de ce qui se remet, et refuse le geste dès qu'un copropriétaire est inscrit sur le lot.
 */
interface ServiceAccesBail {
    /** Cette installation sert-elle les badges d'un bail au conseil (contrat 3.36.0) ? Sinon, rien ne s'offre. */
    val badgesServis: Boolean

    /** GET /bailleur/arrivants/{id}/acces */
    suspend fun badges(bail: Int): List<BadgeDuBail>

    /** POST /bailleur/arrivants/{id}/remettre-acces */
    suspend fun remettre(bail: Int, choix: List<BadgeDuBail>)

    /** POST /bailleur/arrivants/{id}/rendre-acces : les badges choisis reviennent au lot. */
    suspend fun reprendre(bail: Int, choix: List<BadgeDuBail>)

    /** La même route, sans rien nommer : TOUS les badges du bail reviennent. */
    suspend fun toutReprendre(bail: Int)

    /** GET /bailleur/arrivants/{id}/acces/historique : le plus récent d'abord. */
    suspend fun historique(bail: Int): List<RemiseDeBadge>

    /** « Auto » (`affecterAuto`) : remettre d'un geste les badges que le serveur recommande ; rend leur nombre. */
    suspend fun affecterRecommandes(bail: Int): Int {
        val recommandes = badges(bail).filter { it.recommande && it.choisissable(bail) && !it.chezLocataire }
        if (recommandes.isNotEmpty()) remettre(bail, recommandes)
        return recommandes.size
    }
}

/** Les badges d'un bail par le client généré, à travers LA porte de la résidence. */
class ServiceAccesBailApi(private val session: SessionOuverte) : ServiceAccesBail {
    override val badgesServis: Boolean get() = session.installation.sert(VersionContrat.BADGES_DU_BAIL)

    override suspend fun badges(bail: Int): List<BadgeDuBail> =
        session.appeler { b, c -> BailleurApi(b, c).getBailleurArrivantsBailIdAcces(bail).map { it.duBail() } }

    override suspend fun remettre(bail: Int, choix: List<BadgeDuBail>) {
        session.appeler { b, c -> BailleurApi(b, c).postBailleurArrivantsBailIdRemettreAcces(bail, choix.nommes()) }
    }

    override suspend fun reprendre(bail: Int, choix: List<BadgeDuBail>) {
        // Un choix vide se lirait « tous les badges du bail » : il ne part jamais.
        require(choix.isNotEmpty()) { "aucun badge choisi" }
        session.appeler { b, c -> BailleurApi(b, c).postBailleurArrivantsBailIdRendreAcces(bail, transfertAccesIn = choix.nommes()) }
    }

    override suspend fun toutReprendre(bail: Int) {
        session.appeler { b, c -> BailleurApi(b, c).postBailleurArrivantsBailIdRendreAcces(bail) }
    }

    override suspend fun historique(bail: Int): List<RemiseDeBadge> =
        session.appeler { b, c -> BailleurApi(b, c).getBailleurArrivantsBailIdAccesHistorique(bail).map { it.lue() } }
}

private fun List<BadgeDuBail>.nommes(): TransfertAccesIn {
    val (vigiks, telecommandes) = partition { it.type == TypeAcces.Vigik.code }
    return TransfertAccesIn(vigikIds = vigiks.map { it.id }, tcIds = telecommandes.map { it.id })
}

private fun AccesOut.duBail() = BadgeDuBail(
    id = id, type = type, code = code, statut = statut.value, lotLibelle = lotLabel, lotType = lotLibelleType,
    chezLocataire = chezLocataire, bailId = bailId, eligible = eligibleTransfert == true, recommande = recommande == true,
    motif = motifNonEligible?.takeIf { it.isNotBlank() },
)

private fun RemiseAccesOut.lue() = RemiseDeBadge(code, remis = geste == "remis", auteur = auteur, le = le.toInstant())
