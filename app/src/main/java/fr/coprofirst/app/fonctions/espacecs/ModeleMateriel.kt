// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import fr.coprofirst.api.modeles.DetentionRead
import fr.coprofirst.api.modeles.ObjetCree
import fr.coprofirst.api.modeles.ObjetModifie
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat
import java.io.Serializable

/**
 * Une clé ou un matériel de la copropriété (coprofirst#4362, #814), tel que le serveur le sert (`ObjetRead`) : son état, ce qui
 * reste à sa place, ce qui tarde et ce que chacun a en main ne se recalculent jamais ici.
 */
internal typealias Objet = ObjetRead

/** Le filtre « Suivi » de la liste (`SUIVIS_OBJET`, `materiel.ts`). */
internal enum class SuiviObjet(@param:StringRes val libelle: Int) {
    EnMain(R.string.materiel_en_main),
    EnRetard(R.string.materiel_en_retard),
    AVerifier(R.string.fiches_a_verifier),
    ARegler(R.string.materiel_a_regler),
    Epuise(R.string.stock_epuise),
    ;

    fun retient(objet: Objet): Boolean = when (this) {
        EnMain -> objet.enMain.isNotEmpty()
        EnRetard -> objet.tarde
        AVerifier -> objet.aVerifier
        ARegler -> objet.enPanne || objet.perdus > 0
        Epuise -> objet.etat == ObjetRead.Etat.EPUISE
    }

    companion object {
        /** « Épuisé » ne se dit que d'un stock : sans le type, il ne retiendrait jamais rien. */
        fun offerts(types: List<TypeDObjet>) = entries.filter { it != Epuise || TypeDObjet.Consommable in types }
    }
}

/** Ce que la liste montre : la recherche, le type et le suivi se cumulent. */
internal data class FiltresMateriel(val recherche: String = "", val nature: ObjetRead.Nature? = null, val suivi: SuiviObjet? = null) : Serializable {
    val actifs: Boolean get() = recherche.isNotBlank() || nature != null || suivi != null

    fun retient(objet: Objet): Boolean = (nature == null || objet.nature == nature) && suivi?.retient(objet) != false &&
        Recherche.contientTousLesMots(
            listOf(objet.repere, objet.libelle, objet.rangement, objet.rangementLieu, objet.ouvreLibelle, objet.note) + objet.enMain.map { it.nom }, recherche,
        )
}

/** Les exemplaires en main. */
internal val Objet.enMain: List<DetentionRead> get() = sorties.orEmpty()

internal val Objet.tarde: Boolean get() = enMain.any { it.enRetard == true }

/** Plusieurs exemplaires sous un seul repère : on en dit le compte. D'un stock, on dit ce qu'il en reste. */
internal val Objet.plusieurs: Boolean get() = !stock && quantite > 1

/** Un exemplaire attend à sa place, et il sert : une carte en offre la prise — « J'en prends », dans un stock. */
internal val Objet.aPrendre: Boolean get() = (sePrete || stock) && disponibles > 0 && !enPanne

/** Celui que JE rends d'un appui, le premier s'il y en a plusieurs. */
internal val Objet.lemien: DetentionRead? get() = enMain.firstOrNull { it.moi == true }

/**
 * Le seul geste plein d'une carte ouverte : rendre le mien ; sinon prendre, s'il en reste à sa place (`null`) ; sinon le premier
 * exemplaire en main.
 */
internal val Objet.enTete: DetentionRead? get() = lemien ?: if (disponibles > 0) null else enMain.firstOrNull()

/** Une pastille d'une carte : un texte et sa teinte du site. */
internal sealed interface PastilleObjet {
    val badge: String

    data class Etat(@param:StringRes val libelle: Int, override val badge: String) : PastilleObjet

    /** « 2 sur 3 à sa place ». */
    data class Place(val reste: Int, val total: Int, override val badge: String) : PastilleObjet

    /** « 12 en stock ». */
    data class Stock(val reste: Int, override val badge: String) : PastilleObjet

    /** Un texte servi, ou le repli d'un état que cette version ne connaît pas. */
    data class Servie(val texte: String, override val badge: String = GRIS) : PastilleObjet

    companion object {
        const val GRIS = "badge-gray"
    }
}

/** Les pastilles d'une carte, dans l'ordre du site (`CarteObjet.svelte`). */
internal fun Objet.pastilles(): List<PastilleObjet> = buildList {
    val disponible = etat == ObjetRead.Etat.DISPONIBLE
    add(
        when (etat) {
            ObjetRead.Etat.DISPONIBLE -> when {
                stock -> PastilleObjet.Stock(quantite, "badge-green")
                plusieurs -> PastilleObjet.Place(disponibles, quantite, "badge-green")
                else -> PastilleObjet.Etat(R.string.materiel_a_sa_place, "badge-green")
            }
            ObjetRead.Etat.EPUISE -> PastilleObjet.Etat(R.string.stock_epuise, "badge-red")
            ObjetRead.Etat.SORTI -> PastilleObjet.Etat(R.string.materiel_en_main, "badge-blue")
            ObjetRead.Etat.EN_PANNE -> PastilleObjet.Etat(R.string.materiel_en_panne, "badge-orange")
            ObjetRead.Etat.INTROUVABLE -> PastilleObjet.Etat(R.string.materiel_introuvable, "badge-red")
            ObjetRead.Etat.UNKNOWN_DEFAULT_OPEN_API -> PastilleObjet.Servie(ReplisServis.ETAT)
        },
    )
    if (plusieurs && disponibles > 0 && !disponible) add(PastilleObjet.Place(disponibles, quantite, PastilleObjet.GRIS))
    if (tarde) add(PastilleObjet.Etat(R.string.materiel_en_retard, "badge-red"))
    if (aVerifier && !archivee) add(PastilleObjet.Etat(R.string.fiches_a_verifier, "badge-yellow"))
    if (ouvreLibelle.isNotBlank()) add(PastilleObjet.Servie(ouvreLibelle))
}

/** Où il se range, en entier : « Bât. 2 › Caves — Local eau », le périmètre tel que le serveur le nomme. */
internal val Objet.ouSeRange: String get() = listOfNotNull(rangementLieu?.ifBlank { null }, rangement).joinToString(Separateur.tiret)

/**
 * L'installation tient-elle le périmètre du rangement (#838) ? Le lieu servi, même vide, le prouve aussi : la version retenue d'une
 * résidence peut dater d'avant sa mise à jour.
 */
internal fun List<Objet>.perimetreDuRangement(installation: Installation): Boolean =
    installation.sert(VersionContrat.PERIMETRE_DU_RANGEMENT) || any { it.rangementLieu != null }

/** Qui a enregistré le retour ou la perte, si c'est un autre que l'emprunteur (#839) : il rend d'ordinaire lui-même, et cela ne se dit pas. */
internal val DetentionRead.renduParUnAutre: String? get() = renduParNom?.takeIf { it.isNotBlank() && it != nom }

/** Les rangements déjà saisis, pour ne pas les réécrire. */
internal fun List<Objet>.rangements(): List<String> = map { it.rangement }.distinct().sortedBy(Recherche::replier)

/** La fiche en cours de saisie ; `corrige` : celle qui existe. Elle survit à l'appareil photo, qui peut faire tuer l'app. */
internal data class SaisieObjet(
    val nature: ObjetRead.Nature = ObjetRead.Nature.CLE,
    val libelle: String = "",
    val rangement: String = "",
    /** Le périmètre où il se range, facultatif : des codes. */
    val lieux: Set<String> = emptySet(),
    val quantite: String = "1",
    val repere: String = "",
    val ouvre: Set<String> = emptySet(),
    val note: String = "",
    val photos: List<String> = emptyList(),
    val corrige: Int? = null,
    /** La quantité à l'ouverture d'une correction : inchangée, elle ne repart pas. */
    val lue: Int? = null,
    /** De même le périmètre du rangement, qu'une installation plus ancienne ne connaît pas. */
    val lieuxLus: Set<String> = emptySet(),
) : Serializable {
    val cle: Boolean get() = nature == ObjetRead.Nature.CLE

    /** Un nom, un rangement et une quantité suffisent ; une fiche qui existe garde aussi un repère. */
    val complete: Boolean
        get() = libelle.isNotBlank() && rangement.isNotBlank() && nombre != null && (corrige == null || repere.isNotBlank())

    val type: TypeDObjet? get() = TypeDObjet.de(nature)

    /** D'un type né après cette version, les bornes les plus larges : le serveur juge. */
    val bornes: IntRange get() = type?.bornes ?: 0..STOCK_MAX

    /** Un autre type : une quantité qu'il n'admet pas revient à un — zéro et deux cents ne se disent que d'un stock. */
    fun de(type: TypeDObjet) = copy(nature = type.nature).let { if (it.nombre == null) it.copy(quantite = "1") else it }

    private val nombre: Int? get() = quantite.toIntOrNull()?.takeIf { it in bornes }

    /** La suivante : on vide un tiroir, elle est du même type, au même endroit. */
    fun suivante() = SaisieObjet(nature = nature, rangement = rangement, lieux = lieux)

    fun aCreer() = ObjetCree(
        nature = ObjetCree.Nature.entries.first { it.value == nature.value },
        libelle = libelle.trim(), rangement = rangement.trim(), repere = repere.trim().ifEmpty { null }, quantite = nombre,
        perimetreCible = ouvre.sorted().takeIf { cle }, note = note.trim().ifEmpty { null }, photos = photos,
        rangementPerimetre = lieux.sorted().ifEmpty { null },
    )

    /**
     * Ce qui s'enregistre d'une fiche corrigée ; ses photos partent une à une, jamais la liste, qui effacerait celle d'un autre. La
     * quantité, seulement changée : corriger une note remettrait au stock ce qu'un autre a pris entre-temps.
     */
    fun aCorriger() = ObjetModifie(
        libelle = libelle.trim(), rangement = rangement.trim(), repere = repere.trim(), quantite = nombre.takeIf { it != lue },
        perimetreCible = ouvre.sorted().takeIf { cle }, note = note.trim().ifEmpty { null },
        rangementPerimetre = lieux.sorted().takeIf { lieux != lieuxLus },
    )

    companion object {
        /** Les longueurs du serveur (`ObjetCree`) ; `ServiceMaterielTest` les relit au contrat. */
        const val LIBELLE_MAX = 120
        const val RANGEMENT_MAX = 200
        const val REPERE_MAX = 20
        const val NOTE_MAX = 1000
        const val PHOTOS_MAX = 10

        fun de(objet: Objet) = SaisieObjet(
            objet.nature, objet.libelle, objet.rangement, objet.rangementPerimetre.orEmpty().toSet(), objet.quantite.toString(), objet.repere,
            objet.perimetreCible.orEmpty().toSet(), objet.note.orEmpty(), objet.photosUrls.orEmpty(),
            corrige = objet.id, lue = objet.quantite, lieuxLus = objet.rangementPerimetre.orEmpty().toSet(),
        )
    }
}
