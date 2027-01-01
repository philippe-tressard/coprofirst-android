// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.TexteCourant
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.commun.texte.Separateur

/**
 * « Réapprovisionner » le stock d'un consommable (`FormulaireStock.svelte`, coprofirst#4415) : ce qu'on AJOUTE, jamais le nouveau total —
 * deux personnes qui rangent chacune une boîte s'additionnent. Un compte faux se corrige par « Corriger la fiche ». Une saisie
 * qui ferait dépasser [STOCK_MAX] dit combien on peut encore ajouter : le bouton gris ne l'expliquait pas (#846).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleStock(objet: ObjetRead, gestes: GestesObjet, fermer: () -> Unit) {
    var saisi by rememberSaveable { mutableStateOf("") }
    val reste = STOCK_MAX - objet.quantite
    val ecrit = saisi.toIntOrNull()
    val nombre = ecrit?.takeIf { it in 1..reste }
    val limite = if ((ecrit ?: 0) > reste) stringResource(R.string.materiel_stock_limite, FormatsDuSite.nombre(reste), FormatsDuSite.nombre(STOCK_MAX)) else null
    val envoi = rememberEnvoi()
    FeuilleDeSaisie(envoi, rememberEtatDeFeuille(envoi.enCours), stringResource(R.string.materiel_reapprovisionner), fermer) {
        TexteCourant(objet.libelle + Separateur.point + stringResource(R.string.materiel_en_stock, FormatsDuSite.nombre(objet.quantite)))
        ChampDeFiche(
            saisi, { saisi = it.filter(Char::isDigit).take(STOCK_MAX.toString().length) }, R.string.materiel_combien_ajouter, ReperesMateriel.STOCK_NOMBRE,
            clavier = KeyboardType.Number, erreur = limite,
        )
        BoutonsFeuille(envoi.enCours, ReperesMateriel.STOCK_AJOUTER, fermer, libelle = R.string.stock_ajouter_titre, actif = nombre != null) {
            envoi.lancer(effacer = true) {
                gestes.reapprovisionner(objet.id, requireNotNull(nombre))
                fermer()
            }
        }
    }
}
