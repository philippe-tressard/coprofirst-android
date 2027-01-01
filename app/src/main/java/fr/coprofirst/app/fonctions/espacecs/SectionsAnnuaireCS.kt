// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.annuaire.Annuaire
import fr.coprofirst.app.commun.annuaire.CarteContact
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.annuaire.Medaille
import fr.coprofirst.app.commun.annuaire.medaillonsDuConseil
import fr.coprofirst.app.commun.annuaire.medaillonsDuSyndic
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.launch

/** Ce que les deux sections partagent : le service, la session (photos), et comment dire un geste. */
internal class GestesAnnuaire(
    val service: ServiceAnnuaireCS,
    val session: SessionOuverte,
    val echouer: (ErreurService) -> Unit,
    /** Une phrase d'avis ; `apresFeuille` : dite par une feuille, elle attend sa fermeture. */
    val dire: (String, apresFeuille: Boolean) -> Unit,
    val feuilleFermee: () -> Unit,
    /** Un geste sans feuille n'a pas été enregistré : sa phrase, qui porte le motif du serveur. */
    val avertir: (String) -> Unit,
)

/** Ce qu'une section ouvre : son en-tête, une fiche (son rang ; `null` pour une neuve). */
private sealed interface Ouverte {
    data object Entete : Ouverte
    data class Fiche(val rang: Int?) : Ouverte
}

/** Ce que le contenu d'une section reçoit : la composition lue, et comment l'ouvrir ou la changer. */
private class SectionOuverte<S>(
    val lue: S,
    val ouvrirEntete: () -> Unit,
    val ouvrirFiche: (rang: Int?) -> Unit,
    val retirer: (rang: Int) -> Unit,
    /**
     * Enregistrer un ordre changé : réussi, il ne se dit pas ; sinon, l'ordre affiché reste celui du serveur, et cela se dit
     * (coprofirst#4408, #825). Divergence déclarée : « il le sera avec la fiche » n'a pas d'objet ici — une fiche se saisit dans sa
     * feuille, aucune n'attend d'être confirmée quand on déplace.
     */
    val ordonner: (S) -> Unit,
)

/**
 * Une section éditable de l'annuaire (#541) : son intertitre, sa composition chargée, son
 * en-tête et ses fiches ouverts en feuille, le retrait confirmé. Chaque enregistrement envoie la
 * composition ENTIÈRE ; l'écran montre ce que le serveur a retenu. `enregistree` : la phrase qui
 * le dit ; une fiche enregistrée se dit par son nom servi.
 */
@Composable
private fun <S, M> SectionEditable(
    titre: Int,
    repere: String,
    gestes: GestesAnnuaire,
    actualisation: Int,
    charger: suspend () -> S,
    enregistrerAuServeur: suspend (S) -> S,
    enregistree: Int,
    membres: (S) -> List<M>,
    avecMembres: (S, List<M>) -> S,
    nomAffiche: (M) -> String,
    feuilleEntete: @Composable (S, fermer: () -> Unit, enregistrer: suspend (S) -> Unit) -> Unit,
    feuilleFiche: @Composable (M?, fermer: () -> Unit, enregistrer: suspend (M) -> M) -> Unit,
    contenu: @Composable (SectionOuverte<S>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
        Intertitre(stringResource(titre), ecartAuDessus = 0.dp)
        Chargement(charger = charger, cle = actualisation, squelette = { SqueletteSection() }) { lu, _ ->
            var section by remember(lu) { mutableStateOf(lu) }
            var ouverte by remember { mutableStateOf<Ouverte?>(null) }
            var aRetirer by remember { mutableStateOf<Int?>(null) }
            val portee = rememberCoroutineScope()
            val ressources = LocalResources.current

            suspend fun enregistrer(nouvelle: S): S = enregistrerAuServeur(nouvelle).also { section = it }
            fun geste(nouvelle: S) = portee.launch {
                try {
                    enregistrer(nouvelle)
                    gestes.dire(ressources.getString(enregistree), false)
                } catch (e: ErreurService) {
                    gestes.echouer(e)
                }
            }
            fun ordonner(nouvelle: S) = portee.launch {
                try {
                    enregistrer(nouvelle)
                } catch (e: ErreurService) {
                    gestes.avertir(ressources.getString(R.string.espacecs_annuaire_ordre_refuse, e.phrase(ressources)))
                }
            }
            Column(Modifier.testTag(repere), verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
                contenu(SectionOuverte(section, { ouverte = Ouverte.Entete }, { ouverte = Ouverte.Fiche(it) }, { aRetirer = it }, ::ordonner))
            }
            val fermer = {
                ouverte = null
                gestes.feuilleFermee()
            }
            when (val o = ouverte) {
                Ouverte.Entete -> feuilleEntete(section, fermer) { nouvelle ->
                    enregistrer(nouvelle)
                    gestes.dire(ressources.getString(enregistree), true)
                }
                is Ouverte.Fiche -> feuilleFiche(o.rang?.let { membres(section)[it] }, fermer) { membre ->
                    val liste = membres(section).toMutableList().apply { if (o.rang != null) set(o.rang, membre) else add(membre) }
                    val retenu = retenue(membres(enregistrer(avecMembres(section, liste))), o.rang) ?: membre
                    // Une fiche neuve a pris sa place : si elle reste ouverte, l'enregistrer encore ne la recrée pas.
                    if (o.rang == null) ouverte = Ouverte.Fiche(membres(section).lastIndex)
                    gestes.dire(ressources.getString(R.string.espacecs_annuaire_enregistre, nomAffiche(retenu)), true)
                    retenu
                }
                null -> Unit
            }
            aRetirer?.let { rang ->
                ConfirmationRetrait({ aRetirer = null }) { geste(avecMembres(section, membres(section).filterIndexed { i, _ -> i != rang })) }
            }
        }
    }
}

/** « Conseil Syndical » : l'AG et la communauté WhatsApp, puis une carte par membre. */
@Composable
internal fun SectionConseilCS(gestes: GestesAnnuaire, actualisation: Int) = SectionEditable(
    R.string.annuaire_conseil, ReperesEspaceCS.ANNUAIRE_CONSEIL, gestes, actualisation,
    charger = { gestes.service.conseil() },
    enregistrerAuServeur = { gestes.service.enregistrer(it) },
    enregistree = R.string.espacecs_annuaire_conseil_enregistre,
    membres = ConseilCS::membres,
    avecMembres = { conseil, membres -> conseil.copy(membres = membres) },
    nomAffiche = MembreConseil::nomAffiche,
    feuilleEntete = { conseil, fermer, enregistrer -> FeuilleEnteteConseil(conseil, fermer, enregistrer) },
    feuilleFiche = { membre, fermer, enregistrer ->
        FeuilleMembreConseil(
            membre ?: MembreConseil(),
            rapprocher = gestes.service::rapprochement,
            session = gestes.session,
            fermer = fermer,
            enregistrer,
        )
    },
) { s ->
    val conseil = s.lue
    val c = LocalCouleurs.current
    val site = gestes.session.installation.nom
    EnteteFiche(ReperesEspaceCS.ANNUAIRE_CONSEIL_MODIFIER, s.ouvrirEntete) {
        Text(texteAg(conseil.agAnnee, conseil.agDate), style = MaterialTheme.typography.bodyMedium, color = c.text)
        LienSortant(stringResource(R.string.annuaire_whatsapp), conseil.whatsappUrl)
    }
    if (conseil.membres.isEmpty()) {
        Text(stringResource(R.string.annuaire_aucun_membre), style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
    }
    conseil.membres.forEachIndexed { rang, membre ->
        val logement = listOfNotNull(membre.batimentNom?.let { stringResource(R.string.annuaire_bat, it) }, membre.etageLibelle)
        FicheAnnuaireCS(
            membre.enCarte, medaillonsDuConseil(membre.enCarte, site), false, gestes.session, ReperesEspaceCS.annuaireConseil(rang),
            listOf(
                GesteFiche(R.string.espacecs_modifier, Icons.Outlined.Edit) { s.ouvrirFiche(rang) },
                GesteFiche(R.string.espacecs_supprimer, Icons.Outlined.Delete, destructif = true) { s.retirer(rang) },
            ),
        ) {
            if (logement.isNotEmpty()) {
                Text(logement.joinToString(Separateur.point), style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
            }
            if (membre.userId != null) InscritLie()
        }
    }
    BoutonAjout(R.string.espacecs_annuaire_nouveau_membre_cs, ReperesEspaceCS.ANNUAIRE_CONSEIL_AJOUTER) { s.ouvrirFiche(null) }
}

/** « Syndic » : le cabinet, son adresse et son espace client, puis ses interlocuteurs dans l'ordre choisi. */
@Composable
internal fun SectionSyndicCS(gestes: GestesAnnuaire, actualisation: Int) = SectionEditable(
    R.string.annuaire_syndic, ReperesEspaceCS.ANNUAIRE_SYNDIC, gestes, actualisation,
    charger = { gestes.service.syndic() },
    enregistrerAuServeur = { gestes.service.enregistrer(it) },
    enregistree = R.string.espacecs_annuaire_syndic_enregistre,
    membres = SyndicCS::membres,
    avecMembres = { syndic, membres -> syndic.copy(membres = membres) },
    nomAffiche = MembreSyndic::nomAffiche,
    feuilleEntete = { syndic, fermer, enregistrer -> FeuilleEnteteSyndic(syndic, fermer, enregistrer) },
    feuilleFiche = { membre, fermer, enregistrer ->
        FeuilleMembreSyndic(
            membre ?: MembreSyndic(),
            rapprocher = { gestes.service.rapprochement(it.copy(localiser = false)) },
            session = gestes.session,
            fermer = fermer,
            enregistrer,
        )
    },
) { s ->
    val syndic = s.lue
    val c = LocalCouleurs.current
    EnteteFiche(ReperesEspaceCS.ANNUAIRE_SYNDIC_MODIFIER, s.ouvrirEntete) {
        Text(
            syndic.nomSyndic ?: stringResource(R.string.espacecs_annuaire_nom_syndic_absent),
            style = MaterialTheme.typography.titleMedium,
            color = c.text,
        )
        syndic.adresse?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.textMuted) }
        LienSortant(stringResource(R.string.annuaire_espace_client), syndic.siteWeb)
    }
    if (syndic.membres.isEmpty()) {
        Text(stringResource(R.string.annuaire_aucun_contact), style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
    }
    val total = syndic.membres.size
    syndic.membres.forEachIndexed { rang, membre ->
        val gestesFiche = buildList {
            add(GesteFiche(R.string.espacecs_modifier, Icons.Outlined.Edit) { s.ouvrirFiche(rang) })
            if (rang > 0) add(GesteFiche(R.string.espacecs_annuaire_monter, Icons.Outlined.ArrowUpward) { s.ordonner(syndic.deplace(rang, -1)) })
            if (rang < total - 1) add(GesteFiche(R.string.espacecs_annuaire_descendre, Icons.Outlined.ArrowDownward) { s.ordonner(syndic.deplace(rang, 1)) })
            add(GesteFiche(R.string.espacecs_supprimer, Icons.Outlined.Delete, destructif = true) { s.retirer(rang) })
        }
        FicheAnnuaireCS(
            membre.enCarte, medaillonsDuSyndic(membre.enCarte), membre.estPrincipal, gestes.session,
            ReperesEspaceCS.annuaireSyndic(rang), gestesFiche,
        ) {
            membre.fonction?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.textMuted) }
            Coordonnees(membre.enCarte)
        }
    }
    BoutonAjout(R.string.espacecs_annuaire_nouveau_membre_syndic, ReperesEspaceCS.ANNUAIRE_SYNDIC_AJOUTER) { s.ouvrirFiche(null) }
}

/**
 * La fiche telle que le serveur l'a enregistrée — avec son nom affiché SERVI : la même
 * place, ou la dernière pour une fiche ajoutée ; `null` si elle n'y est pas.
 */
internal fun <M> retenue(membres: List<M>, rang: Int?): M? = membres.getOrNull(rang ?: membres.lastIndex)

/** « AG 2026 · 12/06/2026 », ou ce qui manque. */
@Composable
private fun texteAg(annee: Int?, date: String?): String {
    val debut = annee?.let { stringResource(R.string.espacecs_annuaire_ag, it.toString()) }
        ?: stringResource(R.string.espacecs_annuaire_ag_absente)
    return FormatsDuSite.lire(date)?.let { "$debut${Separateur.point}${FormatsDuSite.dateCourte(it)}" } ?: debut
}

/** Un geste du menu d'une fiche. */
internal class GesteFiche(val libelle: Int, val icone: ImageVector, val destructif: Boolean = false, val faire: () -> Unit)

/** Une fiche : la carte de l'annuaire, et ses gestes dans un menu « … ». */
@Composable
private fun FicheAnnuaireCS(
    personne: Annuaire.Membre,
    medaillons: List<Medaille>,
    principal: Boolean,
    session: SessionOuverte,
    repere: String,
    gestes: List<GesteFiche>,
    detail: @Composable () -> Unit,
) {
    var deplie by remember { mutableStateOf(false) }
    val c = LocalCouleurs.current
    Box(Modifier.testTag(repere)) {
        CarteContact(personne, medaillons, session, principal) { detail() }
        Box(Modifier.align(Alignment.TopEnd)) {
            IconButton(onClick = { deplie = true }, modifier = Modifier.testTag("$repere.gestes")) {
                Icon(Icons.Outlined.MoreHoriz, contentDescription = stringResource(R.string.espacecs_annuaire_gestes, personne.nomComplet), tint = c.primary)
            }
            DropdownMenu(expanded = deplie, onDismissRequest = { deplie = false }) {
                gestes.forEach { g ->
                    val teinte = if (g.destructif) c.danger else c.text
                    DropdownMenuItem(
                        text = { Text(stringResource(g.libelle), color = teinte) },
                        leadingIcon = { Icon(g.icone, contentDescription = null, tint = teinte) },
                        onClick = {
                            deplie = false
                            g.faire()
                        },
                        modifier = Modifier.testTag("$repere.${g.libelle.repereGeste()}"),
                    )
                }
            }
        }
    }
}

/** Le repère d'un geste du menu, comme ceux de l'iOS. */
private fun Int.repereGeste(): String = when (this) {
    R.string.espacecs_modifier -> "modifier"
    R.string.espacecs_annuaire_monter -> "monter"
    R.string.espacecs_annuaire_descendre -> "descendre"
    else -> "supprimer"
}
