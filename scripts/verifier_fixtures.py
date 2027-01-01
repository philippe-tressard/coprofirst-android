#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les réponses SIMULÉES jugées contre le schéma du SERVEUR (#30), comme
`scripts/verifier-fixtures.py` de l'iOS.

Bogue de l'iOS, 05/11/2026 : l'API simulée servait un champ que la route n'a jamais servi ;
les tests étaient verts, l'appareil affichait une erreur. Chaque réponse écrite dans
`app/src/debug/**/*.kt` (`val NOM = \"\"\"…\"\"\"`) déclare donc, dans le commentaire qui
la précède, ce qu'elle est :

    /** GET /lots/mes-lots → `[LotRead]`. */
    /** GET /auth/me → `UserRead`. */
    /** Le refus du serveur (400) → erreur. */

et ce juge la confronte à `components/schemas` du contrat, à tous les niveaux : un champ
que le serveur ne sert pas, un champ requis absent, une valeur hors de son énumération,
un type faux font échouer. Une réponse sans déclaration échoue aussi : elle échapperait
au juge. Une `erreur` est le corps d'un refus de FastAPI (`{"detail": …}`).

Un horodatage s'y sert avec son fuseau, comme le serveur (« Z », #552) : nu, il échoue — dans une
réponse jugée, et partout ailleurs dans les doublures (`compte(…, "2026-11-06T08:00:00")`, `jour("…")`),
que le juge des réponses ne lit pas.

Un champ greffé au-dessus du plancher (`CHAMPS` de `contrat/plancher.env`, #412) est un champ
que le serveur sert : il se juge au schéma de `contrat/au-dessus/openapi.json` (#577).

Une réponse peut citer une autre réponse du MÊME fichier (`$DEMANDE`) : elle se juge
remplacée. Tout autre modèle Kotlin (`${f(x)}`, une variable) ne se juge pas : la réponse
s'écrit en entier. Hors du juge, nommément : les réponses construites par une fonction
(`suivi(…)`, `moi(…)`) — à écrire en entier quand on y touche.

Usage : verifier_fixtures.py [contrat.json]   (par défaut contrat/openapi.json)
"""

from __future__ import annotations

import json
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from concordance import lire_env  # noqa: E402 — la seule lecture de plancher.env

RACINE = pathlib.Path(__file__).resolve().parent.parent
REPONSE = re.compile(r'(/\*\*(?:(?!\*/).)*\*/)?\s*(?:(?:private|internal)\s+)?(?:const\s+)?val\s+(\w+)(?:\s*:\s*String)?\s*=\s*"""(.*?)"""',
                     flags=re.S)
DECLARATION = re.compile(r"→\s*(?:`(\[?)([A-Z]\w*)\]?`|(erreur))")
#: Un horodatage sans fuseau : le serveur ajoute « Z » à toute date d'une réponse (`UTCJSONResponse`,
#: coprofirst v3.149.3) ; une réponse simulée le sert comme lui (#552 ; parité attendue : coprofirst-ios#603).
NAIF = re.compile(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?")
NU_DANS_LE_CODE = re.compile(r'"\d{4}-\d{2}-[^"\s]{1,8}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?"')
TYPES = {"string": str, "integer": int, "number": (int, float), "boolean": bool, "array": list, "object": dict}


def reponses(texte: str) -> list[tuple[str, str | None, str]]:
    """(nom, déclaration du commentaire ou None, JSON) de chaque réponse écrite."""
    return [(m.group(2), m.group(1), m.group(3)) for m in REPONSE.finditer(texte)]


def juger(valeur, schema: dict, schemas: dict, chemin: str) -> list[str]:
    """Les écarts de `valeur` au schéma ; vide : conforme."""
    if "$ref" in schema:
        return juger(valeur, schemas[schema["$ref"].rsplit("/", 1)[-1]], schemas, chemin)
    for cle in ("anyOf", "oneOf"):
        if cle in schema:
            essais = [juger(valeur, s, schemas, chemin) for s in schema[cle]]
            return [] if any(not e for e in essais) else min(essais, key=len)
    if "allOf" in schema:
        return [e for s in schema["allOf"] for e in juger(valeur, s, schemas, chemin)]
    if "enum" in schema and valeur not in schema["enum"]:
        return [f"{chemin} : {valeur!r} hors de l'énumération {schema['enum']}"]
    genre = schema.get("type")
    if genre == "string" and isinstance(valeur, str) and NAIF.fullmatch(valeur):
        sorte = "date-time" if schema.get("format") == "date-time" else "texte"
        return [f"{chemin} : horodatage sans fuseau {valeur!r} ({sorte}) — le serveur sert « Z » (#552)"]
    if genre == "null":
        return [] if valeur is None else [f"{chemin} : null attendu"]
    if genre in TYPES:
        attendu = TYPES[genre]
        if not isinstance(valeur, attendu) or (genre in ("integer", "number") and isinstance(valeur, bool)):
            return [f"{chemin} : {genre} attendu, {type(valeur).__name__} servi"]
    if isinstance(valeur, list) and "items" in schema:
        return [e for i, v in enumerate(valeur) for e in juger(v, schema["items"], schemas, f"{chemin}[{i}]")]
    if isinstance(valeur, dict) and ("properties" in schema or genre == "object"):
        proprietes = schema.get("properties", {})
        ecarts = [f"{chemin}.{c} : requis, absent" for c in schema.get("required", []) if c not in valeur]
        libre = schema.get("additionalProperties")
        for cle, v in valeur.items():
            if cle in proprietes:
                ecarts += juger(v, proprietes[cle], schemas, f"{chemin}.{cle}")
            elif isinstance(libre, dict):
                ecarts += juger(v, libre, schemas, f"{chemin}.{cle}")
            elif not libre:
                ecarts.append(f"{chemin}.{cle} : champ que le serveur ne sert pas")
        return ecarts
    return []


def verifier(fichiers: dict[str, str], schemas: dict) -> list[str]:
    erreurs = []
    for nom_fichier, texte in sorted(fichiers.items()):
        connues = {nom: corps for nom, _, corps in reponses(texte)}
        for nom, commentaire, corps in reponses(texte):
            ou = f"{nom_fichier} › {nom}"
            corps = re.sub(r"\$\{([A-Z][A-Z0-9_]*)\}|\$([A-Z][A-Z0-9_]*)",
                           lambda m: connues.get(m.group(1) or m.group(2), m.group(0)), corps)
            if re.search(r"\$[{A-Za-z_]", corps):
                erreurs.append(f"{ou} : modèle Kotlin dans la réponse — l'écrire en entier")
                continue
            declaration = DECLARATION.search(commentaire or "")
            if not declaration:
                erreurs.append(f"{ou} : aucune déclaration (→ `Schéma`, → `[Schéma]` ou → erreur)")
                continue
            try:
                valeur = json.loads(corps)
            except ValueError as e:
                erreurs.append(f"{ou} : JSON illisible ({e})")
                continue
            liste, schema_nom, erreur = declaration.groups()
            if erreur:
                if not (isinstance(valeur, dict) and "detail" in valeur):
                    erreurs.append(f"{ou} : une erreur porte « detail »")
                continue
            if schema_nom not in schemas:
                erreurs.append(f"{ou} : schéma `{schema_nom}` absent du contrat")
                continue
            schema = {"type": "array", "items": {"$ref": f"#/components/schemas/{schema_nom}"}} if liste \
                else {"$ref": f"#/components/schemas/{schema_nom}"}
            erreurs += [f"{ou} : {e}" for e in juger(valeur, schema, schemas, "$")]
    return erreurs


def horodatages_nus(fichiers: dict[str, str]) -> list[str]:
    """Les horodatages sans fuseau écrits hors des réponses jugées (paramètre, constante, modèle `${id}`)."""
    return [f"{nom} : {n} : horodatage sans fuseau {m.group(0)} — le serveur sert « Z » (#552)"
            for nom, texte in sorted(fichiers.items())
            for n, ligne in enumerate(hors_des_reponses(texte).splitlines(), 1) for m in NU_DANS_LE_CODE.finditer(ligne)]


def hors_des_reponses(texte: str) -> str:
    """Le texte, chaque réponse jugée blanchie (ses lignes gardées, pour que les numéros restent justes)."""
    return REPONSE.sub(lambda m: "\n" * m.group(0).count("\n"), texte)


def cites(noeud) -> list[str]:
    """Les schémas qu'un nœud du contrat cite (`$ref`), à toute profondeur."""
    return re.findall(r"#/components/schemas/(\w+)", json.dumps(noeud))


def greffer(schemas: dict, env: dict[str, str], au_dessus: pathlib.Path) -> dict:
    """Les schémas du plancher, plus les champs de `CHAMPS` lus au contrat d'au-dessus, et les schémas
    neufs qu'ils citent (#632 : `personne_exterieure` cite `PersonneExterieureOut`) — comme ceux des routes de
    `GREFFES` (#636) et des méthodes de `METHODES` (#798) —, et les valeurs de `VALEURS` (#803), comme la greffe du build (celles d'un paramètre de requête n'y sont
    pas : une réponse n'en porte aucun) ; un schéma du
    plancher n'est jamais remplacé. Un champ de `FACULTATIFS` (#661) n'y est plus requis : l'installation que la porte ouvre peut ne pas le servir."""
    champs = env.get("CHAMPS", "").split()
    routes = env.get("GREFFES", "").split()
    methodes = [cite.rsplit(":", 1) for cite in env.get("METHODES", "").split()]
    valeurs = [cite.rsplit(".", 1) for cite in env.get("VALEURS", "").split() if not cite.startswith("/")]
    if not champs and not routes and not methodes and not valeurs:
        return schemas
    haut = json.loads(au_dessus.read_text(encoding="utf-8"))
    hauts = haut["components"]["schemas"]
    greffes = json.loads(json.dumps(schemas))
    # Une route greffée sert ses schémas (#636 : `BailArrivantOut`) : ceux qu'elle cite, et ce qu'ils citent.
    a_greffer: list[str] = [nom for route in routes for nom in cites(haut["paths"][route])]
    a_greffer += [nom for route, methode in methodes for nom in cites(haut["paths"][route][methode])]
    for nom, champ in (c.split(".", 1) for c in champs):
        greffes[nom].setdefault("properties", {})[champ] = hauts[nom]["properties"][champ]
        a_greffer += cites(hauts[nom]["properties"][champ])
    for cible, valeur in valeurs:
        nom, _, champ = cible.partition(".")
        enumeration = greffes[nom]["properties"][champ] if champ else greffes[nom]
        enumeration["enum"].append(valeur)
    while a_greffer:
        nom = a_greffer.pop()
        if nom not in greffes:
            greffes[nom] = hauts[nom]
            a_greffer += cites(hauts[nom])
    for nom, champ in (c.split(".", 1) for c in env.get("FACULTATIFS", "").split()):
        greffes[nom] = {**greffes[nom], "required": [r for r in greffes[nom].get("required", []) if r != champ]}
    return greffes


def fixtures() -> dict[str, str]:
    return {str(f.relative_to(RACINE)): f.read_text(encoding="utf-8")
            for f in sorted((RACINE / "app/src/debug").rglob("*.kt"))}


def main(argv: list[str]) -> int:
    contrat = pathlib.Path(argv[1]) if len(argv) > 1 else RACINE / "contrat/openapi.json"
    try:
        schemas = json.loads(contrat.read_text(encoding="utf-8"))["components"]["schemas"]
        if len(argv) == 1:
            schemas = greffer(schemas, lire_env(RACINE / "contrat/plancher.env"), RACINE / "contrat/au-dessus/openapi.json")
        lues = fixtures()
    except (OSError, ValueError, KeyError) as e:
        print(f"❓ INCONNU : fixtures ou contrat illisibles — {e}", file=sys.stderr)
        return 2
    if not any(reponses(t) for t in lues.values()):
        print("❓ INCONNU : aucune réponse simulée trouvée — le juge ne prouverait rien", file=sys.stderr)
        return 2
    erreurs = verifier(lues, schemas) + horodatages_nus(lues)
    for e in erreurs:
        print(f"❌ {e}", file=sys.stderr)
    return 1 if erreurs else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
