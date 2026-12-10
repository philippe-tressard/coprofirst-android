// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.residence

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.R
import java.time.Instant

/**
 * La place des onglets pendant le chargement (`squelette`), estompée par `Chargement` —
 * comme l'iOS (`Apercu`). Rien n'y est lu : des mots qui ont la forme du contenu, traduits (#470).
 */
internal object ApercuResidence {
    val fiche: ContenuFiche
        @Composable get() = ContenuFiche(
            fiche = FicheResidence(
                nom = stringResource(R.string.squelette_residence_nom),
                adresse = stringResource(R.string.squelette_residence_adresse),
                immatriculation = "AA0-000-000",
                lotsTotal = 100,
            ),
            regles = listOf(
                RegleResidence(
                    1,
                    stringResource(R.string.squelette_regle_titre),
                    "<p>${stringResource(R.string.squelette_regle_texte)}</p>",
                ),
            ),
            plans = listOf(DocumentResidence(1, stringResource(R.string.squelette_plan_titre), "plan.pdf")),
        )

    val carnet: ContenuCarnet
        @Composable get() = ContenuCarnet(
            listOf(
                EntreeCarnet(
                    "2026-01-01",
                    stringResource(R.string.squelette_carnet_intervention),
                    "intervention",
                    detail = stringResource(R.string.squelette_carnet_intervention_detail),
                ),
                EntreeCarnet("2026-01-01", stringResource(R.string.squelette_carnet_contrat), "contrat"),
            ),
        )

    val question: QuestionReglement
        @Composable get() = QuestionReglement(
            id = 0, question = stringResource(R.string.squelette_reglement_question), reponse = "",
            reponseSansRenvois = "<p>${stringResource(R.string.squelette_reglement_reponse)}</p>",
            verdictLibelle = stringResource(R.string.squelette_reglement_verdict), verdictTon = "neutre", poseeLe = Instant.EPOCH,
        )
}
