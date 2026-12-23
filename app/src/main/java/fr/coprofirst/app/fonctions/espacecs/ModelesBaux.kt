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
 * nom est requis ; le serveur juge le reste et dit sa phrase.
 */
data class SaisieArrivant(
    val lotIds: Set<Int> = emptySet(),
    val locataire: IdentiteLocataire = IdentiteLocataire(),
    val dateEntree: LocalDate,
    val dateSortiePrevue: LocalDate? = null,
    val notes: String = "",
) {
    val complete: Boolean get() = lotIds.isNotEmpty() && locataire.nom.isNotBlank()

    fun avecLot(id: Int, retenu: Boolean): SaisieArrivant = copy(lotIds = if (retenu) lotIds + id else lotIds - id)
}

/** Ce que le conseil corrige d'un bail (`BailUpdate`) : un champ laissé vide reste tel que le serveur l'a. */
data class CorrectionBail(val locataire: IdentiteLocataire, val dateSortiePrevue: LocalDate?, val notes: String) {
    companion object {
        fun de(bail: Bail) = CorrectionBail(
            IdentiteLocataire.de(bail),
            bail.dateSortiePrevue?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            bail.notes.orEmpty(),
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

/** Le message de bienvenue s'offre (`EntetePersonneBail.svelte`) : pas encore publié, et le locataire a un nom et un bail en cours. */
fun aAccueillir(bail: Bail): Boolean = bail.enCours && !bail.bienvenuePubliee && !bail.locataireNomServi.isNullOrBlank()

/** Ce que le conseil fait depuis Espace CS › Baux (#656) : un seul geste ouvert à la fois. */
sealed interface GesteBail {
    data object Arrivant : GesteBail
    data class Corriger(val bail: Bail) : GesteBail
    data class Acces(val bail: Bail) : GesteBail
    data class Bienvenue(val bail: Bail) : GesteBail
    data class Terminer(val bail: Bail) : GesteBail
}
