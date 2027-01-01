// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLDecoder

/**
 * L'« Annuaire CS & Syndic » côté SERVEUR, pour les tests : GET et PUT de /admin/annuaire/cs
 * et /syndic, comme le serveur — le PUT rend la composition ENREGISTRÉE (les fiches neuves
 * reçoivent leur numéro, les noms leur forme servie « Prénom NOM ») —, le rapprochement d'une
 * saisie et le nom affiché qu'elle donne. Des personnes inventées. Débogage seulement.
 */
class AnnuaireSimuleCS {
    private var prochainId = 100
    private var conseil: JsonObject = Json.parseToJsonElement(CONSEIL).jsonObject
    private var syndic: JsonObject = Json.parseToJsonElement(SYNDIC).jsonObject

    /** L'aide à la saisie ne répond plus (500) : l'enregistrement, lui, juge le lien. */
    var aideEnPanne = false

    /** Le prochain enregistrement est refusé, avec cette phrase. */
    var refus: String? = null

    /** La réponse d'une route de l'annuaire, ou `null` si la route n'est pas la sienne. */
    fun repondre(methode: String, route: String, corps: String, requete: String = ""): Pair<Int, String>? = when ("$methode $route") {
        "GET /admin/annuaire/cs" -> 200 to conseil.toString()
        "GET /admin/annuaire/syndic" -> 200 to syndic.toString()
        "PUT /admin/annuaire/cs" -> refuse() ?: (200 to enregistrerConseil(Json.parseToJsonElement(corps).jsonObject).toString())
        "PUT /admin/annuaire/syndic" -> refuse() ?: (200 to enregistrerSyndic(Json.parseToJsonElement(corps).jsonObject).toString())
        "GET /admin/annuaire/rapprochement" -> if (aideEnPanne) 500 to "{}" else 200 to rapprochement(requete.split('&'))
        "POST /noms/affiche" -> Json.parseToJsonElement(corps).jsonObject.let {
            200 to """{"nom_affiche": "${nomAffiche(it.texte("prenom"), it.texte("nom"))}"}"""
        }
        else -> null
    }

    private fun refuse() = refus?.let { 422 to """{"detail": "$it"}""" }.also { refus = null }

    /**
     * Le lien d'une fiche envoyée (coprofirst#4386) : le lien reçu, sinon l'inscrit que désignent un prénom et un NOM NEUFS — sauf
     * `lien_retire` ; à qui, et s'il lui ressemble encore.
     */
    private fun lien(envoyee: JsonObject, avant: JsonObject?): Array<Pair<String, JsonElement>> {
        val (prenom, nom) = envoyee.texte("prenom") to envoyee.texte("nom")
        val renommee = avant == null || avant.texte("prenom") != prenom || avant.texte("nom") != nom
        val retire = envoyee["lien_retire"]?.jsonPrimitive?.booleanOrNull == true
        val lie = envoyee["user_id"]?.jsonPrimitive?.intOrNull ?: inscrit(prenom, nom).takeIf { renommee && !retire }
        return arrayOf(
            "user_id" to JsonPrimitive(lie), "inscrit_nom_affiche" to JsonPrimitive(INSCRITS[lie]?.let { nomAffiche(it.first, it.second) }),
            "lien_a_revoir" to JsonPrimitive(aRevoir(lie, prenom, nom)),
        )
    }

    private fun avant(composition: JsonObject, envoyee: JsonObject): JsonObject? =
        composition["membres"]?.jsonArray.orEmpty().map { it.jsonObject }.firstOrNull { it["id"] == envoyee["id"] }

    private fun enregistrerConseil(entree: JsonObject): JsonObject {
        val membres = entree["membres"]?.jsonArray.orEmpty().mapIndexed { ordre, m ->
            val o = m.jsonObject
            buildJsonObject {
                put("id", o["id"]?.jsonPrimitive?.intOrNull ?: prochainId++)
                put("genre", o.texte("genre")); put("prenom", o.texte("prenom")); put("nom", o.texte("nom"))
                put("nom_affiche", nomAffiche(o.texte("prenom"), o.texte("nom")))
                put("batiment_id", o["batiment_id"] ?: JsonNull)
                put("batiment_nom", if (o["batiment_id"]?.jsonPrimitive?.intOrNull == 1) JsonPrimitive("A") else JsonNull)
                put("etage", o["etage"] ?: JsonNull); put("etage_libelle", "")
                put("est_gestionnaire_site", false)
                put("est_president", o["est_president"]?.jsonPrimitive?.booleanOrNull ?: false)
                put("ordre", ordre); lien(o, avant(conseil, o)).forEach { (cle, valeur) -> put(cle, valeur) }
            }
        }
        conseil = buildJsonObject {
            put("ag_annee", entree["ag_annee"] ?: JsonNull); put("ag_date", entree["ag_date"] ?: JsonNull)
            put("whatsapp_url", entree.texte("whatsapp_url")); put("membres", JsonArray(membres))
        }
        return JsonObject(conseil + ("ok" to JsonPrimitive(true)))
    }

    private fun enregistrerSyndic(entree: JsonObject): JsonObject {
        val membres = entree["membres"]?.jsonArray.orEmpty().mapIndexed { ordre, m ->
            val o = m.jsonObject
            val telephone = o.texte("telephone")
            buildJsonObject {
                put("id", o["id"]?.jsonPrimitive?.intOrNull ?: prochainId++)
                put("genre", o.texte("genre")); put("prenom", o.texte("prenom")); put("nom", o.texte("nom"))
                put("nom_affiche", nomAffiche(o.texte("prenom"), o.texte("nom")))
                put("fonction", o["fonction"] ?: JsonNull); put("email", o["email"] ?: JsonNull)
                put("telephone", telephone)
                put("telephones", JsonArray(telephone.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map(::JsonPrimitive)))
                put("est_principal", o["est_principal"]?.jsonPrimitive?.booleanOrNull ?: false)
                put("ordre", ordre); lien(o, avant(syndic, o)).forEach { (cle, valeur) -> put(cle, valeur) }
            }
        }
        syndic = buildJsonObject {
            put("nom_syndic", entree.texte("nom_syndic")); put("nom_syndic_source", "saisie")
            put("adresse", entree.texte("adresse")); put("site_web", entree["site_web"] ?: JsonNull)
            put("membres", JsonArray(membres))
        }
        return JsonObject(syndic + ("ok" to JsonPrimitive(true)))
    }

    private companion object {
        fun JsonObject.texte(cle: String): String = (this[cle] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

        fun List<JsonElement>?.orEmpty(): List<JsonElement> = this ?: emptyList()

        /** La règle du serveur (`nom_affiche`) : le prénom tel que saisi, le nom en capitales. */
        fun nomAffiche(prenom: String, nom: String) = listOf(prenom.trim(), nom.trim().uppercase()).filter { it.isNotEmpty() }.joinToString(" ")

        /** GET /admin/annuaire/cs → `CompositionConseil`. */
        const val CONSEIL = """
            {"ag_annee": 2026, "ag_date": "2026-06-12", "whatsapp_url": "https://chat.whatsapp.example/exemple",
             "membres": [
               {"id": 1, "genre": "Mme", "prenom": "Camille", "nom": "Exemple", "nom_affiche": "Camille EXEMPLE",
                "batiment_id": 1, "batiment_nom": "A", "etage": 2, "etage_libelle": "2ème étage",
                "est_gestionnaire_site": true, "est_president": true, "ordre": 0, "user_id": 21,
                "inscrit_nom_affiche": "Camille EXEMPLE", "lien_a_revoir": false},
               {"id": 2, "genre": "Mr", "prenom": "Basile", "nom": "Fictif", "nom_affiche": "Basile FICTIF",
                "batiment_id": null, "batiment_nom": null, "etage": null, "etage_libelle": "",
                "est_gestionnaire_site": false, "est_president": false, "ordre": 1, "user_id": null}
             ]}
        """

        /** GET /admin/annuaire/syndic → `InfoSyndicAdmin`. */
        const val SYNDIC = """
            {"nom_syndic": "Cabinet Exemple", "nom_syndic_source": "saisie", "adresse": "1 rue de l'Exemple, 75000 Paris",
             "site_web": "https://exemple.test",
             "membres": [
               {"id": 11, "genre": "Mme", "prenom": "Dominique", "nom": "Modèle", "nom_affiche": "Dominique MODÈLE",
                "fonction": "Gestionnaire", "email": "gestion@exemple.test", "telephone": "01 99 00 00 01",
                "telephones": ["01 99 00 00 01"], "est_principal": true, "ordre": 0, "user_id": null},
               {"id": 12, "genre": "Mr", "prenom": "Sacha", "nom": "Essai", "nom_affiche": "Sacha ESSAI",
                "fonction": "Comptable", "email": null, "telephone": null, "telephones": [], "est_principal": false,
                "ordre": 1, "user_id": null}
             ]}
        """

        /** Les comptes ouverts : prénom et NOM. */
        val INSCRITS = mapOf(21 to ("Camille" to "Exemple"), 31 to ("Alix" to "Inventé"))

        fun inscrit(prenom: String, nom: String): Int? = INSCRITS.entries.firstOrNull { it.value == prenom.trim() to nom.trim() }?.key

        /** Ni le prénom ni le NOM : un seul des deux qui diffère est une correction. */
        fun aRevoir(lie: Int?, prenom: String, nom: String): Boolean = INSCRITS[lie]?.let { it.first != prenom.trim() && it.second != nom.trim() } == true

        /**
         * GET /admin/annuaire/rapprochement → `Rapprochement` : l'inscrit de ce prénom ET de ce NOM (coprofirst#4368), et si celui
         * que `user_id` nomme est encore cette personne (coprofirst#4386) ; le nom seul loge la fiche au bâtiment A.
         */
        fun rapprochement(requete: List<String>): String {
            fun parametre(nom: String) = requete.firstOrNull { it.startsWith("$nom=") }?.substringAfter('=')?.let { URLDecoder.decode(it, "UTF-8") }
            val (prenom, nom) = parametre("prenom").orEmpty() to parametre("nom").orEmpty()
            val inscrit = inscrit(prenom, nom)
            val nomme = INSCRITS[inscrit]?.let { "\"${nomAffiche(it.first, it.second)}\"" }
            val logement = if ("localiser=true" in requete) {
                """"batiment_id": 1, "batiment_nom": "A", "etage": 3, "etage_libelle": "3ème étage""""
            } else {
                """"batiment_id": null, "batiment_nom": null, "etage": null, "etage_libelle": """""
            }
            return """{"user_id": $inscrit, "inscrit_nom_affiche": $nomme, "lien_a_revoir": ${aRevoir(parametre("user_id")?.toInt(), prenom, nom)}, $logement}"""
        }
    }
}
