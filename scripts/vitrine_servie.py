# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La VITRINE SERVIE (#600) : chaque copie embarquée de la vitrine est comparée à ce que
coprofirst.fr SERT à l'adresse que l'app lit — jamais à la pointe de la branche principale
du site, qui peut attendre son déploiement.

Seul se compare ce que l'app LIT (#726) : les champs de `ContenuDuSite` et de `BlocDeContenu`, tirés
de leur déclaration en Kotlin. Une capture refaite ou un lien changé sur le site n'y change rien, et
ne rougit pas ; un champ que l'app se met à lire se compare aussitôt. La déclaration illisible : INCONNU.

`importer-vitrine.sh --verifier` (CI) compare la copie au commit ÉPINGLÉ (`COMMIT`) : un épinglage
en retard reste vert indéfiniment. Le 17/12/2026, la copie anglaise disait encore « in French,
like the application », que le site avait retiré (coprofirst-site#221). Ce juge-ci, joué par la
concordance quotidienne (`concordance.py --vitrine`), rougit dès que le site sert autre chose ;
le remède : épingler `COMMIT` au commit servi, puis `bash scripts/importer-vitrine.sh`.

Une seule chose est RETIRÉE de la copie elle-même, comme l'iOS (`sans_mention_de_version`, coprofirst-ios#359 ;
#622) : les liens vers une release de CoproFirst (« Version 3.159.5 · 19/12/2026 »), que le site
monte à chaque version et qui dateraient le repli. Un contenu servi illisible est INCONNU.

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
MODELE = "app/src/main/java/fr/coprofirst/app/entree/vitrine/ContenuDuSite.kt"
RACINE_DU_MODELE = "ContenuDuSite"
ASSETS = "app/src/main/assets"
PAIRE = re.compile(r'adresse\s*=\s*"([^"]+)",\s*embarquee\s*=\s*"([^"]+)"')

CLASSE = re.compile(r"data class (\w+)\((.*?)\)\s*\{", re.S)
CHAMP = re.compile(r"\bval (\w+)\s*:\s*(?:List<)?(\w+)")

#: Classe du modèle → ses champs, chacun avec la classe de sa valeur, ou `None` pour une valeur simple.
Champs = dict[str, dict[str, "str | None"]]


def champs_lus(source: str) -> Champs:
    """Ce que l'app décode d'un `contenu.json`, lu dans les classes `data` de `ContenuDuSite.kt`. Vide si la racine
    manque, ou si un nom du JSON s'écrit à part (`@SerialName`), que ce lecteur ne sait pas suivre."""
    classes = {nom: CHAMP.findall(corps) for nom, corps in CLASSE.findall(source)}
    if not classes.get(RACINE_DU_MODELE) or "@SerialName" in source:
        return {}
    return {nom: {champ: type_ if type_ in classes else None for champ, type_ in champs} for nom, champs in classes.items()}


def ce_que_l_app_lit(valeur: object, champs: Champs, classe: str | None = RACINE_DU_MODELE) -> object:
    """`valeur` réduite aux champs que l'app décode, à toute profondeur."""
    if classe is None:
        return valeur
    if isinstance(valeur, list):
        return [ce_que_l_app_lit(v, champs, classe) for v in valeur]
    if not isinstance(valeur, dict):
        return valeur
    return {cle: ce_que_l_app_lit(v, champs, champs[classe][cle]) for cle, v in valeur.items() if cle in champs[classe]}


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
           embarque: Callable[[str], bytes | None], champs: Champs) -> tuple[list[str], list[str]]:
    """(rouges, inconnus) : une copie dont l'app lirait autre chose que de ce qui est servi ; une
    adresse ou une copie illisible."""
    def lu(brut: bytes | None) -> object:
        copie = copie_embarquee(brut)
        return None if copie is None else ce_que_l_app_lit(json.loads(copie), champs)

    rouges, inconnus = [], []
    for adresse, copie in couples:
        en_ligne, local = lu(servi(adresse)), lu(embarque(copie))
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
    champs = champs_lus((racine / MODELE).read_text(encoding="utf-8"))
    if not champs:
        return INCONNU, [f"❓ INCONNU : les champs que l'app lit ne se trouvent pas dans {MODELE}"]

    def embarque(copie: str) -> bytes | None:
        chemin = racine / ASSETS / copie
        return chemin.read_bytes() if chemin.is_file() else None

    rouges, inconnus = ecarts(couples, servi, embarque, champs)
    lignes = [f"- `{copie}` ← {adresse}" for adresse, copie in couples] + [""]
    lignes += [f"❌ {r}" for r in rouges] + [f"❓ INCONNU : {i}" for i in inconnus]
    code = ROUGE if rouges else INCONNU if inconnus else 0
    if code == 0:
        lignes.append(f"✅ Les {len(couples)} copies de la vitrine disent ce que sert le site.")
    return code, lignes


def _contenu(texte: str, *liens: dict, **element: object) -> bytes:
    """Un `contenu.json` d'essai, dans la forme du site."""
    section = {"id": "pied", "textes": [texte], "liens": list(liens), "elements": [{"id": "plan", "titre": "Plan", **element}]}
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
    modele = ("data class ContenuDuSite(val format: Int, val sections: List<BlocDeContenu>) {\n}\n"
              "data class BlocDeContenu(\n val id: String,\n val titre: String? = null,\n"
              " val textes: List<String> = emptyList(),\n val elements: List<BlocDeContenu> = emptyList(),\n) {")
    champs = champs_lus(modele)
    assert champs == {"ContenuDuSite": {"format": None, "sections": "BlocDeContenu"},
                      "BlocDeContenu": {"id": None, "titre": None, "textes": None, "elements": "BlocDeContenu"}}, champs
    assert champs_lus("rien") == {} and champs_lus('@SerialName("x")\n' + modele) == {}, "un modèle illisible ne juge rien"
    assert ecarts(couples, site.get, copies.get, champs) == ([], [])
    # Le site monte sa version : la copie reste celle qu'il sert (#622).
    monte = {**site, "https://s/c.json": _contenu("Gérez", code, v2)}
    assert ecarts(couples, monte.get, copies.get, champs) == ([], []), "la seule version ne rougit pas"
    # Ce que l'app ne lit pas non plus (#726) : une capture refaite, un autre lien, à toute profondeur.
    for muet in (_contenu("Gérez", {**code, "adresse": "https://ailleurs"}, v1), _contenu("Gérez", code, v1, image="a.jpg?v=2")):
        assert ecarts(couples, {**site, "https://s/c.json": muet}.get, copies.get, champs) == ([], []), muet
    # … jusqu'au jour où elle le lit.
    lit_l_image = champs_lus(modele.replace("val id: String,", "val id: String,\n val image: String? = null,"))
    refaite = {**site, "https://s/c.json": _contenu("Gérez", code, v1, image="a.jpg?v=2")}
    assert len(ecarts(couples, refaite.get, copies.get, lit_l_image)[0]) == 1, "un champ que l'app lit rougit"
    # Tout ce qu'elle lit rougit (#600) : un texte, le titre d'un élément, un élément de plus.
    retire = {**site, "https://s/en/c.json": _contenu("Manage, like the application", code, v1)}
    rouges, _ = ecarts(couples, retire.get, copies.get, champs)
    assert len(rouges) == 1 and "v/en/c.json diffère de https://s/en/c.json" in rouges[0], rouges
    for autre in (_contenu("Gérez", code, v1, titre="Plan des lots"), _contenu("Gérez", code, v1, elements=[{"id": "neuf"}])):
        assert len(ecarts(couples, {**site, "https://s/c.json": autre}.get, copies.get, champs)[0]) == 1, autre
    # Illisible : INCONNU, jamais vert.
    _, inconnus = ecarts(couples, {"https://s/c.json": site["https://s/c.json"]}.get, copies.get, champs)
    assert inconnus == ["https://s/en/c.json illisible"], inconnus
    for brut in (b"pas du json", b"[]", b'{"sections": "x"}', b'{"sections": [{"liens": [1]}]}'):
        assert copie_embarquee(brut) is None, brut
        _, inconnus = ecarts(couples, {**site, "https://s/c.json": brut}.get, copies.get, champs)
        assert inconnus == ["https://s/c.json illisible"], (brut, inconnus)


if __name__ == "__main__":
    # importer-vitrine.sh : le contenu lu au commit (entrée standard) → la copie à embarquer (sortie).
    sortie = copie_embarquee(sys.stdin.buffer.read()) if sys.argv[1:] == ["--copie"] else None
    if sortie is None:
        print("❓ INCONNU : contenu illisible (usage : vitrine_servie.py --copie < contenu.json)", file=sys.stderr)
        sys.exit(INCONNU)
    sys.stdout.buffer.write(sortie)
