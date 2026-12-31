// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.texte.Recherche
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLDecoder

/**
 * Les réponses des Annonces Hall et des Courriels affaires, en JSON, telles que leurs routes
 * les renvoient — comme l'iOS (`FixturesAnnoncesHall`, `ServiceCourrielsCS+Simule`). Des
 * objets et des noms inventés, aucune adresse réelle. Dans le build de débogage seulement.
 */
object FixturesAnnoncesCourriels {
    /** GET /courriels-affaires → `JournalCourriels`. */
    const val JOURNAL = """
        {"limite": 50, "messages": [
          {"id": 41, "releve_le": "2026-11-15T08:00:00Z", "envoye_le": "2026-11-15T07:48:00Z",
           "expediteur": "Cabinet Syndic Exemple", "objet": "RE: [TK-A00012] Fuite au plafond du parking",
           "decision": "accepte", "motif": "Réponse versée au fil du dossier TK-A00012.",
           "ticket_id": 12, "affaire": "TK-A00012"},
          {"id": 40, "releve_le": "2026-11-14T08:00:00Z", "envoye_le": "2026-11-14T07:30:00Z",
           "expediteur": "Camille Essai", "objet": "TR: Devis ascenseur TK-E000066", "decision": "refuse",
           "motif": "Aucun dossier ne porte le numéro TK-E000066 : vérifiez le numéro dans l'objet."},
          {"id": 39, "releve_le": "2026-11-14T04:00:00Z", "expediteur": "Cabinet Syndic Exemple",
           "objet": "Planning des visites d'entretien", "decision": "relance",
           "motif": "Sans numéro de dossier : transmis au conseil syndical."},
          {"id": 38, "releve_le": "2026-11-13T06:00:00Z", "expediteur": "Notification automatique",
           "objet": "", "decision": "ignore", "motif": "Message automatique (réponse d'absence) : ignoré."},
          {"id": 37, "releve_le": "2026-11-12T06:00:00Z", "expediteur": "Cabinet Syndic Exemple",
           "objet": "Porte du local à vélos", "decision": "a_classer", "motif": "Rattaché au dossier TK-A00012.",
           "ticket_id": 12, "affaire": "TK-A00012", "a_classer": {"id": 3, "statut": "rattache"}}
        ]}
    """

    /** Au plus ce nombre de lignes pour une recherche — le vrai serveur en rend cent. */
    const val LIMITE_DE_RECHERCHE = 2

    /** Une fois classé, un message se range avec ceux qui ont eu la même issue. */
    private val ISSUES = mapOf("rattache" to "accepte", "cree" to "accepte", "ecarte" to "ignore")

    /** Le journal que `parametres` (`q=…&verdict=…`) demande, à la règle du serveur (contrat 4.55.0, coprofirst#4428). */
    fun journal(parametres: String): String {
        val demande = parametres.split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        if (demande.isEmpty()) return JOURNAL
        val retenus = Json.parseToJsonElement(JOURNAL).jsonObject.getValue("messages").jsonArray.map { it.jsonObject }.filter { m ->
            val statut = m["a_classer"]?.jsonObject?.get("statut")?.jsonPrimitive?.content
            val issue = ISSUES[statut] ?: m.getValue("decision").jsonPrimitive.content
            Recherche.contientTousLesMots(listOf("objet", "expediteur", "affaire", "motif").map { m[it]?.jsonPrimitive?.content }, demande["q"].orEmpty()) &&
                (demande["verdict"] ?: issue) == issue
        }
        return JsonObject(mapOf("limite" to JsonPrimitive(LIMITE_DE_RECHERCHE), "messages" to JsonArray(retenus.take(LIMITE_DE_RECHERCHE)))).toString()
    }

    private fun annonce(id: Int, titre: String, archivee: Boolean, destinataires: String, extra: String = "") = """
        {"id": $id, "titre": "$titre", "message": "<p>$titre : <strong>merci de votre compréhension</strong>.</p>",
         "apercu": "$titre : merci de votre compréhension.", "perimetre_cible": ["bat_a"],
         "perimetre_label": "Bâtiment A", "perimetre_libelle": "Bât. A", "format_demande": "auto",
         "format_effectif": "a5", "format_label": "A5", "images": [], "pdf_nom": "annonce-$id.pdf",
         "destinataires": $destinataires, "archivee": $archivee, "archivee_manuellement": $archivee,
         "cree_le": "2026-11-0${id}T09:00:00Z", "auteur_nom": "Compte EXEMPLE",
         "peut_archiver": ${!archivee}, "peut_restaurer": $archivee, "peut_supprimer": true$extra}
    """.trimIndent()

    /** GET /annonces-hall?archivees=false → `[AnnonceHallRead]`. */
    val ACTIVES = "[" + annonce(5, "Coupure d'eau jeudi matin", false, """["Alix Exemple", "Basile Fictif"]""",
        """, "envoye_le": "2026-11-05T09:05:00Z"""") + "]"

    /** GET /annonces-hall?archivees=true. */
    val ARCHIVEES = "[" + annonce(2, "Nettoyage des caves", true, "[]") + "]"

    /** POST /annonces-hall → `AnnonceHallRead` : l'affiche créée, envoyée à un membre. */
    fun creee(titre: String) = annonce(9, titre, false, """["Alix Exemple"]""")
}
