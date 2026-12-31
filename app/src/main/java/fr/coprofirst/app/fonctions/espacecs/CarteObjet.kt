// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.DetentionRead
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonDeCarte
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.EnTeteQuiSeMontre
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Nom
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.pieces.Ouverture
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.SessionOuverte

/** Ce que chaque carte reçoit de l'onglet. */
@Stable
internal class SurCarte(
    val gestes: GestesObjet,
    val service: ServiceMateriel,
    val session: SessionOuverte,
    val ouverture: Ouverture,
    /** Supprimer une fiche est réservé à l'administrateur (le serveur l'oppose aussi). */
    val administrateur: Boolean,
    val ouvrir: (FeuilleMateriel) -> Unit,
    val demander: (QuestionMateriel) -> Unit,
    val dossier: () -> Unit,
)

/**
 * Une clé, un matériel ou un consommable (`CarteObjet.svelte`) : « C-04 — Toit », son état et ce qu'elle ouvre ; repliée, où elle est, qui l'a, et le
 * geste qu'on vient y faire. Ouverte, elle se tait et laisse la place au détail.
 */
@Composable
internal fun CarteObjet(objet: ObjetRead, ouverte: Boolean, sur: SurCarte, basculer: () -> Unit) {
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            EnTeteQuiSeMontre(
                ouverte, stringResource(if (ouverte) R.string.prestataires_replier else R.string.fiches_ouvrir), basculer, ReperesMateriel.carte(objet.id),
            ) {
                Nom(objet.repere + Separateur.tiret + objet.libelle)
                FlowCapsules { objet.pastilles().forEach { PastilleTeinte(it.dite(), it.badge, compacte = true) } }
            }
            if (ouverte) DetailObjet(objet, sur) else ApercuObjet(objet, sur)
        }
    }
}

@Composable
private fun PastilleObjet.dite(): String = when (this) {
    is PastilleObjet.Etat -> stringResource(libelle)
    is PastilleObjet.Place -> stringResource(R.string.materiel_place, FormatsDuSite.nombre(reste), FormatsDuSite.nombre(total))
    is PastilleObjet.Stock -> stringResource(R.string.materiel_en_stock, FormatsDuSite.nombre(reste))
    is PastilleObjet.Servie -> texte
}

@Composable
private fun ApercuObjet(objet: ObjetRead, sur: SurCarte) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (objet.disponibles > 0 || objet.enMain.isEmpty()) LieuDeRangement(objet.ouSeRange)
        objet.enMain.forEach { d ->
            val depuis = FormatsDuSite.dateCourte(d.prisLe.toInstant())
            Precision(
                if (d.moi == true) {
                    stringResource(R.string.materiel_vous_depuis, depuis)
                } else {
                    stringResource(R.string.materiel_nom_depuis, d.fonction?.let { "${d.nom} ($it)" } ?: d.nom, depuis)
                },
            )
        }
    }
    if (objet.archivee) return
    val mien = objet.lemien.takeIf { objet.sePrete }
    if (!objet.aVerifier && mien == null && !objet.aPrendre) return
    FlowCapsules(espace = 8.dp) {
        if (mien != null) {
            sur.Geste(R.string.materiel_je_rends, "rendre", objet, mien, principal = true) { sur.gestes.rendre(objet, mien, it) }
        } else if (objet.aPrendre && objet.stock) {
            sur.Geste(R.string.materiel_jen_prends, "consommer", objet, principal = true) { sur.gestes.consommer(objet, it) }
        } else if (objet.aPrendre) {
            sur.Geste(R.string.materiel_je_prends, "prendre", objet, principal = true) { sur.gestes.prendre(objet, null, it) }
        }
        if (objet.aVerifier) sur.Geste(R.string.materiel_vu, "vu", objet) { sur.gestes.vu(objet, it) }
    }
}

@Composable
internal fun LieuDeRangement(lieu: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Place, contentDescription = stringResource(R.string.materiel_rangement), tint = LocalCouleurs.current.textMuted, modifier = Modifier.size(18.dp))
        Precision(lieu)
    }
}

/** Un geste d'une carte : figé tant qu'un autre court ou sans réseau, il attend là où l'on a touché. `agir` reçoit son repère. */
@Composable
internal fun SurCarte.Geste(
    @StringRes libelle: Int,
    nom: String,
    objet: ObjetRead,
    exemplaire: DetentionRead? = null,
    principal: Boolean = false,
    agir: (String) -> Unit,
) {
    val repere = ReperesMateriel.geste(nom, objet.id, exemplaire?.id)
    val geste = gesteEnLigne(gestes.enCours == null)
    BoutonDeCarte(libelle, geste.modifier.testTag(repere), principal, geste.actif, enCours = gestes.enCours == repere) { agir(repere) }
}
