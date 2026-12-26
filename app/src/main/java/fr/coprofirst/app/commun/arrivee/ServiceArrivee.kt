// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import fr.coprofirst.api.modeles.ArriveeCompletee
import fr.coprofirst.api.modeles.ArriveeDuConseil
import fr.coprofirst.api.modeles.ArriveeLue
import fr.coprofirst.api.modeles.ArriveeSaisie
import fr.coprofirst.api.modeles.BienTraite
import fr.coprofirst.api.modeles.SocieteConfirmee
import fr.coprofirst.api.routes.AdminApi
import fr.coprofirst.api.routes.AuthApi
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat

/** Ce que la personne dit de son arrivée ou de son achat, au Profil (#737). */
interface ServiceMonArrivee {
    /** GET /auth/mon-arrivee. */
    suspend fun lire(): ArriveeDeclaree

    /** PUT /auth/mon-arrivee : remplace toutes les réponses ; une saisie vide les efface. */
    suspend fun enregistrer(saisie: ArriveeSaisie): ArriveeDeclaree
}

/** Les mêmes réponses, lues par le CONSEIL (`require_cs_or_admin`), et ce qu'il en fait : rien ne se transfère sans lui. */
interface ServiceArrivees {
    /** GET /admin/utilisateurs/{id}/arrivee. */
    suspend fun lire(compte: Int): ArriveeDeclaree

    /** PUT /admin/utilisateurs/{id}/arrivee ; refusé (409) si la personne a répondu depuis `version`, ou si son compte est fermé. */
    suspend fun completer(compte: Int, saisie: ArriveeSaisie, version: String): ArriveeDeclaree

    /** POST /admin/utilisateurs/{id}/arrivee/traiter : ce bien est réglé ; `null`, toute la déclaration. */
    suspend fun traiter(compte: Int, bien: Int?): ArriveeDeclaree

    /** POST /admin/utilisateurs/{id}/societe/confirmer : ces lignes du fichier sont bien les lots de ce compte. */
    suspend fun confirmerSociete(compte: Int, lignes: Collection<Int>): ArriveeDeclaree
}

/** `null` : l'installation ne sert pas l'arrivée déclarée — rien ne se demande, rien ne s'affiche. */
fun monArrivee(session: SessionOuverte): ServiceMonArrivee? = ServiceMonArriveeApi(session).takeIf { session.sertLArrivee }

/** La même porte, pour le conseil. */
fun arriveesDuConseil(session: SessionOuverte): ServiceArrivees? = ServiceArriveesApi(session).takeIf { session.sertLArrivee }

private val SessionOuverte.sertLArrivee: Boolean get() = installation.sert(VersionContrat.ARRIVEE_DECLAREE)

private class ServiceMonArriveeApi(private val session: SessionOuverte) : ServiceMonArrivee {
    override suspend fun lire() = session.appeler { b, c -> AuthApi(b, c).getAuthMonArrivee().lue() }

    override suspend fun enregistrer(saisie: ArriveeSaisie) = session.appeler { b, c -> AuthApi(b, c).putAuthMonArrivee(saisie).lue() }
}

private class ServiceArriveesApi(private val session: SessionOuverte) : ServiceArrivees {
    override suspend fun lire(compte: Int) = session.appeler { b, c -> AdminApi(b, c).getAdminUtilisateursUtilisateurIdArrivee(compte).lue() }

    override suspend fun completer(compte: Int, saisie: ArriveeSaisie, version: String) = session.appeler { b, c ->
        AdminApi(b, c).putAdminUtilisateursUtilisateurIdArrivee(
            compte,
            ArriveeCompletee(
                saisie.emmenage, saisie.achat, saisie.dateArrivee, saisie.ancienCoproprietaire, saisie.achatAPlusieurs,
                saisie.nomInterphone, saisie.biens, saisie.societe, version,
            ),
        ).lue()
    }

    override suspend fun traiter(compte: Int, bien: Int?) =
        session.appeler { b, c -> AdminApi(b, c).postAdminUtilisateursUtilisateurIdArriveeTraiter(compte, BienTraite(bien)).lue() }

    override suspend fun confirmerSociete(compte: Int, lignes: Collection<Int>) = session.appeler { b, c ->
        AdminApi(b, c).postAdminUtilisateursUtilisateurIdSocieteConfirmer(compte, SocieteConfirmee(lignes.sorted())).lue()
    }
}

private fun ArriveeLue.lue() = ArriveeDeclaree(
    renseignee == true, traitee == true, emmenage, achat, dateArrivee, ancienCoproprietaire, ancienInutile == true,
    achatAPlusieurs, nomInterphone, interphoneInutile == true, societe,
    biens = biens.orEmpty().map { BienDeclare(it.id, it.nature, it.numero, it.traite) },
)

private fun ArriveeDuConseil.lue() = ArriveeDeclaree(
    renseignee == true, traitee == true, emmenage, achat, dateArrivee, ancienCoproprietaire, ancienInutile == true,
    achatAPlusieurs, nomInterphone, interphoneInutile == true, societe,
    biens = biens.orEmpty().map { bien ->
        BienDeclare(bien.id, bien.nature, bien.numero, bien.traite, bien.lots.orEmpty().map { LotSuggere(it.id, it.nomDuLot) })
    },
    lotsDeSociete = lignesDeLaSociete.orEmpty().map { LotDeSociete(it.importId, it.nomDuLot, it.nomDuFichier) },
    version = version.orEmpty(),
)
