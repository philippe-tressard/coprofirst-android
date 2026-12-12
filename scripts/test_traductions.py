#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""L'anglais de l'app (`values-en/`) : complet, fidèle à sa clé, et au glossaire du serveur (#470).

`python3 -I scripts/test_traductions.py` (joué par verifier-depot.sh ; `--autotest` seul pour
les cas). Pendant de `front/scripts/lib-catalogue.mjs` de coprofirst (`fautesDuCatalogue`,
`termesEmployes`, coprofirst#3299) : la même règle, sur les ressources d'Android.

Le français est la langue source (`values/`) ; l'anglais, sa traduction (`values-en/`), fichier
pour fichier, dans chaque module qui a des textes (`MODULES`). Ce juge refuse :

- un texte sans traduction, une traduction sans texte (lint le dit aussi, mais au build seul) ;
- une quantité de pluriel anglaise manquante (`one`, `other`) ;
- des paramètres qui diffèrent (`%1$s`, `%d`…) : l'écran anglais planterait au formatage ;
- une espace en bord de texte écrite telle quelle (Android la retire : `\\u0020`), ou un bord
  qui diffère du français — un texte qui se colle à un autre (« — échéance … ») le perdrait ;
- une traduction égale à son texte français, sauf déclarée dans `IDENTIQUES` (« FAQ ») ;
- une lettre accentuée du français dans l'anglais, sauf déclarée dans `ACCENTS` ;
- un terme de copropriété traduit autrement que par le glossaire unique du serveur
  (`contrat/glossaire.json`, recopié à l'octet de la release du plancher, ou de `GLOSSAIRE`) : chaque terme
  français employé — le plus long d'abord, un terme trouvé retire son passage ; un sigle
  (AG, CS, PV) se lit à la casse près, un pluriel en -s ou -x est le même terme — impose son
  terme anglais — ou sa forme courte (`court`) — dans la traduction. Un même mot français qui
  porte deux notions admet les formes de chacune. Un emploi qui n'est pas le terme de
  copropriété (« un lot de photos ») se déclare dans `HORS_GLOSSAIRE`, avec sa raison ;
- une traduction RETIRÉE du glossaire (`retirees` : « council » seul, « GM », « fob » seul…,
  #481), où qu'elle soit, sauf masquée par une forme admise qui la contient (« co-owners'
  council ») ou déclarée dans `RETIREES_HORS_NOTION` ;
- une notion que le serveur a tranchée hors du glossaire (`NOTIONS`, #491, #492) traduite
  autrement, sauf l'emploi d'une autre notion déclaré dans `HORS_NOTION` ;
- un HOMONYME : un même texte anglais pour deux sources françaises de notions distinctes (une
  variante d'accord n'en est pas une), sauf déclaré dans `HOMONYMES_ADMIS` — la règle
  `lint:catalogue` du serveur (`front/scripts/lib-homonymes.mjs`, coprofirst#3358).

Une déclaration qui ne sert plus est refusée. Zéro texte lu ou glossaire illisible :
INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import json
import pathlib
import re
import sys
import tempfile
import unicodedata
import xml.etree.ElementTree as ET

RACINE = pathlib.Path(__file__).resolve().parent.parent
MODULES = ("app", "montre", "partage-android")
GLOSSAIRE = "contrat/glossaire.json"
QUANTITES_EN = ("one", "other")
PARAMETRE = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdfxXc%]")
ACCENT = re.compile(r"[àâäçéèêëîïôöùûüÿœæÀÂÇÉÈÊËÎÏÔÖÙÛÜŒ]")

#: Nom de ressource → raison : la traduction est le texte français, voulu.
IDENTIQUES: dict[str, str] = {
    "admin_demandes_type": "le mot est le même en anglais",
    "admin_fiche_type": "le mot est le même en anglais",
    "affaire_messages": "le mot est le même en anglais",
    "communaute_archives": "le mot est le même en anglais",
    "communaute_description": "le mot est le même en anglais",
    "espacecs_annonces_message": "le mot est le même en anglais",
    "espacecs_annuaire_email": "le mot est le même en anglais",
    "espacecs_badges_type": "le mot est le même en anglais",
    "espacecs_renouvellements_audits": "le mot est le même en anglais",
    "espacecs_renouvellements_permanent": "le mot est le même en anglais",
    "espacecs_renouvellements_permanent_badge": "le mot est le même en anglais",
    "fil_urgent": "le mot est le même en anglais",
    "geste_options": "le mot est le même en anglais",
    "idees_votes": "le mot est le même en anglais",
    "monlot_archives": "le mot est le même en anglais",
    "monlot_type": "le mot est le même en anglais",
    "monlot_vacant": "le mot est le même en anglais",
    "montre_urgent": "le mot est le même en anglais",
    "notifications_urgent": "le mot est le même en anglais",
    "nouvelle_description": "le mot est le même en anglais",
    "prestataires_archives": "le mot est le même en anglais",
    "prestataires_description": "le mot est le même en anglais",
    "prestataires_documents": "le mot est le même en anglais",
    "residence_nature_plan": "le mot est le même en anglais",
    "residence_plans": "le mot est le même en anglais",
    "residence_total": "le mot est le même en anglais",
    "pieces_photos": "le mot est le même en anglais",
    "sondage_votes": "le mot est le même en anglais",
    "squelette_prestataire_maintenance": "le mot est le même en anglais",
    "squelette_reglement_verdict": "le mot est le même en anglais",
    "avis_fermer": "« OK », le même dans les deux langues",
    "delegations_ok": "« OK », le même dans les deux langues",
    "espacecs_annuaire_ok": "« OK », le même dans les deux langues",
    "feuille_ok": "« OK », le même dans les deux langues",
    "historique_compris": "« OK », le même dans les deux langues",
    "notifications_terminer": "« OK », le même dans les deux langues",
    "profil_ok": "« OK », le même dans les deux langues",
    "admin_fiche_vigik": "un nom propre (l'app, la marque Vigik)",
    "complication_nom": "un nom propre (l'app, la marque Vigik)",
    "complication_rien": "un nom propre (l'app, la marque Vigik)",
    "nom_app": "un nom propre (l'app, la marque Vigik)",
    "adresse_exemple": "un exemple d'adresse ou de code, sans langue",
    "espacecs_annuaire_site_indication": "un exemple d'adresse ou de code, sans langue",
    "espacecs_annuaire_whatsapp_indication": "un exemple d'adresse ou de code, sans langue",
    "televisions_code_exemple": "un exemple d'adresse ou de code, sans langue",
}

#: Nom de ressource → raison : une lettre accentuée voulue dans l'anglais (un nom propre).
ACCENTS: dict[str, str] = {}

#: Nom de ressource → raison : un bord du français qui n'a pas lieu d'être en anglais.
BORDS: dict[str, str] = {
    "reglement_avis_fin": "l'espace avant « : » est de la typographie française",
}

#: (nom de ressource, code du glossaire) → raison : le mot français n'est pas, ici, le terme
#: de copropriété que le glossaire traduit.
HORS_GLOSSAIRE: dict[tuple[str, str], str] = {}

#: Nom de ressource → raison : une forme retirée du glossaire y désigne une autre notion.
RETIREES_HORS_NOTION: dict[str, str] = {}

#: Les notions que le serveur a tranchées hors du glossaire : code → (le français, mots entiers,
#: casse ignorée ; la forme anglaise imposée, mots entiers). « Gestionnaire du site » (coprofirst#3358), le
#: signalement de la modération, la panne et l'objet remis au locataire (coprofirst#3362). Le
#: titre (« Heading » d'une consigne ou d'une affiche, « Title » d'une affaire) ne se lit pas au
#: français : `HOMONYMES_ADMIS` le tient.
NOTIONS: dict[str, tuple[str, str]] = {
    # À retirer quand le glossaire les porte (coprofirst#3368).
    "gestionnaire_du_site": (r"gestionnaire du site", "website administrator"),
    "signalement": (r"signal(?:er|ez|ements?)", "issue"),
    "panne": (r"pannes?", "fault"),
    "objet_remis": (r"objets?", "handover item"),
}

_SUBJECT = "l'objet d'un courriel (« subject »)"
_SANS_OBJET = "« sans objet » (« not applicable »)"
_ANNONCE = "l'objet d'une annonce (« item ») : une autre notion (#492)"
_PERDU = "un accès déclaré perdu (« Report lost », comme le site) : pas la modération"
#: (nom de ressource, code de `NOTIONS`) → raison : le mot français y porte une autre notion.
HORS_NOTION: dict[tuple[str, str], str] = {
    ("admin_fiche_bail_sans_objet", "objet_remis"): _SANS_OBJET,
    ("admin_fiche_tc_sans_objet", "objet_remis"): _SANS_OBJET,
    ("admin_fiche_vigik_sans_objet", "objet_remis"): _SANS_OBJET,
    ("annonces_description_indication", "objet_remis"): _ANNONCE,
    ("annonces_objet", "objet_remis"): _ANNONCE,
    ("espacecs_courriels_aide", "objet_remis"): _SUBJECT,
    ("espacecs_courriels_sans_objet", "objet_remis"): _SUBJECT,
    ("squelette_courriel_objet", "objet_remis"): _SUBJECT,
    ("monlot_signaler_perdu", "signalement"): _PERDU,
    ("monlot_signaler_perdu_question", "signalement"): _PERDU,
    ("monlot_signalement_enregistre", "signalement"): _PERDU,
    ("nouvelle_urgente_avertissement", "signalement"): "la trace d'une affaire urgente (« your report ») : pas la modération",
    ("signalement_motif", "signalement"): "le verbe de la question, comme le site (« Why are you reporting… »)",
}

#: Texte anglais → raison : une même traduction pour deux sources françaises (#491), comme
#: `HOMONYMES_ADMIS` du serveur. La liste ne fait que BAISSER.
HOMONYMES_ADMIS: dict[str, str] = {
    "All": "synonymes (« Tous », « Toutes »), comme le serveur",
    "All types": "synonymes (« Tous types », « Toutes les natures »)",
    "Archive": "le nom et le verbe d'un même geste (« Archives », « Archiver »), comme le serveur",
    "Approved": "synonymes (« Approuvée », « Validée »), comme le serveur",
    "Block": "forme courte (« Bât. », « Bâtiment »), comme le serveur",
    "Block %1$s": "forme courte (« Bât. %1$s », « Bâtiment %1$s »), comme le serveur",
    "Email address": "synonymes (« Adresse électronique », « Adresse e-mail »)",
    "Follow-up": "forme courte (« Suite », « La suite »), comme le serveur",
    "It is loading.": "accord (« Il se charge », « Elle se charge ») : l'anglais n'a pas de genre",
    "No rules added.": "synonymes (« Aucun règlement ajouté. », « Aucune règle ajoutée. »), comme le serveur",
    "Title": "la civilité et le titre d'une affaire ou d'une contribution, que #492 garde « title » "
             "(coprofirst#3362, hors périmètre) ; le titre d'une affiche de hall dit « Heading »",
}


def normal(texte: str) -> str:
    """La forme comparée : NFC, apostrophes droites, minuscules, espaces simples."""
    texte = unicodedata.normalize("NFC", texte).replace("’", "'").replace("ʼ", "'")
    return re.sub(r"\s+", " ", texte.replace(" ", " ").replace(" ", " ")).lower()


def formes_admises(terme: dict) -> list[str]:
    """Les formes anglaises qu'un terme admet : sa traduction, et sa forme courte (`court`, #481)."""
    return [terme["en"], *([terme["court"]] if terme.get("court") else [])]


def termes_employes(francais: str, glossaire: dict) -> list[tuple[str, str, list[str]]]:
    """Les termes du glossaire qu'un texte français emploie : `[(code, fr, formes admises)]`.

    Un même mot français qui porte deux notions (« mandataire », « compte rendu », #481) admet
    les formes de chacune ; `code` joint les siennes par `|`.
    """
    groupes: dict[str, tuple[list[str], list[str]]] = {}
    for code, terme in glossaire.items():
        codes, admises = groupes.setdefault(terme["fr"], ([], []))
        codes.append(code)
        admises.extend(formes_admises(terme))
    reste = unicodedata.normalize("NFC", francais).replace("’", "'").replace("ʼ", "'")
    trouves = []
    for fr, (codes, admises) in sorted(groupes.items(), key=lambda kv: -len(kv[0])):
        sigle = fr == fr.upper()
        corps = re.escape(fr).replace("'", "['’]")
        motif = re.compile(rf"(?<![\w]){corps}[sx]?(?![\w])", 0 if sigle else re.IGNORECASE)
        m = motif.search(reste)
        if not m:
            continue
        trouves.append(("|".join(codes), fr, admises))
        reste = reste[: m.start()] + " " * (m.end() - m.start()) + reste[m.end():]
    return trouves


def motif_anglais(forme: str) -> re.Pattern:
    """Une forme anglaise, mots entiers, au pluriel ; un sigle (GM) à la casse près."""
    sigle = forme == forme.upper()
    corps = r"\s+".join(re.escape(mot) for mot in (forme if sigle else normal(forme)).split(" "))
    return re.compile(rf"(?<![\w-]){corps}(?:s|es)?(?![\w-])", 0 if sigle else re.IGNORECASE)


def formes_retirees(en: str, glossaire: dict) -> list[str]:
    """Les traductions RETIRÉES du glossaire (`retirees`, #481) qu'un texte anglais emploie encore
    — même quand le français ne dit pas le terme (« conseil » seul). Une forme admise qui CONTIENT
    la forme retirée (« co-owners' council » pour « council », « access fob » pour « fob ») est
    masquée d'abord. Pendant de `formesRetirees` (`front/scripts/lib-catalogue.mjs`)."""
    termes = list(glossaire.values())
    admises = sorted({a for t in termes for a in formes_admises(t)}, key=len, reverse=True)
    trouvees = set()
    for terme in termes:
        for forme in terme.get("retirees", []):
            motif = motif_anglais(forme)
            texte = en.replace("’", "'").replace("ʼ", "'") if forme == forme.upper() else normal(en)
            for admise in admises:
                if normal(admise) != normal(forme) and motif.search(normal(admise)):
                    texte = motif_anglais(admise).sub(" ", texte)
            if motif.search(texte):
                trouvees.add(forme)
    return sorted(trouvees)


def notions_employees(francais: str) -> list[str]:
    """Les codes de `NOTIONS` qu'un texte français emploie."""
    return [c for c, (fr, _) in NOTIONS.items() if re.search(rf"(?<!\w){fr}(?!\w)", francais, re.IGNORECASE)]


def racine(texte: str) -> str:
    """La racine d'accord (`racine` de `lib-homonymes.mjs`) : sans accents ni ponctuation, en
    minuscules, chaque mot sans sa marque de genre ou de nombre, « la », « les » lus « le »."""
    s = "".join(c for c in unicodedata.normalize("NFD", texte) if not unicodedata.combining(c))
    mots = re.sub(r"[^\w]+|_", " ", s).strip().lower().split()
    return " ".join("le" if m in ("le", "la", "les") else re.sub(r"[es]+$", "", m) for m in mots)


def fautes_homonymes(paires: list[tuple[str, str]], admis: dict) -> list[str]:
    """Un texte anglais qui traduit des sources de racines distinctes, non déclaré ; une
    déclaration qui ne sert plus. Pendant de `fautesHomonymes` du serveur. PURE."""
    par: dict[str, set[str]] = {}
    for fr, en in paires:
        if fr and en and fr != en:
            par.setdefault(en, set()).add(fr)
    trouves = {en: sorted(s) for en, s in par.items() if len({racine(f) for f in s}) > 1}
    sortie = [f"homonyme : « {en} » traduit « {' », « '.join(s)} » — un mot par notion, ou le déclarer "
              "dans HOMONYMES_ADMIS avec sa raison" for en, s in sorted(trouves.items()) if en not in admis]
    return sortie + [f"HOMONYMES_ADMIS : « {en} » n'est plus un homonyme" for en in admis if en not in trouves]


def paires(source: dict, traduction: dict) -> list[tuple[str, str]]:
    """Les couples (français, anglais) d'un fichier, quantité par quantité."""
    return [(formes.get(q, formes.get("other", "")), en) for nom, formes in source.items()
            for q, en in traduction.get(nom, {}).items()]


def texte_de(element: ET.Element) -> str:
    """Le texte d'une ressource, balises comprises, échappements d'Android levés."""
    brut = "".join(element.itertext())
    return re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t"}.get(m.group(1), m.group(1)), brut)


def lire(fichier: pathlib.Path) -> dict[str, dict[str, str]]:
    """`nom → {quantité ou "": texte}` des ressources traduisibles d'un fichier."""
    sortie: dict[str, dict[str, str]] = {}
    for el in ET.parse(fichier).getroot():
        if el.get("translatable") == "false":
            continue
        if el.tag == "string":
            sortie[el.get("name")] = {"": texte_de(el)}
        elif el.tag == "plurals":
            sortie[el.get("name")] = {i.get("quantity"): texte_de(i) for i in el.findall("item")}
    return sortie


def bords(texte: str) -> tuple[bool, bool]:
    """Le texte commence-t-il, finit-il par une espace voulue (`\\u0020`, lue « u0020 ») ?"""
    return texte.startswith("u0020"), texte.endswith("u0020")


def fautes(source: dict, traduction: dict, glossaire: dict, lieu: str, servies: set) -> list[str]:
    """Les fautes d'un fichier traduit, comparé à sa source. PURE (hors `servies`)."""
    sortie = []
    for nom in sorted(set(traduction) - set(source)):
        sortie.append(f"{lieu} : « {nom} » traduit un texte qui n'existe pas")
    for nom, formes in source.items():
        if nom not in traduction:
            sortie.append(f"{lieu} : « {nom} » sans traduction anglaise")
            continue
        en = traduction[nom]
        pluriel = "" not in formes
        if pluriel:
            for q in QUANTITES_EN:
                if q not in en:
                    sortie.append(f"{lieu} : « {nom} » sans la quantité anglaise « {q} »")
        fr_ref = formes.get("other", formes.get(""))
        for q, texte_en in en.items():
            fr = formes.get(q, fr_ref)
            p_fr, p_en = sorted(PARAMETRE.findall(fr)), sorted(PARAMETRE.findall(texte_en))
            # Un « one » peut taire le nombre (« One unit ») : ses paramètres sont un sous-ensemble.
            if p_fr != p_en and not (pluriel and q == "one" and set(p_en) <= set(PARAMETRE.findall(fr_ref))):
                sortie.append(f"{lieu} : « {nom} » ({q or 'texte'}) : paramètres {p_fr} → {p_en}")
            if texte_en != texte_en.strip(" ") or bords(texte_en) != bords(fr) and nom not in BORDS:
                sortie.append(f"{lieu} : « {nom} » ({q or 'texte'}) : ses bords diffèrent du français, ou une espace "
                              "y est écrite telle quelle (Android la retire : \\u0020)")
            if bords(texte_en) != bords(fr) and nom in BORDS:
                servies.add(("B", nom))
            if normal(texte_en) == normal(fr) and re.search(r"[A-Za-zÀ-ÿ]{2}", fr):
                if nom in IDENTIQUES:
                    servies.add(("I", nom))
                else:
                    sortie.append(f"{lieu} : « {nom} » : la traduction recopie le français — la déclarer dans IDENTIQUES")
            if ACCENT.search(texte_en):
                if nom in ACCENTS:
                    servies.add(("A", nom))
                else:
                    sortie.append(f"{lieu} : « {nom} » : « {texte_en} » garde une lettre du français — la traduire ou la déclarer dans ACCENTS")
            for code, terme_fr, admises in termes_employes(fr, glossaire):
                if any(normal(a) in normal(texte_en) for a in admises):
                    continue
                if (nom, code) in HORS_GLOSSAIRE:
                    servies.add(("G", nom, code))
                    continue
                sortie.append(
                    f"{lieu} : « {nom} » → « {texte_en} » : « {terme_fr} » se traduit « {' » ou « '.join(admises)} » (glossaire, {code})"
                )
            for code in notions_employees(fr):
                if motif_anglais(NOTIONS[code][1]).search(normal(texte_en)):
                    continue
                if (nom, code) in HORS_NOTION:
                    servies.add(("N", nom, code))
                    continue
                sortie.append(f"{lieu} : « {nom} » → « {texte_en} » : se traduit « {NOTIONS[code][1]} » ({code}, NOTIONS)")
            for forme in formes_retirees(texte_en, glossaire):
                if nom in RETIREES_HORS_NOTION:
                    servies.add(("R", nom))
                    continue
                sortie.append(f"{lieu} : « {nom} » → « {texte_en} » : « {forme} » est une traduction retirée (glossaire)")
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    try:
        glossaire = json.loads((racine / GLOSSAIRE).read_text(encoding="utf-8"))["termes"]
    except (OSError, ValueError, KeyError):
        return 2, [f"❓ INCONNU : {GLOSSAIRE} illisible"]
    erreurs: list[str] = []
    servies: set = set()
    lus = 0
    couples: list[tuple[str, str]] = []
    for module in MODULES:
        res = racine / module / "src/main/res"
        for source in sorted(res.glob("values/*.xml")):
            textes = lire(source)
            if not textes:
                continue
            lus += len(textes)
            cible = res / "values-en" / source.name
            lieu = cible.relative_to(racine).as_posix()
            if not cible.exists():
                erreurs.append(f"{lieu} manque : {len(textes)} textes sans anglais")
                continue
            traduction = lire(cible)
            erreurs += fautes(textes, traduction, glossaire, lieu, servies)
            couples += paires(textes, traduction)
        for cible in sorted(res.glob("values-en/*.xml")):
            if not (res / "values" / cible.name).exists():
                erreurs.append(f"{cible.relative_to(racine).as_posix()} : aucun fichier source")
    if not lus:
        return 2, ["❓ INCONNU : aucun texte lu"]
    erreurs += [f"IDENTIQUES : « {n} » ne sert plus" for n in IDENTIQUES if ("I", n) not in servies]
    erreurs += [f"ACCENTS : « {n} » ne sert plus" for n in ACCENTS if ("A", n) not in servies]
    erreurs += [f"BORDS : « {n} » ne sert plus" for n in BORDS if ("B", n) not in servies]
    erreurs += [f"HORS_GLOSSAIRE : « {n} » / {c} ne sert plus" for n, c in HORS_GLOSSAIRE if ("G", n, c) not in servies]
    erreurs += [f"RETIREES_HORS_NOTION : « {n} » ne sert plus" for n in RETIREES_HORS_NOTION if ("R", n) not in servies]
    erreurs += [f"HORS_NOTION : « {n} » / {c} ne sert plus" for n, c in HORS_NOTION if ("N", n, c) not in servies]
    erreurs += fautes_homonymes(couples, HOMONYMES_ADMIS)
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    g = {
        "lot": {"fr": "lot", "en": "unit"},
        "syndic": {"fr": "syndic", "en": "managing agent"},
        "cs": {"fr": "CS", "en": "co-owners' council", "retirees": ["council"]},
        "conseil_syndical": {"fr": "conseil syndical", "en": "co-owners' council"},
        "ag": {"fr": "AG", "en": "general meeting", "court": "Meeting", "retirees": ["GM", "AGM"]},
        "proces_verbal": {"fr": "compte rendu", "en": "minutes"},
        "compte_rendu_d_execution": {"fr": "compte rendu", "en": "run report", "court": "report"},
        "badge": {"fr": "badge", "en": "access fob", "retirees": ["fob"]},
        "reglement_de_copropriete": {"fr": "règlement de copropriété", "en": "co-ownership rules"},
        "copropriete": {"fr": "copropriété", "en": "co-owned building"},
    }
    assert [c for c, *_ in termes_employes("Le règlement de copropriété", g)] == ["reglement_de_copropriete"]
    assert [c for c, *_ in termes_employes("Mes lots", g)] == ["lot"]
    assert termes_employes("Les cs", g) == [], "un sigle se lit à la casse près"
    assert termes_employes("Le lotissement", g) == [], "un mot plus long n'est pas le terme"
    s = lambda t: {"": t}
    cas = {
        "conforme": ({"a": s("Mes lots")}, {"a": s("My units")}, 0),
        "glossaire": ({"a": s("Le syndic")}, {"a": s("The property manager")}, 1),
        "apostrophe": ({"a": s("Le conseil syndical")}, {"a": s("The co-owners’ council")}, 0),
        "manquant": ({"a": s("Oui"), "b": s("Non")}, {"a": s("Yes")}, 1),
        "en_trop": ({"a": s("Oui")}, {"a": s("Yes"), "b": s("No")}, 1),
        "parametres": ({"a": s("%1$s lots")}, {"a": s("%1$d units")}, 1),
        "recopie": ({"a": s("Accueil")}, {"a": s("Accueil")}, 1),
        "accent": ({"a": s("Résidence")}, {"a": s("Résidence")}, 2),
        "bord_brut": ({"a": s("u0020— lot %1$s")}, {"a": s(" — unit %1$s")}, 1),
        "bord_absent": ({"a": s("u0020— lot %1$s")}, {"a": s("— unit %1$s")}, 1),
        "bord_tenu": ({"a": s("u0020— lot %1$s")}, {"a": s("u0020— unit %1$s")}, 0),
        "pluriel_one": ({"p": {"one": "%d lot", "other": "%d lots"}}, {"p": {"other": "%d units"}}, 1),
        "pluriel": ({"p": {"one": "Un lot", "many": "%d lots", "other": "%d lots"}}, {"p": {"one": "One unit", "other": "%d units"}}, 0),
        # #481 : la forme courte du glossaire est admise, une traduction retirée refusée partout.
        "court": ({"a": s("AG")}, {"a": s("Meeting")}, 0),
        "retiree_sigle": ({"a": s("AG")}, {"a": s("GM")}, 2),
        "retiree_sans_terme": ({"a": s("Le conseil a voté")}, {"a": s("The council voted")}, 1),
        "retiree_pluriel": ({"a": s("Mes badges")}, {"a": s("My fobs")}, 2),
        "retiree_masquee": ({"a": s("Le CS et ses badges")}, {"a": s("The co-owners' council and its access fobs")}, 0),
        "sigle_casse": ({"a": s("Ouvrir Gmail")}, {"a": s("Open Gmail")}, 0),
        "homonyme": ({"a": s("Le compte rendu")}, {"a": s("The report")}, 0),
        "homonyme_faux": ({"a": s("Le compte rendu")}, {"a": s("The summary")}, 1),
        # #491, #492 : une notion tranchée par le serveur hors du glossaire.
        "notion": ({"a": s("Signaler cette réponse")}, {"a": s("Report an issue with this reply")}, 0),
        "notion_ancienne": ({"a": s("Signaler cette réponse")}, {"a": s("Report this reply")}, 1),
        "notion_gestionnaire": ({"a": s("Sans le gestionnaire du site")}, {"a": s("Without the site manager")}, 1),
        "notion_mot_plus_long": ({"a": s("Les extraits signalés")}, {"a": s("The flagged excerpts")}, 0),
        "notion_mot_entier": ({"a": s("Signaler")}, {"a": s("Reissued")}, 1),
    }
    for nom, (src, tr, attendu) in cas.items():
        trouve = len(fautes(src, tr, g, "x.xml", set()))
        assert trouve == attendu, f"autotest {nom} : {trouve} fautes, {attendu} attendue(s)"
    h = lambda *p: len(fautes_homonymes(list(p), {}))
    assert h(("Titre", "Title"), ("Civilité", "Title")) == 1, "deux notions, un mot"
    assert h(("Annulé", "Cancelled"), ("Annulée", "Cancelled"), ("Annulés", "Cancelled")) == 0, "l'accord n'en est pas"
    assert h(("Ne la lit", "Reads it"), ("Ne le lit", "Reads it")) == 0, "l'article s'accorde"
    assert h(("FAQ", "FAQ"), ("Aide", "FAQ")) == 0, "un texte non traduit ne compte pas"
    assert len(fautes_homonymes([("Titre", "Heading")], {"Heading": "x"})) == 1, "une déclaration qui ne sert plus"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_traductions --autotest : manques, paramètres, recopies, glossaire, traductions retirées, notions et homonymes refusés")


def main() -> int:
    autotest()
    if "--autotest" in sys.argv:
        return 0
    code, erreurs = juger(RACINE)
    for e in erreurs:
        print(("❌ " if code == 1 else "") + e, file=sys.stderr)
    if code == 0:
        print("✅ traductions : values-en complet, fidèle à ses textes, au glossaire et aux notions du serveur, sans homonyme")
    return code


if __name__ == "__main__":
    sys.exit(main())
