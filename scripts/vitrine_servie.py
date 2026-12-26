# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La VITRINE SERVIE (#600) : chaque copie embarquée de la vitrine est comparée, à l'octet près, à ce
que coprofirst.fr SERT à l'adresse que l'app lit — jamais à la pointe de la branche principale
du site, qui peut attendre son déploiement.

`importer-vitrine.sh --verifier` (CI) compare la copie au commit ÉPINGLÉ (`COMMIT`) : un épinglage
en retard reste vert indéfiniment. Le 17/12/2026, la copie anglaise disait encore « in French,
like the application », que le site avait retiré (coprofirst-site#221). Ce juge-ci, joué par la
concordance quotidienne (`concordance.py --vitrine`), rougit dès que le site sert autre chose ;
le remède : épingler `COMMIT` au commit servi, puis `bash scripts/importer-vitrine.sh`.

Une seule chose est RETIRÉE de la copie, comme l'iOS (`sans_mention_de_version`, coprofirst-ios#359 ;
#622) : les liens vers une release de CoproFirst (« Version 3.159.5 · 19/12/2026 »), que le site
monte à chaque version et qui dateraient le repli — l'app ne lit pas les `liens`. Le contenu servi
est comparé sans eux, dans la même mise en forme : tout autre écart rougit ; un contenu servi illisible est INCONNU.

Les paires (adresse, copie) se lisent dans `ContenuVitrine.sources`, la liste que l'app relit :
rien n'est recopié ici. Une adresse illisible, ou aucune paire lue : INCONNU, jamais vert.
"""

from __future__ import annotations

import json
import pathlib
import re
import sys
from typing import Callable

ROUGE, INCONNU = 1, 2
SOURCES = "app/src/main/java/fr/coprofirst/app/entree/vitrine/PagesVitrine.kt"
ASSETS = "app/src/main/assets"
PAIRE = re.compile(r'adresse\s*=\s*"([^"]+)",\s*embarquee\s*=\s*"([^"]+)"')


def paires(source: str) -> list[tuple[str, str]]:
    """(adresse servie, copie embarquée) de chaque langue, dans l'ordre de `ContenuVitrine.sources`."""
    return PAIRE.findall(source)


def sans_mention_de_version(donnees: dict) -> dict:
    """Le contenu sans les liens vers une release (`…/releases/tag/v…`) : ils dateraient la copie."""
    sections = []
    for section in donnees["sections"]:
        liens = section.get("liens")
        if isinstance(liens, list):
            garde = [l for l in liens if "/releases/tag/" not in str(l.get("adresse", ""))]
            section = {**section, "liens": garde}
        sections.append(section)
    return {**donnees, "sections": sections}


def une_section_par_ligne(donnees: dict) -> str:
    """Le même JSON : l'en-tête sur une ligne, puis une section par ligne."""
    tete = {cle: valeur for cle, valeur in donnees.items() if cle != "sections"}
    compact = json.dumps(tete, ensure_ascii=False, separators=(",", ":"))
    lignes = [json.dumps(s, ensure_ascii=False, separators=(",", ":")) for s in donnees["sections"]]
    texte = compact[:-1] + ',"sections":[\n' + ",\n".join(lignes) + "\n]}"
    if json.loads(texte) != donnees:
        raise SystemExit("❌ vitrine : la réécriture du JSON en change le contenu")
    return texte


def copie_embarquee(brut: bytes | None) -> bytes | None:
    """La copie à embarquer d'un `contenu.json` : le même, sans mention de version, une
    section par ligne comme l'iOS (#725 : un diff dit quelle section change) ; `None` s'il est illisible."""
    if brut is None:
        return None
    try:
        donnees = json.loads(brut.decode("utf-8"))
        if not isinstance(donnees, dict) or not isinstance(donnees.get("sections"), list):
            return None
        return (une_section_par_ligne(sans_mention_de_version(donnees)) + "\n").encode("utf-8")
    except (UnicodeDecodeError, ValueError, AttributeError, TypeError):
        return None


def ecarts(couples: list[tuple[str, str]], servi: Callable[[str], bytes | None],
           embarque: Callable[[str], bytes | None]) -> tuple[list[str], list[str]]:
    """(rouges, inconnus) : une copie qui diffère de ce qui est servi (sans mention de version) ; une
    adresse ou une copie illisible."""
    rouges, inconnus = [], []
    for adresse, copie in couples:
        en_ligne, local = copie_embarquee(servi(adresse)), embarque(copie)
        if en_ligne is None or local is None:
            inconnus.append(f"{adresse if en_ligne is None else copie} illisible")
        elif en_ligne != local:
            rouges.append(f"{ASSETS}/{copie} diffère de {adresse} : épingler `COMMIT` de "
                          "scripts/importer-vitrine.sh au commit servi, puis bash scripts/importer-vitrine.sh")
    return rouges, inconnus


def verdict(racine: pathlib.Path, servi: Callable[[str], bytes | None]) -> tuple[int, list[str]]:
    couples = paires((racine / SOURCES).read_text(encoding="utf-8"))
    if not couples:
        return INCONNU, [f"❓ INCONNU : aucune paire (adresse, embarquee) lue dans {SOURCES}"]

    def embarque(copie: str) -> bytes | None:
        chemin = racine / ASSETS / copie
        return chemin.read_bytes() if chemin.is_file() else None

    rouges, inconnus = ecarts(couples, servi, embarque)
    lignes = [f"- `{copie}` ← {adresse}" for adresse, copie in couples] + [""]
    lignes += [f"❌ {r}" for r in rouges] + [f"❓ INCONNU : {i}" for i in inconnus]
    code = ROUGE if rouges else INCONNU if inconnus else 0
    if code == 0:
        lignes.append(f"✅ Les {len(couples)} copies de la vitrine sont celles que sert le site.")
    return code, lignes


def _contenu(texte: str, *liens: dict) -> bytes:
    """Un `contenu.json` d'essai, dans la forme du site."""
    section = {"id": "pied", "textes": [texte], "liens": list(liens)}
    return (json.dumps({"format": 1, "sections": [section]}, ensure_ascii=False, indent=1) + "\n").encode()


def autotest() -> None:
    source = ('SourceVitrine(\n adresse = "https://s/c.json",\n embarquee = "v/c.json",\n'
              ' cache = "x")\nSourceVitrine(adresse = "https://s/en/c.json", embarquee = "v/en/c.json")')
    couples = paires(source)
    assert couples == [("https://s/c.json", "v/c.json"), ("https://s/en/c.json", "v/en/c.json")], couples
    assert paires("rien") == []
    code = {"texte": "Code", "adresse": "https://github.com/x/coprofirst"}
    v1 = {"texte": "Version 3.159.5 · 19/12/2026", "adresse": "https://github.com/x/releases/tag/v3.159.5"}
    v2 = {"texte": "Version 4.0.1 · 20/12/2026", "adresse": "https://github.com/x/releases/tag/v4.0.1"}
    site = {"https://s/c.json": _contenu("Gérez", code, v1), "https://s/en/c.json": _contenu("Manage", code, v1)}
    copies = {"v/c.json": copie_embarquee(site["https://s/c.json"]),
              "v/en/c.json": copie_embarquee(site["https://s/en/c.json"])}
    assert b"releases/tag" not in copies["v/c.json"] and b"github.com/x/coprofirst" in copies["v/c.json"], copies
    assert copie_embarquee(_contenu("Gérez", code)) == copies["v/c.json"], "seule la mention de version est retirée"
    assert copies["v/c.json"].count(b"\n") == 3, "l'en-tête, une section par ligne, la fermeture"
    assert ecarts(couples, site.get, copies.get) == ([], [])
    # Le site monte sa version : la copie reste celle qu'il sert (#622).
    monte = {**site, "https://s/c.json": _contenu("Gérez", code, v2)}
    assert ecarts(couples, monte.get, copies.get) == ([], []), "la seule version ne rougit pas"
    # Tout autre écart rougit (#600) : un texte, un autre lien.
    retire = {**site, "https://s/en/c.json": _contenu("Manage, like the application", code, v1)}
    rouges, _ = ecarts(couples, retire.get, copies.get)
    assert len(rouges) == 1 and "v/en/c.json diffère de https://s/en/c.json" in rouges[0], rouges
    lien = {**site, "https://s/c.json": _contenu("Gérez", {**code, "adresse": "https://ailleurs"}, v1)}
    assert len(ecarts(couples, lien.get, copies.get)[0]) == 1, "un autre lien rougit"
    # Illisible : INCONNU, jamais vert.
    _, inconnus = ecarts(couples, {"https://s/c.json": site["https://s/c.json"]}.get, copies.get)
    assert inconnus == ["https://s/en/c.json illisible"], inconnus
    for brut in (b"pas du json", b"[]", b'{"sections": "x"}', b'{"sections": [{"liens": [1]}]}'):
        assert copie_embarquee(brut) is None, brut
        _, inconnus = ecarts(couples, {**site, "https://s/c.json": brut}.get, copies.get)
        assert inconnus == ["https://s/c.json illisible"], (brut, inconnus)


if __name__ == "__main__":
    # importer-vitrine.sh : le contenu lu au commit (entrée standard) → la copie à embarquer (sortie).
    sortie = copie_embarquee(sys.stdin.buffer.read()) if sys.argv[1:] == ["--copie"] else None
    if sortie is None:
        print("❓ INCONNU : contenu illisible (usage : vitrine_servie.py --copie < contenu.json)", file=sys.stderr)
        sys.exit(INCONNU)
    sys.stdout.buffer.write(sortie)
