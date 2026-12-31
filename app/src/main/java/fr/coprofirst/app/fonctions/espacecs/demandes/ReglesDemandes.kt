// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import fr.coprofirst.api.modeles.DemandeDetail
import fr.coprofirst.api.modeles.EntreeIn
import fr.coprofirst.api.modeles.LigneStockOut
import fr.coprofirst.api.modeles.StockOut
import java.math.BigDecimal
import java.math.RoundingMode

/** Les codes écrits ou collés (`decouperCodes`) : un par ligne, ou séparés par une virgule, un point-virgule ou une tabulation. */
internal fun decouperCodes(texte: String): List<String> =
    texte.split('\n', ',', ';', '\t').map { it.trim().replace(BLANCS, " ") }.filter { it.isNotEmpty() }

private val BLANCS = Regex("""\s+""")

/**
 * Le choix des codes d'une demande (`EtapeStock.svelte`) : autant de codes que de badges demandés, pris dans le stock ou écrits. Un de
 * plus chasse le premier choisi — on ne décoche pas avant de changer d'avis —, et un code écrit prend la place d'un code du stock.
 */
internal data class ChoixDeCodes(val quantite: Int, val choisis: List<String>, val autre: String = "") {
    val retenus: List<String> get() = choisis + decouperCodes(autre)
    val complet: Boolean get() = retenus.size == quantite

    fun basculer(code: String): ChoixDeCodes {
        if (code in choisis) return copy(choisis = choisis - code)
        val place = (quantite - decouperCodes(autre).size - 1).coerceAtLeast(0)
        return copy(choisis = choisis.takeLast(place) + code)
    }

    fun ecrire(texte: String) = copy(autre = texte, choisis = choisis.take((quantite - decouperCodes(texte).size).coerceAtLeast(0)))

    companion object {
        /** Ceux déjà pris qui sont encore libres, sinon les plus anciens du stock : le serveur les sert dans cet ordre. */
        fun de(demande: DemandeDetail) = ChoixDeCodes(
            demande.quantite,
            if (demande.codes.isEmpty()) demande.disponibles.take(demande.quantite) else demande.codes.filter { it in demande.disponibles },
        )
    }
}

/** La clé d'une ligne de stock : son type et son bâtiment. */
internal fun cleDeStock(type: String, batiment: Int?) = "$type-${batiment ?: "tous"}"

internal val LigneStockOut.cle: String get() = cleDeStock(type, batimentId)

/** Où en est une ligne de stock (`etatStock`) ; « à initialiser » n'est pas zéro : personne n'a compté. */
internal enum class EtatDeStock { AInitialiser, Epuise, ACommander, ACorriger }

internal val LigneStockOut.etatDuStock: EtatDeStock?
    get() = when {
        sansBatiment -> EtatDeStock.ACorriger.takeIf { nombre > 0 }
        !compte -> EtatDeStock.AInitialiser
        nombre == 0 -> EtatDeStock.Epuise
        bas -> EtatDeStock.ACommander
        else -> null
    }

/** Le type d'une entrée en stock ; `null` : un type né depuis, que l'app ne sait pas entrer (#424). */
internal fun typeDEntree(type: String): EntreeIn.Type? = EntreeIn.Type.entries.firstOrNull { it.value == type && it != EntreeIn.Type.UNKNOWN_DEFAULT_OPEN_API }

/** Les cases d'une entrée en stock (`AjoutStock.svelte`), d'un type que l'app sait entrer : à l'initialisation, celles qui restent à compter, seules. */
internal class CasesDeStock(stock: StockOut, type: String) {
    private val cases = stock.lignes.filter { !it.sansBatiment && typeDEntree(it.type) != null && (type.isEmpty() || it.type == type) }
    val initiale: Boolean = cases.any { !it.compte }
    val montrees: List<LigneStockOut> = if (initiale) cases.filter { !it.compte } else cases
}

/** « 25 » ou « 25,50 » : des centimes servis, dans le champ en euros. */
internal fun eurosSaisis(centimes: Int?): String = when {
    centimes == null -> ""
    centimes % 100 == 0 -> (centimes / 100).toString()
    else -> "${centimes / 100},${(centimes % 100).toString().padStart(2, '0')}"
}

/** Le champ en euros vers les centimes ; `null` : vide, illisible ou négatif. */
internal fun centimesLus(euros: String): Int? = euros.trim().replace(',', '.').toBigDecimalOrNull()
    ?.takeIf { it.signum() >= 0 && it < PLAFOND }?.multiply(CENT)?.setScale(0, RoundingMode.HALF_UP)?.toInt()

private val CENT = BigDecimal(100)

/** Au-delà, ce n'est plus un nombre de centimes ; la limite d'un montant, elle, est au serveur. */
private val PLAFOND = BigDecimal(10_000_000)

/** Les étapes que l'app sait faire ; le serveur dit lesquelles, et dans quel ordre. */
internal enum class Etape(val code: String) {
    Ancien("ancien"), Stock("stock"), Affectation("affectation"), Site("site"), Remise("remise"), Facturation("facturation");

    companion object {
        /** `null` : une étape née depuis, que l'app ne sait pas faire. */
        fun de(code: String?): Etape? = entries.firstOrNull { it.code == code }
    }
}

/** Des codes se lisent en capitales, et ne se corrigent pas. */
internal val CLAVIER_DE_CODES = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false)

/** Un code de chaque famille, en exemple dans un champ vide. */
internal const val CODE_VIGIK = "V-2101"
internal const val CODE_TELECOMMANDE = "417D5927"
