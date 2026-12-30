// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.largeurDeLecture
import fr.coprofirst.app.commun.Actualisable
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.audience.PageVue
import fr.coprofirst.app.commun.texte.TexteDuSite
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.navigation.OngletDuSite
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.audience.CheminDuSite

/**
 * Le CADRE d'une page à onglets, comme `CadreAOnglets` de l'iOS — barre d'onglets dans
 * l'ordre du site, descriptif de l'onglet, défilement, « tirer pour actualiser », avis
 * éphémère — et l'onglet choisi, que la table de la page inscrit (`PageAOnglets.ecrans`).
 * Écrit une fois : l'Espace CS et le Paramétrage le partagent. Le titre est celui de la
 * barre du haut (`EcranResidence`) : le cadre n'en pose pas.
 * ```
 * @Composable
 * fun EcranEspaceCS(contexte: ContexteDeMenu) = CadreAOnglets(
 *     contexte,
 *     PageAOnglets("espace-cs", mapOf("validations" to { OngletComptesCS(it) }), R.string.espacecs_reserve),
 * )
 * ```
 * Une page réservée (`PagesOuvertes`) le redit si on l'atteint autrement que par la barre :
 * « page réservée », avec la phrase de la page ; le serveur, lui, refuse chaque route à qui
 * n'a pas le rôle.
 */
@Composable
fun CadreAOnglets(contexte: ContexteDeMenu, page: PageAOnglets) {
    val surLeSite = OngletDuSite(OngletsSurLeSite.ID, stringResource(R.string.onglets_sur_le_site), null, true)
    val onglets = remember(page, contexte.droits, surLeSite, contexte.session) {
        OngletsDeLaPage(page.id, page.ecrans.keys, page.renvoieAuSite, contexte.droits, surLeSite, page.absents(contexte.session.installation))
    }
    // La porte peut viser un onglet (`Destination.Page.onglet`, #657) : la page s'ouvre sur lui.
    var choisi by rememberSaveable(page.id, contexte.ongletVise) { mutableStateOf(contexte.ongletVise) }
    // Les onglets ouverts l'un par l'autre (`ContexteOnglet.visiter`, #660), le dernier au-dessus.
    var visites by rememberSaveable(page.id, contexte.ongletVise) { mutableStateOf<List<VisiteDOnglet>>(emptyList()) }
    val visite = visites.lastOrNull()
    val actif = onglets.actif(visite?.onglet ?: choisi?.onglet)
    val fond = Modifier.fillMaxSize().background(LocalCouleurs.current.bg)
    if (actif == null) {
        Column(fond.testTag(ReperesOnglets.RESERVEE), verticalArrangement = Arrangement.Center) {
            EtatVide(contexte.page.titre, icone = Icons.Outlined.Shield, explication = stringResource(page.reserve))
        }
        return
    }
    // L'onglet vu se mesure comme sur le site (`trackTabView`) ; « Sur le site » n'en est pas un.
    PageVue(actif.id.takeIf { it != OngletsSurLeSite.ID }?.let { CheminDuSite.onglet(it, contexte.page.route) })
    val etats = rememberSaveableStateHolder()
    fun quitter(reste: Int) {
        (visites.size downTo reste + 1).forEach { etats.removeState(it) }
        visites = visites.take(reste)
    }
    BackHandler(enabled = visite != null) { quitter(visites.size - 1) }
    val visiter = { onglet: String, cible: String ->
        if (onglets.barre.any { it.id == onglet }) visites = visites + VisiteDOnglet(onglet, cible)
    }
    // Chaque visite garde son état tant qu'une autre est au-dessus : revenir retrouve l'onglet tel qu'on l'a laissé.
    etats.SaveableStateProvider(visites.size) {
        Contenu(contexte, page, onglets, actif, fond, Visite(visite?.cible, visiter, choisi.takeIf { visite == null })) {
            quitter(0)
            if (it != choisi?.onglet) choisi = OngletVise(it)
        }
    }
}

/** Ce que l'onglet affiché reçoit d'un autre, de quoi en ouvrir un, et ce que la porte y vise. */
private class Visite(val cible: String?, val visiter: (String, String) -> Unit, val vise: OngletVise?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Contenu(
    contexte: ContexteDeMenu,
    page: PageAOnglets,
    onglets: OngletsDeLaPage,
    actif: OngletDuSite,
    modifier: Modifier,
    visite: Visite,
    choisir: (String) -> Unit,
) {
    val avis = remember { AvisDuGeste() }
    var actualisation by rememberSaveable { mutableIntStateOf(0) }
    // Relu : un descriptif qui promet un geste resté au site se tait (#418).
    val descriptif = DescriptifsRelus.affiche(page.id, actif.id)
        ?: stringResource(R.string.onglets_sur_le_site_descriptif).takeIf { actif.id == OngletsSurLeSite.ID }
    AvisEphemere(avis, modifier) {
        Actualisable(enCours = false, actualiser = { actualisation += 1 }, modifier = Modifier.fillMaxSize()) {
            if (actif.id in page.enListe) {
                // L'onglet porte sa liste paresseuse, ouverte par la barre et le descriptif (#539).
                val entete = @Composable { EnteteDeListe(onglets.barre, actif.id, descriptif, choisir) }
                Onglet(contexte, page, onglets, actif, visite, avis, actualisation, entete)
            } else {
                Defilant(contexte, page, onglets, actif, visite, avis, actualisation, descriptif, choisir)
            }
        }
    }
}

/** Le chemin ordinaire : le cadre fait défiler la barre, le descriptif et l'onglet. */
@Composable
private fun Defilant(
    contexte: ContexteDeMenu,
    page: PageAOnglets,
    onglets: OngletsDeLaPage,
    actif: OngletDuSite,
    visite: Visite,
    avis: AvisDuGeste,
    actualisation: Int,
    descriptif: String?,
    choisir: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.largeurDeLecture().fillMaxWidth().padding(bottom = 32.dp)) {
            BarreOnglets(onglets.barre, actif.id, marges = PaddingValues(horizontal = Mise.marge), choisir = choisir)
            Column(
                Modifier.padding(horizontal = Mise.marge).padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (descriptif != null) Descriptif(descriptif)
                Crossfade(actif, animationSpec = tween(DUREE_TRANSITION_MS), label = "onglet") { onglet ->
                    Onglet(contexte, page, onglets, onglet, visite, avis, actualisation)
                }
            }
        }
    }
}

/** La barre et le descriptif d'un onglet qui porte sa liste paresseuse (`ListeDOnglet`) ; Mes lots & accès les pose aussi (#696). */
@Composable
internal fun EnteteDeListe(onglets: List<OngletDuSite>, actif: String, descriptif: String?, choisir: (String) -> Unit) {
    Column {
        BarreOnglets(onglets, actif, marges = PaddingValues(horizontal = Mise.marge), choisir = choisir)
        // 16 dp sous le descriptif, 12 sous la barre seule : `ListeDOnglet` pose les 12 communs.
        if (descriptif != null) Descriptif(descriptif, Modifier.padding(horizontal = Mise.marge).padding(top = 12.dp, bottom = 4.dp))
    }
}

@Composable
private fun Descriptif(texte: String, modifier: Modifier = Modifier) {
    Text(TexteDuSite.apercu(texte), modifier, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)
}

@Composable
private fun Onglet(
    contexte: ContexteDeMenu,
    page: PageAOnglets,
    onglets: OngletsDeLaPage,
    onglet: OngletDuSite,
    visite: Visite,
    avis: AvisDuGeste,
    actualisation: Int,
    entete: (@Composable () -> Unit)? = null,
) {
    val ecran = page.ecrans[onglet.id]
    when {
        onglet.id == OngletsSurLeSite.ID ->
            OngletSurLeSite(onglets.ailleurs, page.descriptifs, page.routes, contexte.session.installation.url, page.chemins, contexte.ouvrir)
        ecran != null ->
            ecran(
                ContexteOnglet(
                    contexte.page, onglet, contexte.session, contexte.droits, avis, actualisation, contexte.barre, contexte.ouvrir, contexte.relireDroits,
                    contexte.idDuCompte, entete, visite.cible, visite.visiter,
                    visite.vise?.takeIf { it.onglet == onglet.id },
                ),
            )
        else -> OngletBientot(onglet)
    }
}

private const val DUREE_TRANSITION_MS = 220
