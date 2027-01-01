// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.commun.RangeeDefilante
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.apercu.NomDeLaSaisie
import fr.coprofirst.app.commun.apercu.ServiceNomsApi
import fr.coprofirst.app.session.SessionOuverte

/**
 * Un membre du conseil, comme l'iOS (`FeuilleMembreConseil`) : sa civilité, son prénom, son
 * nom — et, dès la frappe, l'inscrit de ce prénom et de ce nom et le logement que le SERVEUR y
 * rapproche, comme le site les montre. Le logement trouvé remplace l'ancien ; un lien déjà
 * enregistré reste.
 */
@Composable
internal fun FeuilleMembreConseil(
    membre: MembreConseil,
    rapprocher: suspend (QuestionRapprochement) -> Rapprochement,
    session: SessionOuverte,
    fermer: () -> Unit,
    enregistrer: suspend (MembreConseil) -> MembreConseil,
) {
    var fiche by remember { mutableStateOf(membre) }
    FeuilleMembre(
        R.string.espacecs_annuaire_nouveau_membre_cs, ReperesEspaceCS.FEUILLE_MEMBRE_CONSEIL, membre.identite, rapprocher, session, fermer,
        enregistrer = { enregistrer(fiche.copy(identite = it)).identite },
        batiment = fiche.batimentNom,
        loger = { trouve ->
            if (trouve.batimentId != null || trouve.etage != null) {
                fiche = fiche.copy(batimentId = trouve.batimentId, batimentNom = trouve.batimentNom, etage = trouve.etage, etageLibelle = trouve.etageLibelle)
            }
        },
    )
}

/**
 * Un interlocuteur du syndic, comme l'iOS (`FeuilleMembreSyndic`) : civilité, prénom, nom,
 * fonction, courriel et numéros — un champ par numéro. Il se lie à un inscrit, sans logement.
 */
@Composable
internal fun FeuilleMembreSyndic(
    membre: MembreSyndic,
    rapprocher: suspend (QuestionRapprochement) -> Rapprochement,
    session: SessionOuverte,
    fermer: () -> Unit,
    enregistrer: suspend (MembreSyndic) -> MembreSyndic,
) {
    var fiche by remember { mutableStateOf(membre) }
    val telephones = remember { mutableStateListOf(*AnnuaireCS.champsTelephone(membre.telephones).toTypedArray()) }
    FeuilleMembre(
        R.string.espacecs_annuaire_nouveau_membre_syndic, ReperesEspaceCS.FEUILLE_MEMBRE_SYNDIC, membre.identite, rapprocher, session, fermer,
        enregistrer = { enregistrer(fiche.copy(identite = it).copy(telephones = telephones.map(String::trim).filter(String::isNotEmpty))).identite },
    ) {
        Champ(fiche.fonction.orEmpty(), { fiche = fiche.copy(fonction = it) }, R.string.espacecs_annuaire_fonction, R.string.espacecs_annuaire_fonction_indication)
        Champ(fiche.email.orEmpty(), { fiche = fiche.copy(email = it.trim()) }, R.string.espacecs_annuaire_email, R.string.espacecs_annuaire_email, KeyboardType.Email)
        Libelle(stringResource(if (telephones.size > 1) R.string.espacecs_annuaire_telephones else R.string.espacecs_annuaire_telephone))
        telephones.forEachIndexed { rang, numero ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = numero,
                    onValueChange = { telephones[rang] = it },
                    placeholder = { Text(stringResource(R.string.espacecs_annuaire_telephone_indication)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f),
                )
                if (telephones.size > 1) {
                    IconButton(onClick = { telephones.removeAt(rang) }) {
                        Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = stringResource(R.string.espacecs_annuaire_retirer_numero), tint = LocalCouleurs.current.danger)
                    }
                }
            }
        }
        TextButton(onClick = { telephones.add("") }, modifier = Modifier.heightIn(min = Mise.cible)) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.espacecs_annuaire_ajouter_telephone))
        }
    }
}

/**
 * Ce que toute fiche a en commun : la civilité, le prénom et le nom, le lien à un inscrit — demandé à la frappe, confirmé s'il ne
 * ressemble plus à la fiche (#825) — puis ses champs propres. `loger` : ce que le NOM saisi dit du logement (conseil).
 */
@Composable
private fun FeuilleMembre(
    @StringRes nouveau: Int,
    repere: String,
    membre: Identite,
    rapprocher: suspend (QuestionRapprochement) -> Rapprochement,
    session: SessionOuverte,
    fermer: () -> Unit,
    enregistrer: suspend (Identite) -> Identite,
    batiment: String? = null,
    loger: (Rapprochement) -> Unit = {},
    champs: @Composable ColumnScope.() -> Unit = {},
) {
    // Une fiche neuve qui reste ouverte après son enregistrement ne change pas de titre sous les yeux.
    val titre = remember { if (membre.id == null) nouveau else R.string.espacecs_annuaire_fiche }
    var fiche by remember { mutableStateOf(membre) }
    val lien = remember { LienDeLaFiche(RapprochementEnSaisie.ouverte(membre, session), rapprocher, ServiceNomsApi(session)) }
    FeuilleAnnuaire(
        stringResource(titre), repere, fermer,
        envoyer = {
            lien.envoyer(fiche.nomServi) { envoyee ->
                val retenue = enregistrer(fiche.copy(userId = envoyee.lien, lienRetire = envoyee.retire))
                fiche = fiche.copy(id = retenue.id)
                envoyee.enregistree(retenue)
            }
        },
        complete = AnnuaireCS.nomme(fiche.prenom, fiche.nom),
    ) { enCours ->
        ChampsIdentite(fiche.genre, fiche.prenom, fiche.nom, Origine(membre.prenom, membre.nom, membre.nomServi), session, { fiche = fiche.copy(genre = it) }) { prenom, nom ->
            fiche = fiche.copy(prenom = prenom, nom = nom, nomServi = null)
            lien.saisir(prenom.orEmpty(), nom.orEmpty())
        }
        LienEtLogement(lien, batiment, enCours)
        champs()
    }
    ConfirmationDuLien(lien)
    Rapprocher(lien.saisie, rapprocher) { trouve ->
        lien.repondre(trouve)
        loger(trouve)
    }
}

/** Le prénom et le nom d'une fiche à son ouverture, et le nom affiché que le serveur en a servi. */
private data class Origine(val prenom: String?, val nom: String?, val nomServi: String?)

/**
 * Civilité, prénom et nom : les trois champs de toute fiche — puis le nom affiché que le
 * serveur en rend. Le nom servi avec la fiche d'origine ne se redemande pas tant que le
 * prénom et le nom restent les siens.
 */
@Composable
private fun ChampsIdentite(
    genre: String?,
    prenom: String?,
    nom: String?,
    origine: Origine,
    session: SessionOuverte,
    changerGenre: (String) -> Unit,
    changerNom: (prenom: String?, nom: String?) -> Unit,
) {
    val noms = remember(session) { ServiceNomsApi(session) }
    val retenue = genre ?: AnnuaireCS.civiliteParDefaut
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Libelle(stringResource(R.string.espacecs_annuaire_civilite))
        RangeeDefilante {
            TablesEspaceCS.civilites.forEach { c -> Pastille(c, retenue == c) { changerGenre(c) } }
        }
    }
    Champ(prenom.orEmpty(), { changerNom(it, nom) }, R.string.espacecs_annuaire_prenom, R.string.espacecs_annuaire_prenom, repere = ReperesEspaceCS.FEUILLE_PRENOM)
    Champ(nom.orEmpty(), { changerNom(prenom, it) }, R.string.espacecs_annuaire_nom, R.string.espacecs_annuaire_nom, repere = ReperesEspaceCS.FEUILLE_NOM)
    NomDeLaSaisie(
        prenom, nom, noms, ReperesEspaceCS.FEUILLE_NOM_AFFICHE,
        connu = origine.nomServi.takeIf { prenom == origine.prenom && nom == origine.nom },
    )
}
