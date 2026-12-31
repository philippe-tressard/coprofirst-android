// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.R
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat

/** Le plus grand nombre d'exemplaires d'une fiche, et de pièces d'un stock (`gestes._exiger_quantite` du serveur). */
internal const val EXEMPLAIRES_MAX = 99
internal const val STOCK_MAX = 999

/**
 * Les types d'objets, dans l'ordre des bandeaux de la liste, et tout ce que l'écran dit de chacun (`NATURES_OBJET`, `materiel.ts`).
 * Une clé et un matériel se prêtent ; un consommable (ampoules, piles, coprofirst#4415) est un stock : on en prend, on en remet, et
 * personne n'en est le détenteur. Un type né après cette version n'est aucun des trois ([de] rend `null`) : sa fiche se lit, sans prêt.
 */
internal enum class TypeDObjet(
    val nature: ObjetRead.Nature,
    @param:StringRes val libelle: Int,
    @param:StringRes val pluriel: Int,
    @param:StringRes val etiquettes: Int,
    @param:StringRes val exemple: Int,
    @param:StringRes val repere: Int,
    /** Les bornes du serveur (`gestes._exiger_quantite`) : zéro ne se dit que d'un stock. */
    val bornes: IntRange = 1..EXEMPLAIRES_MAX,
    @param:StringRes val quantite: Int = R.string.monlot_quantite,
    @param:StringRes val quantiteAide: Int = R.string.materiel_quantite_aide,
    /** L'aide d'une fiche qu'on corrige : le total saisi remplace un stock qui bouge sans elle. */
    @param:StringRes val quantiteAideCorrection: Int = quantiteAide,
) {
    Cle(
        ObjetRead.Nature.CLE, R.string.materiel_type_cle, R.string.materiel_type_cles, R.string.materiel_etiquettes_cles,
        R.string.materiel_nom_cle_exemple, R.string.materiel_repere_cle_exemple,
    ),
    Materiel(
        ObjetRead.Nature.MATERIEL, R.string.materiel_type_materiel, R.string.materiel_type_materiel, R.string.materiel_etiquettes_materiel,
        R.string.materiel_nom_materiel_exemple, R.string.materiel_repere_materiel_exemple,
    ),
    Consommable(
        ObjetRead.Nature.CONSOMMABLE, R.string.materiel_type_consommable, R.string.materiel_type_consommables, R.string.materiel_etiquettes_consommables,
        R.string.materiel_nom_consommable_exemple, R.string.materiel_repere_consommable_exemple,
        bornes = 0..STOCK_MAX, quantite = R.string.stock_en_stock, quantiteAide = R.string.materiel_stock_aide,
        quantiteAideCorrection = R.string.materiel_stock_recompter,
    ),
    ;

    companion object {
        fun de(nature: ObjetRead.Nature?): TypeDObjet? = entries.firstOrNull { it.nature == nature }

        /**
         * Ceux que l'installation tient : à l'ajout et dans le filtre « Type ». Un consommable déjà servi le prouve aussi — la version
         * retenue d'une résidence peut dater d'avant sa mise à jour.
         */
        fun offerts(installation: Installation, objets: List<Objet>): List<TypeDObjet> =
            entries.filter { it != Consommable || installation.sert(VersionContrat.CONSOMMABLES) || objets.any(Objet::stock) }
    }
}

internal val Objet.type: TypeDObjet? get() = TypeDObjet.de(nature)

/** Un stock décompté : on en prend et on en remet, rien ne se rend. */
internal val Objet.stock: Boolean get() = type == TypeDObjet.Consommable

/** Il se prend, se confie, se rend et se perd. Le serveur le refuse à un stock, et un type inconnu n'en offre aucun geste (#831). */
internal val Objet.sePrete: Boolean get() = type != null && !stock

/** Un bandeau de la liste : un type, et ses fiches. `type` : `null`, ceux que cette version ne connaît pas. */
internal data class SectionObjets(val type: TypeDObjet?, val objets: List<Objet>) {
    val code: String get() = type?.nature?.value ?: "inconnu"
}

/** Un bandeau par type présent ; un type inconnu ferme la marche, il ne disparaît pas. */
internal fun List<Objet>.parType(): List<SectionObjets> =
    (TypeDObjet.entries + null).map { type -> SectionObjets(type, filter { it.type == type }) }.filter { it.objets.isNotEmpty() }
