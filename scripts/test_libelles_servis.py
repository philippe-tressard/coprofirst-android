#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Un texte servi s'affiche, il ne se compare jamais à un texte (#500, #512).

`python3 -I scripts/test_libelles_servis.py` (joué par verifier-depot.sh ; `--autotest` seul pour
les cas).

Le serveur sert ses libellés dans la langue de la requête : l'état d'une affaire et son
échéance depuis la v3.150.0 (coprofirst#3389 : « Resolved », « D-8 », « Past »), les refus
avant eux (coprofirst#3301). Un écran qui décide sur le MOT (`echeance.libelle == "Passé"`,
`statutLibelle.startsWith("J-")`) décide juste en français et faux en anglais — et faux
aussi le jour où le site reformule. La décision se prend sur le CODE servi (`statut`,
`echeance.etat`) ; le libellé ne sert qu'à être lu. Depuis la v3.150.2, les référentiels des
affaires suivent (libellé, description d'une catégorie, coprofirst#3392), comme les badges du fil
(coprofirst#3325) et la phrase d'un refus (coprofirst#3307) : la même règle les tient (#512). Depuis la
v3.150.4, le type, la nature, le nom et l'étage d'un lot aussi (coprofirst#3392, #3413 : « Flat – T3 »,
« 2nd floor ») — et `typeLu`, `etageLu`, qui les lisent (#517).

Ce juge refuse, dans le Kotlin de `src/main` (téléphone, montre, code partagé), hors d'un
commentaire, toute valeur dont le nom porte « libelle » (`statutLibelle`, `libelleStatut`,
`echeance.libelle`…), « badges », « phraseServie » (un refus, `ErreurService.Refus`),
« description », « nomDuLot », ou qui est `typeLu`/`etageLu` d'un lot (`TEXTE_SERVI`) — depuis la v3.151.2,
le rôle et le nom d'un auteur (`auteurRole`, `auteurNom`, coprofirst#3392), le motif du refus de la Communauté
(`communauteMotifRefus`, coprofirst#3307), les étiquettes d'une carte du fil et la période du reporting
(`etiquettes`, `.periode`, coprofirst#3424, #3392 ; #543, #545, #547) :

- comparée à un texte non vide (`== "…"`, `!= "…"`, dans un sens ou dans l'autre) ;
- passée à `startsWith`, `endsWith`, `contains`, `equals` ou `matches` avec un texte ;
- prise pour sujet d'un `when` (`when (x.libelle) { "…" -> … }`) ;
- lue par sa clé JSON puis comparée à un texte (`echeance.texte("libelle") == "Passé"`).

Une comparaison au texte vide (`libelle == ""`) reste permise : le vide n'a pas de langue.
Zéro fichier lu : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import pathlib
import re
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from juges_communs import conduire  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
PORTEE = ("app/src/main", "montre/src/main", "partage/src/main", "partage-android/src/main")

#: Un texte servi, par son nom (un accès compris : `echeance.libelle`, `x?.statutLibelle`, `element.badges`) ;
#: `typeLu` et `etageLu` d'un lot (`LotDuCompte`) en sont la lecture ; `nomDuLot`, servi mais pas encore lu, est tenu d'avance (#517) ;
#: le bâtiment et le logement d'un compte (`batimentNom`, `libelleLogement`, `auteurBatiment`, `lotLabel`, #526) ;
#: le titre et le détail d'une carte du fil (`.titre`, `.detail`, #528) — un titre saisi ne se compare pas davantage.
TEXTE_SERVI = (r"[\w.?]*(?:[Ll]ibelle|[Bb]adges|[Pp]hraseServie|[Dd]escription|[Nn]omDuLot|\b[Tt]ypeLu|\b[Ee]tageLu"
               r"|[Bb]atimentNom|[Ll]ibelleLogement|[Aa]uteurBatiment|[Ll]otLabel|\.titre\b|\.detail\b"
               r"|[Aa]uteurRole|[Aa]uteurNom|[Mm]otifRefus|[Ee]tiquettes|\.periode\b)\w*")
#: Un texte littéral non vide.
TEXTE = r'"(?:[^"\\\n]|\\.)+"'
FORMES = (
    re.compile(rf"{TEXTE_SERVI}\s*[!=]=\s*{TEXTE}"),
    re.compile(rf"{TEXTE}\s*[!=]=\s*{TEXTE_SERVI}"),
    re.compile(rf"{TEXTE_SERVI}\??\.(startsWith|endsWith|contains|equals|matches)\(\s*{TEXTE}"),
    re.compile(rf"\bwhen\s*\(\s*{TEXTE_SERVI}\s*\)"),
    re.compile(rf'"\w*libelle\w*"\s*[)\]][\w.?()]*\s*[!=]=\s*{TEXTE}'),
)
COMMENTAIRE = re.compile(r"^\s*(//|\*|/\*)")


def refus(chemin: str, texte: str) -> list[str]:
    sortie = []
    for numero, ligne in enumerate(texte.splitlines(), 1):
        if COMMENTAIRE.match(ligne):
            continue
        code = ligne.split(" // ", 1)[0]
        for forme in FORMES:
            m = forme.search(code)
            if m:
                sortie.append(
                    f"{chemin}:{numero} : « {m.group(0)[:60]} » — un texte servi ne se compare à aucun texte : "
                    "décider sur le code servi (#500)"
                )
                break
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    fichiers = [f for p in PORTEE for f in sorted((racine / p).rglob("*.kt"))]
    if not fichiers:
        return 2, ["❓ INCONNU : aucun fichier Kotlin lu"]
    erreurs = []
    for f in fichiers:
        erreurs += refus(f.relative_to(racine).as_posix(), f.read_text(encoding="utf-8"))
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    cas = {
        "egal": ('if (echeance.libelle == "Passé") gris()', 1),
        "different": ('val actif = statutLibelle != "Résolu"', 1),
        "inverse": ('if ("Jour J" == e?.libelle) x()', 1),
        "debut": ('val proche = echeance.libelle?.startsWith("J-") == true', 1),
        "contient": ('libelleStatut.contains("syndic")', 1),
        "when": ('when (affaire.statutLibelle) {', 1),
        "cle_json": ('passee = echeance.texte("libelle") == "Passé",', 1),
        "cle_crochets": ('val p = meta["statut_libelle"]?.jsonPrimitive?.content == "Résolu"', 1),
        "cle_lue": ('libelle = echeance.texte("libelle"),', 0),
        "vide": ('if (libelleSuivi == "") return null', 0),
        "code": ('if (echeance.etat == "passee") gris()', 0),
        "affiche": ('Text(affaire.statutLibelle)', 0),
        "commentaire": ('// echeance.libelle == "Passé" serait faux en anglais', 0),
        "kdoc": (' * `statutLibelle.startsWith("J-")`', 0),
        "fin_de_ligne": ('val a = 1 // libelle == "Passé"', 0),
        "badge": ('val urgent = element.badges.contains("Urgent")', 1),
        "badge_inverse": ('if ("Nouveau" == badges.first()) x()', 1),
        "refus": ('if (erreur.phraseServie.startsWith("Le mot de passe")) x()', 1),
        "refus_when": ('when (refus.phraseServie) {', 1),
        "description": ('val vide = categorie.description == "Aucune"', 1),
        "refus_code": ('if (refus.code == "mot_de_passe_a_changer") x()', 0),
        "badges_affiches": ('badges.forEach { Pastille(it) }', 0),
        "type_lot": ('val appart = lot.typeLu == "Appartement – T3"', 1),
        "etage_lot": ('val sousSol = lot.etageLu?.startsWith("SS") == true', 1),
        "nom_lot": ('if (lot.nomDuLot.contains("Logement")) x()', 1),
        "type_code": ('if (lot.type == "appartement") x()', 0),
        "type_affiche": ('Text(lot.typeLu)', 0),
        "batiment": ('val a = compte.batimentNom?.startsWith("Bât.") == true', 1),
        "logement": ('if (moi.libelleLogement == "Bât. A, T3, 2ème") x()', 1),
        "titre_fil": ('val resolue = element.titre.startsWith("Résolue en")', 1),
        "detail_fil": ('if (item.detail == "Compte rendu approuvé") x()', 1),
        "titre_affiche": ('Text(element.titre)', 0),
        "titre_vide": ('if (saisie.titre == "") x()', 0),
        "role_auteur": ('val conseil = reponse.auteurRole == "Conseil syndical"', 1),
        "role_when": ('when (avis.auteurRole) {', 1),
        "auteur_disparu": ('if (idee.auteurNom?.startsWith("Ancien") == true) x()', 1),
        "motif_communaute": ('val bloque = moi.communauteMotifRefus?.contains("conseil") == true', 1),
        "etiquette_faq": ('if (carte.etiquettes.contains("Recherche")) x()', 1),
        "periode_adoption": ('val mois = adoption.periode == "30 derniers jours"', 1),
        "role_code": ('val conseil = reponse.estCs == true', 0),
        "role_affiche": ('Text(reponse.auteurRole.orEmpty())', 0),
    }
    for nom, (ligne, attendu) in cas.items():
        trouve = len(refus("x.kt", ligne))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_libelles_servis --autotest : un texte servi (libellé, badge, refus, description, lot, bâtiment, carte du fil, auteur, "
          "motif, période) comparé à un "
          "texte est refusé, le code et le vide passent")


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, "✅ textes servis : aucun n'est comparé à un texte, les décisions se prennent sur le code servi"))
