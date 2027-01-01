// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import android.content.res.Resources
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import fr.coprofirst.api.modeles.ApercuCanal
import fr.coprofirst.api.modeles.DemandeDetail
import fr.coprofirst.api.modeles.DemandeLigne
import fr.coprofirst.api.modeles.DemandeSaisieIn
import fr.coprofirst.api.modeles.EntreeIn
import fr.coprofirst.api.modeles.StockOut
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Ce que l'onglet retient d'une rotation à l'autre : la demande dépliée — une à la fois, ouvertes et closes ensemble — et ses replis. */
@Stable
internal class VueDemandes(ouverte: Int? = null, reprise: String? = null, closes: Boolean = false, closesLues: Boolean = false, ajout: String? = null, saisie: Boolean = false, depart: Depart? = null) {
    var ouverte by mutableStateOf(ouverte)
        private set

    /** Une étape faite que l'on refait tant que la suivante attend : le code, la remise. */
    var reprise by mutableStateOf(reprise)
    var closes by mutableStateOf(closes)
        private set

    /** Les demandes closes se lisent quand on les demande. */
    var closesLues by mutableStateOf(closesLues)

    /** Le type dont on ouvre l'entrée en stock ; `""` : tous ; `null` : refermée. */
    var ajout by mutableStateOf(ajout)

    /** Le conseil saisit une demande au nom de quelqu'un (#826). */
    var saisie by mutableStateOf(saisie)

    /** L'envoi qu'on relit avant qu'il parte. */
    var depart by mutableStateOf(depart)

    /** La demande à amener à l'écran, une fois dessinée. */
    var aMontrer by mutableStateOf<Int?>(null)

    fun basculer(demande: Int) {
        ouverte = if (ouverte == demande) null else demande
        reprise = null
    }

    /** Supprimée, il n'y a plus rien à déplier. */
    fun refermer(demande: Int) {
        if (ouverte == demande) basculer(demande)
    }

    fun basculerCloses() {
        closes = !closes
        closesLues = closesLues || closes
    }

    /** La demande d'un lien : dépliée, dans les closes si elle y est. */
    fun montrer(demande: Int, close: Boolean) {
        if (close) closes = true
        if (ouverte != demande) basculer(demande)
        aMontrer = demande
    }

    companion object {
        val Saver = listSaver<VueDemandes, Any?>(
            save = { listOf(it.ouverte, it.reprise, it.closes, it.closesLues, it.ajout, it.saisie, it.depart?.garde()) },
            restore = { VueDemandes(it[0] as Int?, it[1] as String?, it[2] as Boolean, it[3] as Boolean, it[4] as String?, it[5] as Boolean, Depart.relu(it.getOrNull(6))) },
        )
    }
}

/** Ce qui part après lecture : l'aperçu est le seul chemin vers l'envoi, et le montant relu est celui qui part. */
internal sealed interface Depart {
    data class Facturation(val demande: Int, val centimes: Int?, val sansEnvoi: Boolean) : Depart
    data object Stock : Depart

    /** Ce qu'un écran recréé en retrouve (#823) : le stock, rien ; une facturation, ses trois valeurs. */
    fun garde(): ArrayList<Any?> = when (this) {
        Stock -> arrayListOf()
        is Facturation -> arrayListOf(demande, centimes, sansEnvoi)
    }

    companion object {
        fun relu(garde: Any?): Depart? = (garde as? List<*>)?.let { if (it.isEmpty()) Stock else Facturation(it[0] as Int, it[1] as Int?, it[2] as Boolean) }
    }
}

/** Les quatre lectures de l'onglet : les demandes ouvertes, les closes, la demande dépliée, et le stock. */
internal class LecturesDemandes(
    val ouvertes: Chargeur<List<DemandeLigne>>,
    /** `null` : pas encore demandées. */
    val closes: Chargeur<List<DemandeLigne>?>,
    val detail: Chargeur<DemandeDetail?>,
    val stock: Chargeur<StockOut>,
)

/**
 * Les gestes du conseil sur les demandes et le stock (`DemandesEtStock.svelte`), écrits une fois. Un seul lit le stock pour les deux :
 * ce qu'une demande prend quitte la ligne d'à côté, ce qu'on ajoute se propose à la demande qui l'attendait. Un geste qui échoue
 * relit la demande — un autre membre du conseil est passé avant, ou la réponse s'est perdue en chemin.
 */
@Stable
internal class GestesDemandes(
    val service: ServiceDemandes,
    val vue: VueDemandes,
    /** Un geste de la carte : un seul à la fois. */
    private val envoi: Envoi,
    /** Chaque feuille a le sien, qui garde son échec à l'écran : l'une ne retient ni n'accuse l'autre. */
    val envoiDApercu: Envoi,
    val envoiDAjout: Envoi,
    val envoiDeSaisie: Envoi,
    private val avis: AvisDuGeste,
    private val r: Resources,
    private val lectures: () -> LecturesDemandes,
    /** Ce qui se relit après un geste fini, sans le retenir. */
    private val portee: CoroutineScope,
    /** La liste des badges a changé : elle se relit. */
    private val registre: () -> Unit,
) {
    private var touche by mutableStateOf<String?>(null)

    /** Le repère du bouton dont le geste est parti ; les autres attendent. */
    val enCours: String? get() = touche.takeIf { envoi.enCours }

    val lues: LecturesDemandes get() = lectures()

    /** Joue un geste sur la demande, la remplace par celle que le serveur rend, puis le dit. `fait` : ce que ce geste referme, et lui seul. */
    fun jouer(repere: String, demande: Int, annonce: Resources.() -> String, fait: () -> Unit = {}, geste: suspend ServiceDemandes.() -> DemandeDetail) {
        if (envoi.enCours) return
        touche = repere
        envoi.lancer(echec = { avis.dire(it.phrase(r), TonAvis.Erreur) }) {
            recevoir(relireSiEchec(demande) { service.geste() })
            fait()
            avis.dire(r.annonce())
        }
    }

    private suspend fun <T> relireSiEchec(demande: Int, geste: suspend () -> T): T = try {
        geste()
    } catch (echec: ErreurService) {
        if (echec != ErreurService.HorsLigne) relireSurPlace(demande)
        throw echec
    }

    /** La demande telle qu'elle est au serveur, sans quitter l'écran si elle ne se lit pas. */
    private suspend fun relireSurPlace(demande: Int) {
        try {
            recevoir(service.lire(demande))
        } catch (_: ErreurService) {
            // L'échec du geste se dit ; ce qui était montré reste.
        }
    }

    /** Terminée, elle reste sous les yeux : elle rejoint les closes à la lecture suivante. */
    private fun recevoir(maj: DemandeDetail) {
        val lues = lectures()
        if (lues.detail.lu()?.id == maj.id) lues.detail.etat = EtatChargement.Pret(maj) else if (vue.ouverte == maj.id) lues.detail.relire()
        lues.ouvertes.lu()?.let { lues.ouvertes.etat = EtatChargement.Pret(it.avec(maj)) }
        lues.closes.lu()?.let { lues.closes.etat = EtatChargement.Pret(it.avec(maj)) }
        lues.stock.relire()
        registre()
    }

    /** Effacée au serveur, elle quitte les deux listes ; le code qu'elle retenait redevient libre. */
    fun supprimer(repere: String, demande: Int) {
        if (envoi.enCours) return
        touche = repere
        envoi.lancer(echec = { avis.dire(it.phrase(r), TonAvis.Erreur) }) {
            relireSiEchec(demande) { service.supprimer(demande) }
            vue.refermer(demande)
            lues.ouvertes.lu()?.let { liste -> lues.ouvertes.etat = EtatChargement.Pret(liste.filter { it.id != demande }) }
            lues.closes.lu()?.let { liste -> lues.closes.etat = EtatChargement.Pret(liste.filter { it.id != demande }) }
            lues.stock.relire()
            registre()
            avis.dire(r.getString(R.string.demandes_supprimee))
        }
    }

    /** Celle que le conseil vient de saisir s'ouvre : la traiter est ce qui suit (`DemandesATraiter.svelte`, « saisir »). */
    suspend fun saisir(demande: DemandeSaisieIn) {
        val saisie = service.saisir(demande)
        avis.direApresFermeture(r.getString(R.string.demandes_saisie_enregistree))
        fermerSaisie()
        portee.launch {
            relireLesOuvertes()
            vue.montrer(saisie.id, close = false)
            lues.stock.relire()
        }
    }

    fun fermerSaisie() {
        vue.saisie = false
        envoiDeSaisie.oublier()
        avis.feuilleFermee()
    }

    fun direCopie(libelle: String) = avis.dire(r.getString(R.string.demandes_copie, libelle))

    /** Les deux courriels de la facturation, ou celui du stock, tels qu'ils partiront. */
    suspend fun canaux(depart: Depart): List<ApercuCanal> = when (depart) {
        Depart.Stock -> listOf(service.apercuStock())
        is Depart.Facturation -> coroutineScope {
            val syndic = depart.centimes.takeUnless { depart.sansEnvoi }?.let { async { service.apercuFacturation(depart.demande, it) } }
            val recap = async { service.apercuRecap(depart.demande, depart.centimes) }
            listOfNotNull(syndic?.await(), recap.await())
        }
    }

    /** Relu, puis confirmé : l'envoi part. */
    fun envoyer(depart: Depart, canaux: List<ApercuCanal>) {
        when (depart) {
            // L'aperçu a dit pourquoi rien ne peut partir : il n'y a rien à envoyer.
            Depart.Stock -> if (canaux.none { it.actif }) vue.depart = null else envoiDApercu.lancer(effacer = true) {
                lues.stock.etat = EtatChargement.Pret(service.envoyerStock())
                fermerSur(R.string.stock_envoye)
            }
            is Depart.Facturation -> envoiDApercu.lancer(effacer = true) {
                recevoir(relireSiEchec(depart.demande) { service.facturer(depart.demande, depart.centimes, depart.sansEnvoi) })
                fermerSur(R.string.demandes_fait_terminee)
            }
        }
    }

    private fun fermerSur(annonce: Int) {
        avis.direApresFermeture(r.getString(annonce))
        fermerApercu()
    }

    fun fermerApercu() {
        vue.depart = null
        envoiDApercu.oublier()
        avis.feuilleFermee()
    }

    /** L'entrée en stock enregistrée : le stock est servi, les demandes et la liste des badges se relisent. */
    suspend fun ajouter(entrees: List<EntreeIn>) {
        service.ajouter(entrees).stock?.let { lues.stock.etat = EtatChargement.Pret(it) } ?: lues.stock.relire()
        avis.direApresFermeture(r.getString(R.string.stock_enregistre))
        fermerAjout()
        portee.launch {
            vue.ouverte?.let { relireSurPlace(it) } ?: registre()
            relireLesOuvertes()
        }
    }

    /** Ce qui vient d'entrer sert à toutes celles qui l'attendaient, pas à la seule dépliée. */
    private suspend fun relireLesOuvertes() {
        try {
            lues.ouvertes.etat = EtatChargement.Pret(service.lignes())
        } catch (_: ErreurService) {
            // Le geste est fait ; ce qui était montré reste jusqu'à la prochaine lecture.
        }
    }

    fun fermerAjout() {
        vue.ajout = null
        envoiDAjout.oublier()
        avis.feuilleFermee()
    }

    /** « J'ai reçu des Vigik, les ajouter » ; un stock illisible se relit d'abord. */
    fun ouvrirAjout(type: String) {
        if (lues.stock.etat is EtatChargement.Echec) lues.stock.reessayer()
        vue.ajout = type
    }

    /** Le stock ne se lit pas : l'entrée demandée est abandonnée, sinon sa feuille s'ouvrirait seule à une lecture suivante. */
    fun abandonnerAjout(echec: ErreurService) {
        vue.ajout = null
        avis.dire(echec.phrase(r), TonAvis.Erreur)
    }
}

/** Ce qui est lu ; `null` : pas encore, ou pas pu. */
internal fun <T> Chargeur<T>.lu(): T? = (etat as? EtatChargement.Pret)?.valeur

/** La ligne d'une demande suit son détail — qui la fait compris : une personne sans compte peut en ouvrir un entre-temps. */
private fun List<DemandeLigne>.avec(maj: DemandeDetail) = map { if (it.id == maj.id) maj.enLigne(it) else it }

private fun DemandeDetail.enLigne(avant: DemandeLigne) = avant.copy(
    demandeurNom = demandeurNom, sansCompte = sansCompte, statut = statut, rang = rang, total = total, traiteLe = traiteLe, enAttenteDeStock = enAttenteDeStock,
    etape = etape?.let { nouvelle -> DemandeLigne.Etape.entries.firstOrNull { it.value == nouvelle.value } },
)
