#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le juge des descriptifs d'onglets RELUS (#418, pendant de coprofirst-ios#402).

`python3 -I scripts/test_descriptifs.py` (joué par `verifier-depot.sh`, comme chaque
`scripts/test_*.py` ; `--autotest` seul pour les cas). Les descriptifs d'onglets se génèrent
depuis le site (`contrat/tables-clients.json`) ; quand l'écran de l'app fait moins que le site,
le texte promet un geste absent. `commun/onglets/DescriptifsRelus.kt` est le SEUL endroit qui
dit lesquels l'app tait (`tus`, avec leur raison) et lesquels elle garde après relecture
(`gardes`, sur l'empreinte du texte relu : sha256, 8 premiers chiffres, celle de l'iOS).

Le critère diffère de celui de l'iOS, qui ne classe que les onglets dont la note de
`Parite/PARITE.md` nomme le site : Android n'a pas cette matrice écrite, donc TOUT onglet que
l'app porte et dont le site sert un descriptif se classe (aucune seconde liste à tenir ; un
onglet porté demain sans relecture rougit). Les tus et les empreintes communes sont ceux de
l'iOS. Le juge refuse :
- un onglet porté, avec un descriptif, ni tu ni gardé — ou les deux ;
- un texte gardé que le site a changé (l'empreinte diffère : à relire) ;
- une ligne qui ne sert plus (onglet non porté, ou sans descriptif) ;
- une lecture de la table brute (`descriptifs[…]`, `OngletsDuSite.descriptifs`,
  `TablesMonLot.descriptifs`) dans `src/main` hors des lecteurs nommés (`LECTEURS`) ;
- zéro page ou zéro onglet porté lu : un juge qui ne lit rien ne prouve rien (INCONNU).

Les onglets portés se lisent dans le code : chaque appel `PageAOnglets(<page>, mapOf("id" to …))`
(la page : un littéral, ou une constante `const val` résolue par son nom qualifié), et les
onglets de « Mon lot » (`DroitsMonLot.ONGLET_*`), page `mon-lot`.
"""

from __future__ import annotations

import hashlib
import json
import pathlib
import re
import sys

RACINE = pathlib.Path(__file__).resolve().parent.parent
SOURCES = RACINE / "app" / "src" / "main" / "java"
TABLE = SOURCES / "fr" / "coprofirst" / "app" / "commun" / "onglets" / "DescriptifsRelus.kt"
CONTRAT = RACINE / "contrat" / "tables-clients.json"
DROITS_MON_LOT = SOURCES / "fr" / "coprofirst" / "app" / "fonctions" / "monlot" / "DroitsMonLot.kt"

# Les seuls fichiers de src/main qui lisent la table BRUTE, et pourquoi.
LECTEURS = {
    "DescriptifsRelus.kt": "la fonction elle-même",
    "PageAOnglets.kt": "le défaut de `PageAOnglets.descriptifs`, la table du site entière",
    "OngletSurLeSite.kt": "les onglets RESTÉS au site : leur descriptif décrit la page web, à juste titre",
}
LECTURE_BRUTE = re.compile(r"\bdescriptifs\s*\[|\bdescriptifs\.(?:get|getValue|getOrDefault|getOrElse|entries|values|keys|forEach|map)\b"
                           r"|OngletsDuSite\.descriptifs|TablesMonLot\.descriptifs")
CADRE_DIT_SUR_LE_SITE = "CadreAOnglets.kt"  # passe `page.descriptifs` à OngletSurLeSite, sans indexer


def empreinte(texte: str) -> str:
    return hashlib.sha256(texte.encode()).hexdigest()[:8]


def descriptifs_du_site(contrat: dict) -> dict[str, str]:
    """« page.onglet » → descriptif, pour chaque onglet de chaque page servie."""
    sortie: dict[str, str] = {}

    def parcourir(o):
        if isinstance(o, dict):
            if isinstance(o.get("onglets"), list) and "id" in o:
                for onglet in o["onglets"]:
                    texte = onglet.get("descriptif")
                    if isinstance(texte, str) and texte.strip():
                        sortie[f"{o['id']}.{onglet['id']}"] = texte
            for v in o.values():
                parcourir(v)
        elif isinstance(o, list):
            for v in o:
                parcourir(v)

    parcourir(contrat)
    return sortie


def sans_commentaires(texte: str) -> str:
    texte = re.sub(r"/\*.*?\*/", "", texte, flags=re.S)
    return re.sub(r"//[^\n]*", "", texte)


def constantes(fichiers: dict[str, str]) -> dict[str, str]:
    """Le nom qualifié d'une `const val` (« Objet.NOM », et « NOM » au niveau du fichier) → sa valeur."""
    sortie: dict[str, str] = {}
    declaration = re.compile(r"\s*(?:(?:internal|private|sealed|data|enum|abstract|open)\s+)*(?:object|class|interface)\s+(\w+)")
    for texte in fichiers.values():
        # La pile des blocs ouverts (nom, profondeur à son ouverture), comptée sur le texte sans ses
        # chaînes ; un objet compagnon (sans nom) laisse ses constantes à la classe qui l'entoure.
        pile: list[tuple[str | None, int]] = []
        profondeur = 0
        for brute, ligne in zip(sans_commentaires(texte).splitlines(),
                                sans_commentaires(re.sub(r'"(?:[^"\\]|\\.)*"', '""', texte)).splitlines()):
            m = re.match(r"\s*(?:(?:internal|private)\s+)?const val (\w+)\s*=\s*\"([^\"]*)\"", brute)
            if m:
                noms = [n for n, _ in pile if n]
                sortie.setdefault(f"{noms[-1]}.{m.group(1)}" if noms else m.group(1), m.group(2))
            d = declaration.match(ligne)
            if d and "{" in ligne:
                pile.append((d.group(1), profondeur))
            elif re.match(r"\s*companion object\b", ligne) and "{" in ligne:
                pile.append((None, profondeur))
            profondeur += ligne.count("{") - ligne.count("}")
            while pile and profondeur <= pile[-1][1]:
                pile.pop()
    return sortie


def appel(texte: str, debut: int) -> str:
    """Le texte de l'appel ouvert à `debut` (sur sa parenthèse), jusqu'à sa parenthèse fermante."""
    profondeur = 0
    for i in range(debut, len(texte)):
        if texte[i] == "(":
            profondeur += 1
        elif texte[i] == ")":
            profondeur -= 1
            if profondeur == 0:
                return texte[debut + 1:i]
    raise ValueError("appel PageAOnglets non fermé")


def onglets_portes(fichiers: dict[str, str], droits_mon_lot: str) -> tuple[dict[str, set[str]], list[str]]:
    """page → onglets portés, et les fautes de lecture (page non résolue)."""
    consts = constantes(fichiers)
    pages: dict[str, set[str]] = {}
    fautes: list[str] = []
    for chemin, brut in fichiers.items():
        texte = sans_commentaires(brut)
        # Les parenthèses se comptent sur le texte aux chaînes vidées (même longueur : les positions valent).
        vide = re.sub(r'"(?:[^"\\]|\\.)*"', lambda c: '"' + " " * (len(c.group(0)) - 2) + '"', texte)
        for m in re.finditer(r"\bPageAOnglets\s*\(", texte):
            if re.search(r"class\s+$", texte[:m.start()]):
                continue  # la déclaration de la classe
            fin = len(appel(vide, m.end() - 1))
            corps = texte[m.end():m.end() + fin]
            premier = corps.split(",", 1)[0].strip()
            if premier.startswith("id ="):
                premier = premier[4:].strip()
            if premier.startswith('"'):
                page = premier.strip('"')
            elif "." in premier:
                page = consts.get(premier)  # « Objet.NOM », qualifié : plusieurs `PAGE` existent
            else:
                locales = {v for k, v in constantes({chemin: brut}).items() if k.split(".")[-1] == premier}
                page = locales.pop() if len(locales) == 1 else consts.get(premier)
            if not page:
                fautes.append(f"{chemin} : la page de « PageAOnglets({premier}, …) » ne se résout pas")
                continue
            pages.setdefault(page, set()).update(re.findall(r"\"([\w-]+)\"\s+to\s*\{", corps))
    mon_lot = set(re.findall(r"const val ONGLET_\w+\s*=\s*\"([\w-]+)\"", sans_commentaires(droits_mon_lot)))
    if mon_lot:
        pages["mon-lot"] = mon_lot
    return pages, fautes


def table_relue(texte: str) -> tuple[dict[str, str], dict[str, str]]:
    """(tus : clé → raison, gardes : clé → empreinte), lus dans les blocs `val tus` et `val gardes`."""
    def bloc(nom: str) -> dict[str, str]:
        m = re.search(rf"val {nom}\b[^=]*=\s*mapOf\((.*?)\n\s*\)", texte, flags=re.S)
        if not m:
            return {}
        return dict(re.findall(r"\"([\w-]+\.[\w-]+)\"\s+to\s+\"((?:[^\"\\]|\\.)*)\"", m.group(1)))
    return bloc("tus"), bloc("gardes")


def juger(site: dict[str, str], portes: dict[str, set[str]], tus: dict[str, str], gardes: dict[str, str],
          lectures: dict[str, str]) -> list[str]:
    fautes: list[str] = []
    if not site:
        return ["aucun descriptif lu dans le contrat : le juge ne prouverait rien (INCONNU)"]
    if not portes or not any(portes.values()):
        return ["aucun onglet porté lu dans le code : le juge ne prouverait rien (INCONNU)"]
    attendus = {f"{p}.{o}" for p, ids in portes.items() for o in ids if f"{p}.{o}" in site}
    for cle in sorted(attendus):
        if cle in tus and cle in gardes:
            fautes.append(f"{cle} : tu ET gardé — l'un ou l'autre")
        elif cle not in tus and cle not in gardes:
            fautes.append(f"{cle} : porté par l'app, son descriptif n'est ni tu ni gardé — relire le texte contre l'écran "
                          f"(empreinte {empreinte(site[cle])})")
        elif cle in gardes and gardes[cle] != empreinte(site[cle]):
            fautes.append(f"{cle} : le site a changé le texte gardé (empreinte {empreinte(site[cle])}, relue {gardes[cle]}) — à relire")
    for cle in sorted((set(tus) | set(gardes)) - attendus):
        fautes.append(f"{cle} : la ligne ne sert plus (onglet non porté, ou sans descriptif) — la retirer")
    for cle, raison in tus.items():
        if not raison.strip():
            fautes.append(f"{cle} : tu sans raison")
    for chemin, texte in sorted(lectures.items()):
        nom = pathlib.Path(chemin).name
        if nom in LECTEURS:
            continue
        for n, ligne in enumerate(sans_commentaires(texte).splitlines(), 1):
            if LECTURE_BRUTE.search(ligne):
                fautes.append(f"{chemin}:{n} : la table brute se lit hors de DescriptifsRelus.affiche — {ligne.strip()}")
    return fautes


def lire_sources() -> dict[str, str]:
    return {str(f.relative_to(RACINE)): f.read_text(encoding="utf-8") for f in sorted(SOURCES.rglob("*.kt"))}


def principal() -> int:
    if not TABLE.exists():
        print(f"❌ descriptifs : {TABLE.relative_to(RACINE)} absent — aucun descriptif n'est relu (#418)")
        return 1
    sources = lire_sources()
    site = descriptifs_du_site(json.loads(CONTRAT.read_text(encoding="utf-8")))
    portes, fautes = onglets_portes(sources, DROITS_MON_LOT.read_text(encoding="utf-8"))
    tus, gardes = table_relue(TABLE.read_text(encoding="utf-8"))
    fautes += juger(site, portes, tus, gardes, sources)
    if fautes:
        print("❌ descriptifs relus (#418) :\n  " + "\n  ".join(fautes))
        return 1
    n = sum(len(v) for v in portes.values())
    print(f"✅ descriptifs : {n} onglets portés sur {len(portes)} pages, {len(tus)} tus, {len(gardes)} gardés, "
          "aucune lecture brute hors des lecteurs nommés")
    return 0


def autotest() -> bool:
    site = {"p.a": "Texte A", "p.b": "Texte B", "q.c": "Texte C"}
    portes = {"p": {"a", "b"}}
    ok = {"p.b": empreinte("Texte B")}
    cas = [
        ("tout classé : vert", juger(site, portes, {"p.a": "promet X"}, ok, {}), False),
        ("onglet porté non classé", juger(site, portes, {}, ok, {}), True),
        ("tu et gardé", juger(site, portes, {"p.a": "x"}, {**ok, "p.a": empreinte("Texte A")}, {}), True),
        ("texte gardé changé", juger(site, portes, {"p.a": "x"}, {"p.b": "00000000"}, {}), True),
        ("ligne qui ne sert plus", juger(site, portes, {"p.a": "x", "q.c": "y"}, ok, {}), True),
        ("tu sans raison", juger(site, portes, {"p.a": " "}, ok, {}), True),
        ("lecture brute", juger(site, portes, {"p.a": "x"}, ok, {"X/Ecran.kt": "val d = page.descriptifs[id]"}), True),
        ("lecture brute par getValue", juger(site, portes, {"p.a": "x"}, ok, {"X/E.kt": "page.descriptifs.getValue(id)"}), True),
        ("lecteur nommé permis", juger(site, portes, {"p.a": "x"}, ok, {"X/OngletSurLeSite.kt": "descriptifs[o.id]"}), False),
        ("rien de porté : INCONNU", juger(site, {}, {}, {}, {}), True),
        ("rien au site : INCONNU", juger({}, portes, {}, {}, {}), True),
    ]
    fichiers = {
        "A.kt": 'object EcranA {\n    const val PAGE = "admin"\n    fun page() = PageAOnglets(\n        PAGE,\n'
                '        mapOf("a" to { x -> Un(x) }, "b" to { x -> Deux(x) }),\n    )\n}\n',
        "B.kt": '/** PageAOnglets("faux", mapOf("z" to { })) */\nval P = PageAOnglets("espace-cs", mapOf("v" to { o -> V(o, ")") }, "w" to { o -> W(o) }))\n',
        "C.kt": "class PageAOnglets(\n    val id: String,\n)\n",        "D.kt": 'sealed interface Acces {\n    data class F(val m: String) : Acces\n\n    companion object {\n'
                '        const val PAGE = "communaute"\n    }\n}\nval Q = PageAOnglets(Acces.PAGE, mapOf("s" to { o -> S(o) }))\n',
    }
    lus, fautes = onglets_portes(fichiers, 'const val ONGLET_LOTS = "lots"\n')
    cas.append(("lecture des appels (constante, littéral, commentaire ignoré)",
                [] if lus == {"admin": {"a", "b"}, "espace-cs": {"v", "w"}, "communaute": {"s"}, "mon-lot": {"lots"}} and not fautes else ["écart"], False))
    tus, gardes = table_relue('val tus: Map<String, String> = mapOf(\n    "p.a" to "promet \\"X\\"",\n)\n'
                              'val gardes: Map<String, String> = mapOf(\n    "p.b" to "1234abcd",\n)\n')
    cas.append(("lecture de la table", [] if tus == {"p.a": 'promet \\"X\\"'} and gardes == {"p.b": "1234abcd"} else ["écart"], False))
    bons = True
    for nom, fautes_cas, attendu in cas:
        if bool(fautes_cas) != attendu:
            bons = False
            print(f"❌ autotest descriptifs : « {nom} » — attendu {'un refus' if attendu else 'vert'}, obtenu {fautes_cas}")
    return bons


if __name__ == "__main__":
    if not autotest():
        sys.exit(1)
    if "--autotest" in sys.argv:
        print("✅ autotest descriptifs")
        sys.exit(0)
    sys.exit(principal())
