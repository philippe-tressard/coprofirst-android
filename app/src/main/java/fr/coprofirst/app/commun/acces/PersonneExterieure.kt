// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.acces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.PersonneExterieureOut
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.texte.Separateur
import java.io.Serializable

/**
 * La personne extérieure qui a en main un badge du lot (coprofirst#3777, contrat 3.18.0) —
 * l'infirmière, le proche, l'artisan : ni compte ni fiche du carnet. « Aidant » est le compte
 * d'une délégation (glossaire) : à l'écran, « personne extérieure ». Le serveur la sert au
 * conseil et aux copropriétaires du lot seulement (`personne_exterieure` d'`AccesPorteur`).
 */
data class PersonneExterieure(
    val fonction: String,
    val nom: String,
    val telephone: String? = null,
    val courriel: String? = null,
    /**
     * Le lecteur ne lit pas cette fiche, d'avant la vente du lot (`masquee`, contrat 4.29.0, coprofirst#4181) : la fonction
     * et le nom servis sont un libellé, à afficher tel quel et à ne jamais reprendre dans une saisie.
     */
    val masquee: Boolean = false,
) : Serializable {
    /** La fiche que le lecteur peut corriger (`saisieDePersonne` du site) ; `null` : masquée, il ne peut que confier à un autre. */
    val aCorriger: PersonneExterieure? get() = takeUnless { masquee }

    /** Il manque la fonction ou le nom : les deux seuls champs requis (`personneIncomplete` du site). */
    val incomplete: Boolean get() = fonction.isBlank() || nom.isBlank()

    /** Ce qui part au serveur : chaque champ sans ses blancs, un champ facultatif vide n'est pas envoyé. */
    fun saisie(): PersonneExterieure = PersonneExterieure(
        fonction.trim(), nom.trim(), telephone?.trim()?.ifEmpty { null }, courriel?.trim()?.ifEmpty { null },
    )

    companion object {
        /**
         * Les longueurs du serveur (`maxLength` de `PersonneExterieureBody`) : une fonction et un
         * nom, pas un dossier. Le contrat les porte ; `PersonneExterieureTest` les y relit.
         */
        const val FONCTION_MAX = 80
        const val NOM_MAX = 120
        const val TELEPHONE_MAX = 30
        const val COURRIEL_MAX = 254
    }
}

/** La personne servie ; un téléphone ou un courriel blanc n'est pas une coordonnée. */
fun PersonneExterieureOut.lue() = PersonneExterieure(
    fonction, nom, telephone?.takeIf { it.isNotBlank() }, courriel?.takeIf { it.isNotBlank() },
    masquee = masquee == true,
)

/**
 * Qui a le badge en main, hors de tout compte (`MentionPersonneExterieure.svelte`) : la pastille
 * « Personne extérieure », « Infirmière — Lucie EXEMPLE », puis son courriel et son téléphone,
 * touchables s'ils ont été donnés. Une seule mise en forme, pour le parc du conseil et pour
 * « Mes lots & accès » : deux rendus du même objet divergeraient au premier champ ajouté.
 */
@Composable
fun MentionPersonneExterieure(personne: PersonneExterieure, modifier: Modifier = Modifier) {
    val couleurs = LocalCouleurs.current
    Column(modifier.testTag(ReperesAcces.PERSONNE_EXTERIEURE), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            PastilleTeinte(stringResource(R.string.acces_personne_exterieure), "badge-gray", compacte = true)
            Text(personne.fonction + Separateur.tiret + personne.nom, style = MaterialTheme.typography.bodyMedium, color = couleurs.text)
        }
        Coordonnees(personne.courriel, listOfNotNull(personne.telephone))
    }
}

/** Les repères d'un accès communs aux deux écrans. */
object ReperesAcces {
    const val PERSONNE_EXTERIEURE = "acces.personneExterieure"
    const val CONFIER_FONCTION = "acces.confier.fonction"
    const val CONFIER_NOM = "acces.confier.nom"
}
