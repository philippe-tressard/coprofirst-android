// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

import fr.coprofirst.api.infrastructure.ClientException
import fr.coprofirst.api.modeles.AvertissementLu
import fr.coprofirst.api.routes.AppareilsApi
import fr.coprofirst.app.fonctions.notifications.PastilleServie
import fr.coprofirst.app.session.ClientHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.IOException

/** Le jeton de lecture d'un téléphone : il n'ouvre que sa dernière alerte. Jamais écrit en clair, ni dans un journal. */
@JvmInline
value class JetonLecture(val valeur: String) {
    override fun toString(): String = "JetonLecture(…)"
}

/** Ce que la bannière montre d'une alerte ⚡ : servi, dans la langue appliquée. */
data class AlerteLue(
    val titre: String,
    val pastilles: List<PastilleServie>,
    /** Du texte simple, 200 caractères au plus : le début de l'alerte. */
    val extrait: String,
    /** Le chemin du site de ce dont elle parle (« /tickets/12 »), ou rien. */
    val lien: String?,
) {
    companion object {
        fun depuis(lu: AvertissementLu) = AlerteLue(lu.titre, lu.etiquettes.map(PastilleServie::depuis), lu.extrait, lu.lien)
    }
}

/** Ce qu'a donné la lecture. Hors `Lue`, la bannière garde sa phrase fixe. */
sealed interface LectureAlerte {
    data class Lue(val alerte: AlerteLue) : LectureAlerte

    /** Aucune alerte récente que ce compte lise encore (404), ou une réponse que l'app ne sait pas lire. */
    data object Rien : LectureAlerte

    /** 401 : le jeton est retiré ou échu ; la prochaine ouverture de la résidence en demande un autre. */
    data object JetonRefuse : LectureAlerte

    /** Le réseau a manqué : un nouvel essai peut réussir. */
    data object SansReseau : LectureAlerte
}

/**
 * La dernière alerte lue app fermée : `GET /appareils/avertissement` (contrat 4.17.0, coprofirst#4053), par
 * le client GÉNÉRÉ et le client HTTP commun, sans cookie. Comme la cloche de la montre (`ClocheParJeton`), le
 * jeton se donne à CETTE instance du client, jamais à `ApiClient.accessToken`, global (#264) ; il ne part que
 * vers sa résidence (`baseApi`). Aucune erreur ne sort d'ici, et rien ne se journalise.
 */
class AlerteParJeton(
    private val baseApi: String,
    private val jeton: JetonLecture,
    private val client: OkHttpClient = ClientHttp.partage,
) {
    suspend fun lire(): LectureAlerte = withContext(Dispatchers.IO) {
        try {
            val lu = AppareilsApi(baseApi, client).apply { accessTokenProvider = { jeton.valeur } }.getAppareilsAvertissement(accessToken = null)
            LectureAlerte.Lue(AlerteLue.depuis(lu))
        } catch (annulation: CancellationException) {
            throw annulation
        } catch (refus: ClientException) {
            if (refus.statusCode == 401) LectureAlerte.JetonRefuse else LectureAlerte.Rien
        } catch (_: IOException) {
            LectureAlerte.SansReseau
        } catch (_: Exception) {
            LectureAlerte.Rien
        }
    }
}
