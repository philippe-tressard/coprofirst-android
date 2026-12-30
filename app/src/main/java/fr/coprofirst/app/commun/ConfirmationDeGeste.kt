// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R

/**
 * La confirmation d'un geste, écrite une fois (#531), comme l'`alert` de l'iOS : la question
 * (`titre`), ce qu'elle engage (`texte`), puis le verbe (`libelle`, en rouge s'il détruit,
 * `danger`) et un seul « Annuler ». Confirmer ferme la boîte, puis agit (`confirmer`). `repere` :
 * celui du verbe, l'identifiant d'accessibilité de l'iOS quand il en a un.
 *
 * Le verbe part au serveur : il prend `gesteEnLigne` d'office, comme `BoutonsFeuille` —
 * grisé en consultation hors ligne, même si l'ouvreur l'était déjà (la connexion peut tomber
 * pendant que la boîte est ouverte). `auServeur = false` pour un geste qui reste sur
 * l'appareil (se déconnecter, oublier les résidences).
 */
@Composable
fun ConfirmationDeGeste(
    titre: String,
    texte: String?,
    libelle: String,
    repere: String?,
    fermer: () -> Unit,
    danger: Boolean = true,
    auServeur: Boolean = true,
    @StringRes renoncer: Int = R.string.annuler,
    confirmer: () -> Unit,
) {
    val geste = if (auServeur) gesteEnLigne() else GesteEnLigne(true, Modifier)
    val couleurs = if (danger) ButtonDefaults.textButtonColors(contentColor = LocalCouleurs.current.danger) else ButtonDefaults.textButtonColors()
    AlertDialog(
        onDismissRequest = fermer,
        title = { Text(titre) },
        text = texte?.let { { Text(it) } },
        confirmButton = {
            TextButton(
                onClick = {
                    fermer()
                    confirmer()
                },
                modifier = repere?.let { geste.modifier.testTag(it) } ?: geste.modifier,
                enabled = geste.actif,
                colors = couleurs,
            ) { Text(libelle) }
        },
        dismissButton = { TextButton(onClick = fermer) { Text(stringResource(renoncer)) } },
    )
}

/** Quitter une saisie entamée se confirme : l'abandonner, ou la continuer. `titre` nomme ce qu'on perd. */
@Composable
fun ConfirmationDAbandon(titre: String, repere: String, fermer: () -> Unit, abandonner: () -> Unit) = ConfirmationDeGeste(
    titre, texte = null, stringResource(R.string.nouvelle_abandonner), repere, fermer, auServeur = false, renoncer = R.string.nouvelle_continuer, confirmer = abandonner,
)
