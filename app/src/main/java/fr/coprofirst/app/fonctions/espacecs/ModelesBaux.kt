// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.fonctions.monlot.Bail
import java.time.LocalDate

/** Le locataire qu'on saisit ou corrige : prénom, nom (requis), courriel, téléphone. */
data class IdentiteLocataire(val prenom: String = "", val nom: String = "", val courriel: String = "", val telephone: String = "") {
    /** Ce que le serveur reçoit : chaque champ vide part à `null`, dans l'ordre nom, prénom, courriel, téléphone. */
    fun <T> pour(corps: (String?, String?, String?, String?) -> T): T =
        corps(nom.nulSiVide(), prenom.nulSiVide(), courriel.nulSiVide(), telephone.nulSiVide())

    companion object {
        fun de(bail: Bail) = IdentiteLocataire(bail.locatairePrenom.orEmpty(), bail.locataireNom.orEmpty(), bail.locataireEmail.orEmpty(), bail.locataireTelephone.orEmpty())
    }
}

/**
 * Ce que le conseil saisit pour « Nouveau locataire » (`ArrivantCreate`, #636) : le locataire qui
 * emménage sur un ou plusieurs lots (l'appartement, sa cave, son parking — un bail par lot). Le
 * nom est requis ; le serveur juge le reste et dit sa phrase. `dateEntree` : `null`, personne ne la connaît encore (coprofirst#3956,
 * #667). `compte` : le locataire inscrit qui a déclaré son arrivée (#737) — sans nom à saisir.
 */
data class SaisieArrivant(
    val lotIds: Set<Int> = emptySet(),
    val locataire: IdentiteLocataire = IdentiteLocataire(),
    val dateEntree: LocalDate? = null,
    val dateSortiePrevue: LocalDate? = null,
    val notes: String = "",
    val compte: CompteLocataire? = null,
) {
    val complete: Boolean get() = lotIds.isNotEmpty() && (compte != null || locataire.nom.isNotBlank())

    fun avecLot(id: Int, retenu: Boolean): SaisieArrivant = copy(lotIds = if (retenu) lotIds + id else lotIds - id)
}

/** Un locataire inscrit : son compte, et son nom tel que le serveur l'affiche. */
data class CompteLocataire(val id: Int, val nom: String)

/**
 * Ce que la fiche d'un locataire demande à l'onglet « Baux » (`lienDuBail` du site, #737) : un bail à préparer pour ce
 * compte, sur ce lot s'il est connu. Seuls les identifiants voyagent ; le reste se relit.
 */
data class BailAPreparer(val compte: Int, val lot: Int?) {
    val cle: String get() = listOfNotNull(compte, lot).joinToString(".")

    companion object {
        fun deCle(cle: String): BailAPreparer? {
            val ids = cle.split('.').map { it.toIntOrNull() ?: return null }
            return BailAPreparer(ids[0], ids.getOrNull(1))
        }
    }
}

/**
 * Ce que le conseil corrige d'un bail (`BailUpdate`) : un champ laissé vide reste tel que le serveur l'a. L'entrée ne part
 * que si le conseil y a touché (`entreeTouchee`) : le jour de la saisie ne devient jamais une date d'entrée (#667).
 */
data class CorrectionBail(
    val locataire: IdentiteLocataire,
    val dateSortiePrevue: LocalDate?,
    val notes: String,
    val dateEntree: LocalDate? = null,
    val entreeTouchee: Boolean = false,
) {
    fun avecEntree(date: LocalDate?): CorrectionBail = copy(dateEntree = date, entreeTouchee = true)

    /** L'entrée d'un AUTRE bail de la personne : la même, si personne ne connaissait la sienne ; une date connue ne bouge pas. */
    fun entreePour(autre: Bail): LocalDate? = dateEntree.takeIf { !autre.entreeConnue }

    companion object {
        fun de(bail: Bail) = CorrectionBail(
            IdentiteLocataire.de(bail),
            bail.dateSortiePrevue?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            bail.notes.orEmpty(),
            bail.entree,
        )
    }
}

/**
 * Les autres baux en cours de la même personne, que sa correction doit suivre (`bauxDeLaPersonne`, `front/src/lib/bail.ts`,
 * coprofirst#3936) : sinon, corriger un nom scinderait sa carte. Le même nom réunit la carte, mais deux homonymes ne sont
 * pas une personne : seuls suivent les baux dont la saisie était IDENTIQUE. Un compte fait foi : le serveur ignore les
 * coordonnées envoyées avec lui, rien n'est à reporter.
 */
fun autresBauxDeLaPersonne(baux: List<Bail>, cible: Bail): List<Bail> {
    if (cible.locataireId != null) return emptyList()
    fun saisie(bail: Bail) =
        listOf(bail.locataireNom, bail.locatairePrenom, bail.locataireEmail, bail.locataireTelephone).map { it.orEmpty().trim().lowercase() }
    return baux.filter { it.id != cible.id && it.enCours && it.cleLocataire == cible.cleLocataire && saisie(it) == saisie(cible) }
}

/** Le message de bienvenue s'offre (`EntetePersonneBail.svelte`) : pas encore publié, à qui arrive (#679), a un nom et un bail en cours. */
fun aAccueillir(bail: Bail): Boolean = bail.enCours && !bail.bienvenuePubliee && !bail.arriveeAncienne && !bail.locataireNomServi.isNullOrBlank()

/** Ce que le conseil fait depuis Espace CS › Baux (#656) : un seul geste ouvert à la fois. */
sealed interface GesteBail {
    data class Arrivant(val depart: SaisieArrivant = SaisieArrivant()) : GesteBail
    data class Corriger(val bail: Bail) : GesteBail
    data class Acces(val bail: Bail) : GesteBail
    data class Bienvenue(val bail: Bail) : GesteBail
    data class Terminer(val bail: Bail) : GesteBail
}
