// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.StockOut
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.FeuilleApercu
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.navigation.LienDuSite

/**
 * Les demandes et le stock de l'onglet, au-dessus de la liste des badges (`DemandesEtStock.svelte`, #812) ; `null` sur une installation
 * qui ne traite pas une demande pas à pas. Tout vit ici, au-dessus de la liste paresseuse : une carte qui sort de l'écran ne perd ni sa
 * demande, ni un geste parti. `registre` relit la liste des badges.
 */
@Composable
internal fun rememberDemandes(contexte: ContexteOnglet, registre: () -> Unit): GestesDemandes? {
    val service = remember(contexte.session) { ServiceDemandesApi(contexte.session) }
    return if (service.offertes) rememberDemandes(service, contexte, registre) else null
}

@Composable
private fun rememberDemandes(service: ServiceDemandes, contexte: ContexteOnglet, registre: () -> Unit): GestesDemandes {
    val vue = rememberSaveable(saver = VueDemandes.Saver) { VueDemandes() }
    val relecture = contexte.actualisation
    val ouvertes = rememberChargement({ service.lignes() }, relecture)
    val closes = rememberChargement({ if (vue.closesLues) service.lignes(closes = true) else null }, relecture to vue.closesLues)
    val detail = rememberChargement({ vue.ouverte?.let { service.lire(it) } }, relecture to vue.ouverte)
    val stock = rememberChargement({ service.stock() }, relecture)
    // Une seule tant que ses chargeurs ne changent pas : une neuve à chaque composition la relancerait sans fin.
    val lectures by rememberUpdatedState(remember(ouvertes, closes, detail, stock) { LecturesDemandes(ouvertes, closes, detail, stock) })
    val relireLeRegistre by rememberUpdatedState(registre)
    val envoi = rememberEnvoi()
    val envoiDApercu = rememberEnvoi()
    val envoiDAjout = rememberEnvoi()
    val envoiDeSaisie = rememberEnvoi()
    val portee = rememberCoroutineScope()
    val ressources = LocalResources.current
    val gestes = remember(service, vue, envoi, envoiDApercu, envoiDAjout, envoiDeSaisie, contexte.avis, ressources, portee) {
        GestesDemandes(service, vue, envoi, envoiDApercu, envoiDAjout, envoiDeSaisie, contexte.avis, ressources, { lectures }, portee) { relireLeRegistre() }
    }
    MontrerLaDemandeVisee(contexte, gestes)
    return gestes
}

/** L'alerte, la cloche ou « Traiter » mènent à UNE demande : elle s'ouvre, dans les closes si elle l'est. */
@Composable
private fun MontrerLaDemandeVisee(contexte: ContexteOnglet, gestes: GestesDemandes) {
    val visee = LienDuSite.demandeVisee(contexte.cible ?: contexte.vise?.sous) ?: return
    var montree by rememberSaveable(visee) { mutableStateOf(false) }
    val ressources = LocalResources.current
    val ouvertes = gestes.lues.ouvertes.lu()
    val closes = gestes.lues.closes.lu()
    val echec = (gestes.lues.closes.etat as? EtatChargement.Echec)?.erreur
    LaunchedEffect(visee, ouvertes != null, closes != null, echec) {
        if (montree || ouvertes == null) return@LaunchedEffect
        if (ouvertes.none { it.id == visee }) {
            if (closes == null) {
                gestes.vue.closesLues = true
                // Pas « montrée » : relues, elles l'ouvriront.
                echec?.let { contexte.avis.dire(it.phrase(ressources), TonAvis.Erreur) }
                return@LaunchedEffect
            }
            montree = true
            if (closes.none { it.id == visee }) contexte.avis.dire(ressources.getString(R.string.demandes_disparue), TonAvis.Erreur) else gestes.vue.montrer(visee, close = true)
            return@LaunchedEffect
        }
        montree = true
        gestes.vue.montrer(visee, close = false)
    }
}

/** Le stock sur lequel la feuille s'est ouverte, d'un écran recréé à l'autre : des compteurs. Illisible (gardé par une autre version de l'app), il se relit. */
internal val STOCK_GARDE = Saver<StockOut?, String>(
    save = { stock -> stock?.let { Serializer.kotlinxSerializationJson.encodeToString(StockOut.serializer(), it) } },
    restore = { garde -> runCatching { Serializer.kotlinxSerializationJson.decodeFromString(StockOut.serializer(), garde) }.getOrNull() },
)

/** Les feuilles qui s'ouvrent d'ici : la saisie d'une demande, l'envoi qu'on relit, et l'entrée en stock. */
@Composable
internal fun FeuillesDesDemandes(gestes: GestesDemandes) {
    gestes.depart?.let { depart ->
        val canaux = rememberChargement({ gestes.canaux(depart) }, depart)
        val sansEnvoi = if (depart is Depart.Stock) R.string.mesure_fermer else R.string.demandes_terminer
        FeuilleApercu(canaux, gestes.envoiDApercu, sansEnvoi, ReperesDemandes.APERCU, gestes::fermerApercu) { gestes.envoyer(depart, it) }
    }
    if (gestes.vue.saisie) FeuilleSaisieDemande(gestes)
    val ajout = gestes.vue.ajout ?: return
    // Un stock pas encore lu n'a pas de cases : la feuille s'ouvre avec lui, puis le garde, l'écran recréé
    // compris : ni une relecture, ni une panne après une rotation n'emportent les codes saisis.
    val stock = gestes.lues.stock.etat
    var retenu by rememberSaveable(ajout, stateSaver = STOCK_GARDE) { mutableStateOf(null) }
    LaunchedEffect(ajout, stock) {
        if (retenu == null) when (stock) {
            is EtatChargement.Pret -> retenu = stock.valeur
            is EtatChargement.Echec -> gestes.abandonnerAjout(stock.erreur)
            EtatChargement.EnCours -> Unit
        }
    }
    retenu?.let { FeuilleAjoutStock(it, ajout, gestes) }
}

/** Où sont les blocs de l'onglet : `entete`, la barre d'onglets et le descriptif, quand la liste les porte. */
internal fun GestesDemandes.rangs(entete: Boolean) = RangsDesDemandes(if (entete) 1 else 0, lues.ouvertes.lu(), lues.closes.lu(), vue.closes)
