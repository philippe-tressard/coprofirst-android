// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VpnKeyOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.commun.RangeeDefilante
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.ChampRecherche
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Nom
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.TitreDeBloc
import fr.coprofirst.app.commun.acces.LibellesAcces
import fr.coprofirst.app.commun.acces.LigneSousLeBadge
import fr.coprofirst.app.commun.acces.MentionPersonneExterieure
import fr.coprofirst.app.commun.acces.NoteDuConseil
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.cliquable
import fr.coprofirst.app.commun.constats.ConstatServi
import fr.coprofirst.app.commun.constats.ListeDeConstats
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.onglets.BlocPliable
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.ListeDOnglet
import fr.coprofirst.app.commun.onglets.OngletsSurLeSite
import fr.coprofirst.app.commun.onglets.accordeonDOnglet
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet
import fr.coprofirst.app.commun.pieces.AvisOuverture
import fr.coprofirst.app.commun.pieces.rememberOuverture
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.fonctions.espacecs.acces.ActionsDuParc
import fr.coprofirst.app.fonctions.espacecs.acces.FeuillesDuParc
import fr.coprofirst.app.fonctions.espacecs.acces.GestesDUnAcces
import fr.coprofirst.app.fonctions.espacecs.acces.GestesDuParc
import fr.coprofirst.app.fonctions.espacecs.acces.rememberGestesDuParc
import fr.coprofirst.app.fonctions.espacecs.demandes.FeuillesDesDemandes
import fr.coprofirst.app.fonctions.espacecs.demandes.SurDemande
import fr.coprofirst.app.fonctions.espacecs.demandes.demandesATraiter
import fr.coprofirst.app.fonctions.espacecs.demandes.rangs
import fr.coprofirst.app.fonctions.espacecs.demandes.rememberDemandes
import fr.coprofirst.app.fonctions.espacecs.demandes.stockDeBadges
import fr.coprofirst.app.navigation.OngletsDuSite
import kotlinx.coroutines.launch

/**
 * « Badges & télécommandes » (onglet `badges`, `BadgesCopropriete.svelte`), comme l'iOS
 * (`OngletBadgesCS`) : qui détient quoi. Les écarts du parc aux règles de la copropriété en tête
 * (`ConstatsBadges.svelte`), puis la recherche (code, porteur, lot), le type dessous, et le parc,
 * plié par porteur (`PorteurDuParc`, coprofirst#4423) : une ligne chacun, un seul déplié à la fois.
 *
 * Au-dessus, les demandes à traiter et le stock (`fonctions/espacecs/demandes`, #812), que l'iOS n'a pas encore (coprofirst-ios#908).
 *
 * Le conseil enregistre un accès et exporte le parc d'un type sous les réglages de la liste (#855), corrige un accès de sa carte, et
 * l'administrateur supprime celui qui fut saisi par erreur (`fonctions/espacecs/acces`, #821). L'iOS n'en a que la consultation.
 */
@Composable
fun OngletBadges(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceBadgesApi(contexte.session) }
    val chargeur = rememberChargement({ service.parc() }, contexte.actualisation)
    // Deux lectures, deux encarts : l'échec de l'une ne tait pas l'autre, et ne gêne pas le parc.
    val constatsBadges = rememberChargement({ service.constatsBadges() }, contexte.actualisation)
    val constatsTelecommandes = rememberChargement({ service.constatsTelecommandes() }, contexte.actualisation)
    val constats = Constats(constatsBadges.etat.lus(), constatsTelecommandes.etat.lus())
    // Repliés d'abord : un parc qui s'écarte de ses règles ne doit pas cacher le parc (petit écran).
    // L'état vit ici, pas dans l'encart : il survit à une actualisation, qui retire l'encart le temps de relire.
    var badgesOuverts by rememberSaveable { mutableStateOf(false) }
    var telecommandesOuvertes by rememberSaveable { mutableStateOf(false) }
    val ouverts = EncartsOuverts(badgesOuverts, telecommandesOuvertes)
    val etat = rememberSaveable(saver = EtatDuParc.Saver) { EtatDuParc() }
    val charge = (chargeur.etat as? EtatChargement.Pret)?.valeur
    val porteurs = remember(charge, etat.type, etat.recherche, etat.enStock) { charge.orEmpty().filtrer(etat.type, etat.recherche, etat.enStock).parPorteur() }
    val demandes = rememberDemandes(contexte, registre = chargeur::relire)
    val liste = rememberLazyListState()
    val rangs = demandes?.rangs(entete = contexte.entete != null)
    // Le rang de LA demande, pas celui du stock : la première d'une liste vide prend la place du « rien », et rien d'autre ne bouge.
    val aMontrer = demandes?.vue?.aMontrer?.let { rangs?.de(it) }
    LaunchedEffect(aMontrer) {
        val rang = aMontrer ?: return@LaunchedEffect
        liste.scrollToItem(rang)
        demandes?.vue?.aMontrer = null
    }
    val portee = rememberCoroutineScope()
    val ouverture = rememberOuverture(contexte.session)
    AvisOuverture(ouverture, contexte.avis)
    val duParc = rememberGestesDuParc(contexte) { ecrit ->
        listOf(chargeur, constatsBadges, constatsTelecommandes).forEach { it.relire() }
        demandes?.lues?.stock?.relire()
        // Celui qu'on vient d'écrire se retrouve chez son porteur, déplié.
        ecrit?.let { etat.accordeon.ouvrir(listOf(it).parPorteur().first().cle) }
    }
    val sur = SurDemande(contexte.session.installation.nom, contexte.idDuCompte, contexte.droits.administrateur, OngletsDuSite.routes[contexte.page.id]?.get(contexte.onglet.id)?.let { OngletsSurLeSite.lien(it, contexte.session.installation.url) })
    // Le parc croît avec la résidence (deux accès par lot occupé) : une liste paresseuse (#539).
    ListeDOnglet(contexte, espacement = Mise.ecart, etat = liste) {
        if (demandes != null && rangs != null) {
            demandesATraiter(demandes, sur)
            // Une ligne du stock montre les siens dans la liste d'en dessous, seuls (`BadgesCopropriete.svelte`, « voirLeStock »).
            stockDeBadges(demandes) { ligne ->
                etat.montrerLeStock(TypeAcces.entries.firstOrNull { it.code == ligne.type })
                portee.launch { liste.animateScrollToItem(rangs.stock + 1) }
            }
            blocDOnglet("parc") { TitreDeBloc(stringResource(R.string.stock_registre)) }
        }
        chargementDOnglet(chargeur, squelette = { SqueletteParc() }) { parc ->
            if (parc.isEmpty()) {
                blocDOnglet("vide") {
                    EtatVide(
                        stringResource(R.string.espacecs_badges_vide_titre),
                        icone = Icons.Outlined.VpnKeyOff,
                        explication = stringResource(R.string.espacecs_badges_vide_message),
                    )
                }
                blocDOnglet("actions") { ActionsDuParc(duParc, ouverture) }
            } else {
                parc(
                    parc.size, constats, ouverts, { badgesOuverts = it.badges; telecommandesOuvertes = it.telecommandes },
                    etat, porteurs, liste, duParc, stockTenu = demandes != null,
                ) { ActionsDuParc(duParc, ouverture) }
            }
        }
    }
    demandes?.let { FeuillesDesDemandes(it) }
    FeuillesDuParc(charge.orEmpty(), duParc)
}

/** Les écarts du parc lus, ceux des badges puis ceux des télécommandes. */
private data class Constats(val badges: List<ConstatServi>, val telecommandes: List<ConstatServi>)

/** Lequel des deux encarts d'écarts est déplié. */
private data class EncartsOuverts(val badges: Boolean, val telecommandes: Boolean)

/** Ce qui se montre d'une lecture de constats : rien tant qu'elle n'a pas abouti — un échec ne se dit pas « aucun écart ». */
private fun EtatChargement<List<ConstatServi>>.lus(): List<ConstatServi> = (this as? EtatChargement.Pret)?.valeur.orEmpty()

/** `total` : tout le parc, filtré ou non ; `stockTenu` : l'installation tient un stock, et le filtre « Où » se propose. */
private fun LazyListScope.parc(
    total: Int,
    constats: Constats,
    ouverts: EncartsOuverts,
    ouvrir: (EncartsOuverts) -> Unit,
    etat: EtatDuParc,
    porteurs: List<PorteurDuParc>,
    liste: LazyListState,
    duParc: GestesDuParc,
    stockTenu: Boolean,
    actions: @Composable () -> Unit,
) {
    if (constats.badges.isNotEmpty()) {
        blocDOnglet("constats-badges") {
            EncartDeConstats(
                stringResource(R.string.espacecs_badges_ecarts),
                constats.badges,
                TypeAcces.Vigik,
                ouverts.badges,
            ) { ouvrir(ouverts.copy(badges = !ouverts.badges)) }
        }
    }
    if (constats.telecommandes.isNotEmpty()) {
        blocDOnglet("constats-telecommandes") {
            EncartDeConstats(
                stringResource(R.string.espacecs_badges_ecarts_telecommandes),
                constats.telecommandes,
                TypeAcces.Telecommande,
                ouverts.telecommandes,
            ) { ouvrir(ouverts.copy(telecommandes = !ouverts.telecommandes)) }
        }
    }
    blocDOnglet("recherche") {
        ChampRecherche(etat.recherche, { etat.filtrer(recherche = it) }, stringResource(R.string.espacecs_badges_recherche), ReperesEspaceCS.BADGES_RECHERCHE)
    }
    blocDOnglet("types") { FiltreTypes(etat.type) { etat.filtrer(type = it) } }
    if (stockTenu) blocDOnglet("lieux") { FiltreLieux(etat.enStock) { etat.filtrer(enStock = it) } }
    blocDOnglet("actions") { actions() }
    if (porteurs.isEmpty()) {
        blocDOnglet("aucun") {
            Text(stringResource(R.string.espacecs_badges_aucun_resultat), style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)
        }
    }
    lesPorteurs(porteurs, etat, liste, duParc)
    blocDOnglet("compte") {
        val n = porteurs.sumOf { it.acces.size }
        Text(
            if (n == total) {
                pluralStringResource(R.plurals.espacecs_badges_compte, n, FormatsDuSite.nombre(n))
            } else {
                pluralStringResource(R.plurals.espacecs_badges_compte_sur, n, FormatsDuSite.nombre(n), FormatsDuSite.nombre(total))
            },
            style = MaterialTheme.typography.bodySmall,
            color = LocalCouleurs.current.textMuted,
            modifier = Modifier.testTag(ReperesEspaceCS.BADGES_COMPTE),
        )
    }
}

/**
 * Une ligne par porteur ; dépliée, ses badges et ses télécommandes d'un coup, sans second pli par type (« pour tout voir »).
 *
 * Divergence déclarée : l'iOS met les accès DANS la carte de leur porteur ; ici chacun garde la sienne, en retrait dessous. Une carte est
 * un élément de la liste paresseuse, et le stock d'une résidence, tout entier sous « En stock », s'y composerait d'un bloc (#539).
 */
private fun LazyListScope.lesPorteurs(porteurs: List<PorteurDuParc>, etat: EtatDuParc, liste: LazyListState, duParc: GestesDuParc) {
    val blocs = porteurs.map { porteur ->
        BlocPliable(porteur.cle, porteur.acces) { ouvert, basculer -> LigneDePorteur(porteur, ouvert, basculer) }
    }
    accordeonDOnglet(blocs, etat.ouvert(porteurs)?.cle, etat.accordeon, liste, { it.id }) { acces ->
        Box(Modifier.padding(start = RETRAIT)) { CarteAccesDuParc(acces) { GestesDUnAcces(acces, duParc) } }
    }
}

/** Le retrait des accès sous leur porteur. */
private val RETRAIT = 12.dp

@Composable
private fun LigneDePorteur(porteur: PorteurDuParc, ouvert: Boolean, basculer: () -> Unit) {
    val action = stringResource(if (ouvert) R.string.avis_replier else R.string.avis_deplier)
    Carte {
        EnTeteDepliable(ouvert, action, basculer, Modifier.testTag(ReperesEspaceCS.badgesPorteur(porteur.acces.first().id))) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Nom(porteur.nom ?: stringResource(R.string.espacecs_badges_porteur_inconnu), Modifier.semantics { heading() })
                Note(pluralStringResource(R.plurals.espacecs_badges_du_porteur, porteur.acces.size, FormatsDuSite.nombre(porteur.acces.size)))
            }
        }
    }
}

/**
 * Un encart d'écarts (`ConstatsBadges.svelte`), jamais bloquants, replié d'abord comme l'iOS : son
 * titre, puis le nombre de constats ; déplié, les constats servis.
 * Le serveur sert jusqu'à onze constats pour les badges, chacun avec tous ses lots : déplié d'office,
 * l'encart couvrait l'écran d'un petit téléphone avant le premier badge.
 */
@Composable
private fun EncartDeConstats(titre: String, constats: List<ConstatServi>, type: TypeAcces, ouvert: Boolean, basculer: () -> Unit) {
    val action = stringResource(if (ouvert) R.string.espacecs_badges_ecarts_replier else R.string.espacecs_badges_ecarts_deplier)
    Carte(Modifier.testTag(ReperesEspaceCS.badgesEcarts(type))) {
        EnTeteDepliable(ouvert, action, basculer, Modifier.testTag(ReperesEspaceCS.badgesEcartsEntete(type))) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TitreDeBloc(titre)
                Text(
                    pluralStringResource(R.plurals.espacecs_badges_ecarts_compte, constats.size, FormatsDuSite.nombre(constats.size)),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalCouleurs.current.textMuted,
                )
            }
        }
        AnimatedVisibility(ouvert) {
            ListeDeConstats(constats, Modifier.padding(top = 10.dp))
        }
    }
}

/** Le filtre « Type » : Tous, puis les familles du site (`TYPES_ACCES`, généré). */
@Composable
private fun FiltreTypes(type: TypeAcces?, choisir: (TypeAcces?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Libelle(stringResource(R.string.espacecs_badges_type))
        RangeeDefilante {
            Pastille(stringResource(R.string.espacecs_badges_tous), retenue = type == null) { choisir(null) }
            TypeAcces.entries.forEach { option ->
                Pastille(option.libelle, retenue = type == option, Modifier.testTag(ReperesEspaceCS.badgesType(option.code))) {
                    choisir(if (type == option) null else option)
                }
            }
        }
    }
}

/** Le filtre « Où » du site : le stock est dans la liste, avec les badges remis. */
@Composable
private fun FiltreLieux(enStock: Boolean, choisir: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Libelle(stringResource(R.string.fiches_ou))
        RangeeDefilante {
            Pastille(stringResource(R.string.stock_partout), retenue = !enStock) { choisir(false) }
            Pastille(stringResource(R.string.stock_en_stock), retenue = enStock, Modifier.testTag(ReperesEspaceCS.BADGES_EN_STOCK)) { choisir(!enStock) }
        }
    }
}

/**
 * Un accès du parc : son code, son type et son état, puis qui le porte (un prestataire se dit, une
 * personne extérieure aussi), pour quel lot, ce qu'il ouvre (une exception du conseil se dit), et le commentaire du conseil.
 * Une fiche du conseil (#661) montre la même carte, ses `porteurs` — un par un, chacun avec le geste qui ouvre sa fiche
 * (#666) — et son lot (`ouvrirLot`) y menant ; sans geste, le nom seul. `gestes` : ce que le conseil en fait, au pied de la carte.
 */
@Composable
internal fun CarteAccesDuParc(
    acces: AccesDuParc,
    porteurs: List<Pair<String, (() -> Unit)?>> = listOf(acces.porteurNom to null),
    ouvrirLot: (() -> Unit)? = null,
    gestes: (@Composable () -> Unit)? = null,
) {
    val c = LocalCouleurs.current
    Carte(Modifier.testTag(ReperesEspaceCS.badge(acces.id))) {
        Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(acces.code, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = c.text)
                Text(acces.typeLu, style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
                PastilleTeinte(LibellesAcces.statutAcces(acces.statut), compacte = true)
            }
            if (acces.porteurNom.isNotEmpty()) {
                val icone = if (acces.prestataire) Icons.Outlined.Handyman else Icons.Outlined.Person
                // « Sans compte » en pastille grise après le nom (`TableParcAcces.svelte`, #593) ; à la ligne si le nom est long.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    porteurs.forEach { (nom, ouvrir) -> LigneQuiOuvre(icone, nom, c.text, ouvrir) }
                    if (acces.porteurSansCompte) PastilleTeinte(stringResource(R.string.espacecs_badges_sans_compte), "badge-gray", compacte = true)
                    // L'entreprise qui le détient, ni lot ni compte (`TableParcAcces.svelte`, #607).
                    if (acces.prestataire) PastilleTeinte(stringResource(R.string.espacecs_badges_prestataire), "badge-gray", compacte = true)
                }
            }
            // La personne extérieure à qui le lot l'a confié, dans la colonne Porteur du site (#3777).
            acces.personneExterieure?.let { MentionPersonneExterieure(it) }
            acces.lotLibelle?.let { LigneQuiOuvre(Icons.Outlined.Home, it, c.textMuted, ouvrirLot) }
            if (acces.lieu != null || acces.exceptionCs) {
                // Ce qu'il ouvre, puis l'exception décidée par le conseil : il s'écarte exprès de la règle (`TableParcAcces.svelte`).
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    acces.lieu?.let { LigneSousLeBadge(Icons.Outlined.MeetingRoom, it, c.textMuted) }
                    if (acces.exceptionCs) PastilleTeinte(stringResource(R.string.espacecs_badges_exception_cs), "badge-orange", compacte = true)
                }
            }
            if (acces.chezLocataire) {
                // Nommé quand un bail le lui a confié, compte ou non (`PorteurAcces.svelte`, coprofirst#3958).
                val chezLui = acces.locataireNom?.let { stringResource(R.string.espacecs_badges_chez_le_locataire, it) } ?: stringResource(R.string.monlot_chez_locataire)
                Text(chezLui, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
            }
            acces.modifieLe?.let { FormatsDuSite.dateCourte(it) }?.let { quand ->
                // La dernière modification et son auteur, comme la colonne du site (`TableParcAcces.svelte`, coprofirst-ios#719).
                val modification = acces.modifiePar?.let { stringResource(R.string.espacecs_badges_modifie_par, quand, it) } ?: stringResource(R.string.monlot_modifie_le, quand)
                Text(modification, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
            }
            // Le commentaire du conseil, lu par lui seul (`TableParcAcces.svelte`) : son icône se dit « Commentaire ».
            acces.commentaire?.let {
                LigneSousLeBadge(Icons.AutoMirrored.Outlined.Comment, it, c.textMuted, stringResource(R.string.espacecs_badges_commentaire), Alignment.Top)
            }
            acces.noteOccupant?.let { NoteDuConseil(it) }
        }
        gestes?.invoke()
    }
}

/** Une ligne sous le badge ; `ouvrir` en fait un lien vers la fiche qu'elle nomme. */
@Composable
private fun LigneQuiOuvre(icone: ImageVector, texte: String, couleur: Color, ouvrir: (() -> Unit)?) {
    if (ouvrir == null) return LigneSousLeBadge(icone, texte, couleur)
    val lien = Modifier.heightIn(min = Mise.cible).cliquable(stringResource(R.string.fiches_ouvrir), ouvrir)
    LigneSousLeBadge(icone, AnnotatedString(texte), LocalCouleurs.current.primary, lien)
}

@Composable
private fun SqueletteParc() {
    val exemple = AccesDuParc(
        TypeAcces.Vigik, 0, "0000", stringResource(R.string.squelette_prenom_nom), 0,
        lotLibelle = stringResource(R.string.squelette_lot), statut = "actif",
    )
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) { repeat(3) { LigneDePorteur(PorteurDuParc(exemple.porteurNom, listOf(exemple)), ouvert = false) {} } }
}
