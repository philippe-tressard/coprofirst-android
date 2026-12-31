// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import android.content.res.Resources
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.coprofirst.api.modeles.DetentionRead
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.api.modeles.Remise
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.relireSiRefuse
import java.io.Serializable
import java.time.LocalDate

/** La feuille ouverte : elle nomme sa fiche, que la liste relue peut avoir changée. */
internal sealed interface FeuilleMateriel : Serializable {
    data object Ajouter : FeuilleMateriel {
        private fun readResolve(): Any = Ajouter
    }
    data class Corriger(val objet: Int) : FeuilleMateriel
    data class Confier(val objet: Int, val de: Int?) : FeuilleMateriel
    data class ChangerDate(val objet: Int, val detention: Int) : FeuilleMateriel
    data class Reapprovisionner(val objet: Int) : FeuilleMateriel
}

/** Ce qui se confirme avant de partir. */
internal sealed interface QuestionMateriel {
    val objet: ObjetRead

    data class Perdre(override val objet: ObjetRead, val de: DetentionRead?) : QuestionMateriel
    data class Archiver(override val objet: ObjetRead) : QuestionMateriel
    data class Supprimer(override val objet: ObjetRead) : QuestionMateriel
}

/**
 * Les gestes sur une clé ou un matériel (`materiel-gestes.ts`), écrits une fois pour la carte repliée et la carte ouverte. Un seul à
 * la fois : deux appuis sur « Je prends » sortiraient deux exemplaires. Chacun remplace la fiche par celle que le serveur rend ;
 * refusé — un autre membre du conseil l'a prise entre-temps —, sa phrase se dit et la liste se relit.
 */
@Stable
internal class GestesObjet(
    private val service: ServiceMateriel,
    private val chargeur: Chargeur<List<ObjetRead>>,
    private val envoi: Envoi,
    private val avis: AvisDuGeste,
    private val r: Resources,
) {
    private var touche by mutableStateOf<String?>(null)

    /** Le repère du bouton dont le geste est parti ; les autres attendent. */
    val enCours: String? get() = touche.takeIf { envoi.enCours }

    fun remplacer(maj: ObjetRead) {
        val liste = (chargeur.etat as? EtatChargement.Pret)?.valeur ?: return
        chargeur.etat = EtatChargement.Pret(if (liste.any { it.id == maj.id }) liste.map { if (it.id == maj.id) maj else it } else liste + maj)
    }

    private suspend fun <T> tenter(geste: suspend () -> T): T = chargeur.relireSiRefuse(service::tout, geste)

    private fun lancer(repere: String, geste: suspend () -> String) {
        if (envoi.enCours) return
        touche = repere
        envoi.lancer(echec = { avis.dire(it.phrase(r), TonAvis.Erreur) }) { avis.dire(tenter(geste)) }
    }

    /** Un geste qui rend l'objet : il le remplace, puis se dit. */
    private fun surObjet(repere: String, phrase: (ObjetRead) -> String, geste: suspend () -> ObjetRead) =
        lancer(repere) { geste().also(::remplacer).let(phrase) }

    fun prendre(objet: ObjetRead, de: DetentionRead?, repere: String) = surObjet(repere, ::pris) { service.prendre(objet.id, de?.id) }

    /** Le plus récent : on peut en avoir déjà un autre en main. */
    private fun pris(maj: ObjetRead) = retour(maj, maj.enMain.lastOrNull { it.moi == true }?.retourPrevu)

    private fun retour(objet: ObjetRead, jour: LocalDate?) =
        if (jour == null) r.getString(R.string.materiel_fait_permanent, objet.repere) else r.getString(R.string.materiel_fait_pris, objet.repere, jour.dite())

    /** « J'en prends » : un de moins, sans retour attendu. Épuisé entre-temps, le serveur le dit et la liste se relit. */
    fun consommer(objet: ObjetRead, repere: String) = surObjet(
        repere,
        { if (it.quantite > 0) r.getString(R.string.materiel_fait_reste, it.repere, FormatsDuSite.nombre(it.quantite)) else r.getString(R.string.materiel_fait_epuise, it.repere) },
    ) { service.consommer(objet.id) }

    fun rendre(objet: ObjetRead, detention: DetentionRead, repere: String) =
        surObjet(repere, { r.getString(R.string.materiel_fait_rendu, it.repere, it.ouSeRange) }) { service.rendre(detention.id) }

    fun vu(objet: ObjetRead, repere: String) = surObjet(repere, { r.getString(R.string.materiel_fait_vu, it.repere) }) { service.vu(objet.id) }

    fun retrouver(objet: ObjetRead, repere: String) =
        surObjet(repere, { r.getString(R.string.materiel_fait_retrouve, it.repere) }) { service.retrouver(objet.id) }

    fun panne(objet: ObjetRead, repere: String) = surObjet(
        repere, { r.getString(if (it.enPanne) R.string.materiel_fait_panne else R.string.materiel_fait_repare, it.repere) },
    ) { service.panne(objet.id, !objet.enPanne) }

    fun restaurer(objet: ObjetRead, repere: String) = lancer(repere) {
        service.archiver(objet.id, archivee = false)
        relire()
        r.getString(R.string.avis_restaure)
    }

    /** Le geste d'une question, une fois confirmé. */
    fun confirmer(question: QuestionMateriel, repere: String) = when (question) {
        is QuestionMateriel.Perdre -> surObjet(repere, { r.getString(R.string.materiel_fait_perdu, it.repere) }) {
            service.perdre(question.objet.id, question.de?.id)
        }
        is QuestionMateriel.Archiver -> lancer(repere) {
            service.archiver(question.objet.id, archivee = true)
            relire()
            r.getString(R.string.avis_archive)
        }
        is QuestionMateriel.Supprimer -> lancer(repere) {
            service.supprimer(question.objet.id)
            relire()
            r.getString(R.string.materiel_supprimee)
        }
    }

    /** L'archivage et la suppression ne rendent pas la fiche : la liste se relit, sans quitter l'écran. */
    fun relire() = chargeur.relire()

    /** Depuis sa feuille, qui garde l'échec à l'écran ; la phrase se dit une fois fermée. */
    suspend fun confier(objet: Int, remise: Remise) = depuisUneFeuille { service.confier(objet, remise) to { maj -> r.getString(R.string.materiel_fait_confie, maj.repere) } }

    suspend fun changerDate(detention: Int, jour: LocalDate?) = depuisUneFeuille { service.changerRetour(detention, jour) to { maj -> retour(maj, jour) } }

    /** `nombre` : ce qu'on ajoute au stock. */
    suspend fun reapprovisionner(objet: Int, nombre: Int) =
        depuisUneFeuille { service.reapprovisionner(objet, nombre) to { maj -> r.getString(R.string.materiel_fait_stock, maj.repere, FormatsDuSite.nombre(maj.quantite)) } }

    private suspend fun depuisUneFeuille(geste: suspend () -> Pair<ObjetRead, (ObjetRead) -> String>) {
        val (maj, phrase) = tenter(geste)
        remplacer(maj)
        avis.direApresFermeture(phrase(maj))
    }

    /** Ajoute ou corrige la fiche, et rend celle que le serveur a gardée. */
    suspend fun enregistrer(saisie: SaisieObjet): ObjetRead {
        val maj = tenter { saisie.corrige?.let { service.corriger(it, saisie.aCorriger()) } ?: service.ajouter(saisie.aCreer()) }
        remplacer(maj)
        avis.direApresFermeture(r.getString(if (saisie.corrige == null) R.string.materiel_ajoutee else R.string.materiel_enregistree))
        return maj
    }
}

/** Un jour servi, écrit comme le site. */
internal fun LocalDate.dite(): String = FormatsDuSite.dateCourte(toString())
