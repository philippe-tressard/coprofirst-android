# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La VITRINE SERVIE (#600) : chaque copie embarquée de la vitrine est comparée, à l'octet, à ce
que coprofirst.fr SERT à l'adresse que l'app lit — jamais à la pointe de la branche principale
du site, qui peut attendre son déploiement.

`importer-vitrine.sh --verifier` (CI) compare la copie au commit ÉPINGLÉ (`COMMIT`) : un épinglage
en retard reste vert indéfiniment. Le 17/12/2026, la copie anglaise disait encore « in French,
like the application », que le site avait retiré (coprofirst-site#221). Ce juge-ci, joué par la
concordance quotidienne (`concordance.py --vitrine`), rougit dès que le site sert autre chose ;
le remède : épingler `COMMIT` au commit servi, puis `bash scripts/importer-vitrine.sh`.

Les paires (adresse, copie) se lisent dans `ContenuVitrine.sources`, la liste que l'app relit :
rien n'est recopié ici. Une adresse illisible, ou aucune paire lue : INCONNU, jamais vert.
"""

from __future__ import annotations

import pathlib
import re
from typing import Callable

ROUGE, INCONNU = 1, 2
SOURCES = "app/src/main/java/fr/coprofirst/app/entree/vitrine/PagesVitrine.kt"
ASSETS = "app/src/main/assets"
PAIRE = re.compile(r'adresse\s*=\s*"([^"]+)",\s*embarquee\s*=\s*"([^"]+)"')


def paires(source: str) -> list[tuple[str, str]]:
    """(adresse servie, copie embarquée) de chaque langue, dans l'ordre de `ContenuVitrine.sources`."""
    return PAIRE.findall(source)


def ecarts(couples: list[tuple[str, str]], servi: Callable[[str], bytes | None],
           embarque: Callable[[str], bytes | None]) -> tuple[list[str], list[str]]:
    """(rouges, inconnus) : une copie qui diffère de ce qui est servi ; une adresse ou une copie illisible."""
    rouges, inconnus = [], []
    for adresse, copie in couples:
        en_ligne, local = servi(adresse), embarque(copie)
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


def autotest() -> None:
    source = ('SourceVitrine(\n adresse = "https://s/c.json",\n embarquee = "v/c.json",\n'
              ' cache = "x")\nSourceVitrine(adresse = "https://s/en/c.json", embarquee = "v/en/c.json")')
    couples = paires(source)
    assert couples == [("https://s/c.json", "v/c.json"), ("https://s/en/c.json", "v/en/c.json")], couples
    site = {"https://s/c.json": b"fr", "https://s/en/c.json": b"en"}
    assert ecarts(couples, site.get, {"v/c.json": b"fr", "v/en/c.json": b"en"}.get) == ([], [])
    rouges, _ = ecarts(couples, site.get, {"v/c.json": b"fr", "v/en/c.json": b"like the application"}.get)
    assert len(rouges) == 1 and "v/en/c.json diffère de https://s/en/c.json" in rouges[0], rouges
    _, inconnus = ecarts(couples, {"https://s/c.json": b"fr"}.get, {"v/c.json": b"fr", "v/en/c.json": b"en"}.get)
    assert inconnus == ["https://s/en/c.json illisible"], inconnus
    assert paires("rien") == []
