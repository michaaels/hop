#!/usr/bin/env python3
"""Prueba publicar-en-apache-hop.sh con un GitHub simulado: no publica nada de verdad. Necesita jq."""

import json
import os
import re
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(RAIZ / "guion"))
sys.dont_write_bytecode = True
from genera import RESPUESTAS  # noqa: E402

GUION = RAIZ / "publicar-en-apache-hop.sh"

GH = r'''#!/usr/bin/env python3
import json, os, re, subprocess, sys
a = sys.argv[1:]
archivo = os.environ["GH_ESTADO"]
st = json.load(open(archivo))
if a[:2] == ["auth", "status"]:
    sys.exit(0)
assert a[0] == "api", a
metodo, campos, filtro, ruta, i = "GET", {}, None, None, 1
while i < len(a):
    if a[i] == "-X":
        metodo = a[i + 1]; i += 2
    elif a[i] in ("-f", "-F"):
        k, v = a[i + 1].split("=", 1)
        if a[i] == "-F" and v.startswith("@"):
            v = open(v[1:], encoding="utf-8").read()
        campos[k] = v; i += 2
    elif a[i] == "--jq":
        filtro = a[i + 1]; i += 2
    else:
        assert ruta is None, a
        ruta = a[i]; i += 1
def sale(o):
    r = subprocess.run(["jq", "-r", filtro], input=json.dumps(o), text=True, capture_output=True)
    assert r.returncode == 0, (filtro, r.stderr)
    sys.stdout.write(r.stdout); sys.exit(0)
if ruta == "user":
    sale({"login": os.environ.get("GH_QUIEN", "michaaels")})
p = ruta.removeprefix("repos/apache/hop/")
assert p != ruta, ruta
if metodo == "GET" and os.environ.get("GH_CAIDO"):
    sys.stderr.write("error connecting to api.github.com\n"); sys.exit(1)
comentarios = re.fullmatch(r"issues/(\d+)/comments(\?per_page=100)?", p)
if metodo == "GET" and comentarios:
    sale([c for c in st["comentarios"] if c["en"] == comentarios.group(1)])
if metodo == "POST":
    assert p in ("issues", "pulls") or comentarios, p
    st["posts"] += 1
    json.dump(st, open(archivo, "w"))
    if st["posts"] == int(os.environ.get("GH_CORTE", "0")):
        sys.stderr.write("error connecting to api.github.com\n"); sys.exit(1)
    if comentarios:
        en = comentarios.group(1)
        c = {"en": en, "user": {"login": "michaaels"}, "body": campos["body"],
             "html_url": "https://github.com/apache/hop/pull/%s#issuecomment-%d" % (en, st["posts"])}
        st["comentarios"].append(c)
        json.dump(st, open(archivo, "w"))
        sale(c)
    n = 10400 + len(st["issues"]) + len(st["pulls"])
    campos.update(number=n, merged=False, html_url="https://github.com/apache/hop/%s/%d"
                  % ("issues" if p == "issues" else "pull", n))
    st[p].append(campos)
    json.dump(st, open(archivo, "w"))
    sale(campos)
m = re.fullmatch(r"pulls/(\d+)", p)
if m:
    sale(next(x for x in st["pulls"] if x["number"] == int(m.group(1))))
m = re.fullmatch(r"compare/(\w+)\.\.\.michaaels:([\w-]+)", p)
if m:
    sale({"behind_by": st["detras"].get(m.group(2), 0)})
if p.startswith("issues?"):
    sale(st["issues"] + [dict(x, pull_request={}) for x in st["pulls"]])
if p.startswith("pulls?"):
    rama = re.search(r"head=([^&]+)", p).group(1)
    sale([x for x in st["pulls"] if x["head"] == rama])
raise SystemExit("no simulado: " + ruta)
'''

# No se apoyan en nada: están listas mientras no se publiquen
SUELTAS = ("mcp-table-uses", "mcp-undo-proposal", "mcp-compare-files")

bien = 0


def TEXTO(nombre):
    return (RAIZ / "textos" / (nombre + ".md")).read_text(encoding="utf-8").strip()


def vale(condicion, que):
    global bien
    print(("OK   " if condicion else "MAL  ") + que)
    assert condicion, que
    bien += 1


def estado(carpeta, fusionados=(), detras=None, publicados=SUELTAS, respondidos=RESPUESTAS):
    """Lo que hay en Apache Hop: ramas con pull request, cuáles se fusionaron, qué rama va atrasada y
    en qué pull requests están ya las respuestas."""
    ramas = {"mcp-read-executions": 10274, "mcp-all-options": 10320}
    ramas.update({"rama-" + n: int(n) for n in RESPUESTAS})
    ramas.update({r: 10350 + i for i, r in enumerate(publicados)})
    st = {"posts": 0, "issues": [], "detras": detras or {}, "comentarios": [
        {"en": n, "user": {"login": "michaaels"}, "body": TEXTO(n + ".comment")} for n in respondidos] + [
        {"en": RESPUESTAS[0], "user": {"login": "bamaer"}, "body": "Any news?"}], "pulls": [
        {"number": n, "head": "michaaels:" + r, "title": r, "body": "", "base": "main",
         "state": "closed" if r in fusionados else "open", "merged": r in fusionados, "merge_commit_sha": "abc%d" % n if r in fusionados else None}
        for r, n in ramas.items()]}
    (carpeta / "estado.json").write_text(json.dumps(st))
    return {n for n in ramas.values()}


def corre(carpeta, respuesta, **entorno):
    gh = carpeta / "gh"
    if not gh.exists():
        gh.write_text(GH)
        gh.chmod(0o755)
    r = subprocess.run(["bash", str(GUION)], input=respuesta, text=True, capture_output=True, env=dict(
        os.environ, PATH="%s:%s" % (carpeta, os.environ["PATH"]),
        GH_ESTADO=str(carpeta / "estado.json"), **entorno))
    return r, json.loads((carpeta / "estado.json").read_text())


def nuevos(st, habia):
    return [x for x in st["pulls"] if x["number"] not in habia]


def caso(respuesta="s\n", entorno=None, **como):
    carpeta = Path(tempfile.mkdtemp(dir=TEMPORAL.name))
    habia = estado(carpeta, **como)
    r, st = corre(carpeta, respuesta, **(entorno or {}))
    return r, st, nuevos(st, habia), carpeta, habia


def ramas(prs):
    return [x["head"].split(":")[1] for x in prs]


TEMPORAL = tempfile.TemporaryDirectory()
NADA = "Ahora mismo no hay nada que publicar."
LEER, OPCIONES, LOCAL = "mcp-read-executions", "mcp-all-options", "mcp-run-scope"

r, st, prs, _, _ = caso("")
vale(r.returncode == 0 and NADA in r.stdout and not prs and "(s/n)" not in r.stdout + r.stderr,
     "si no toca nada, lo dice y no pregunta")

r, st, prs, c, habia = caso(fusionados=[LEER])
vale(r.returncode == 0 and ramas(prs) == [LOCAL] and not st["issues"],
     "con #10274 fusionado, publica solo la 2")
vale(re.findall(r"\n  (\d+)\. ", r.stdout) == ["2"],
     "solo enseña lo que va a publicar")
vale(prs[0]["base"] == "main" and "draft" not in prs[0] and "- [x] I hereby declare" in prs[0]["body"]
     and "- [ ] I hereby declare" not in prs[0]["body"], "es un pull request normal, con la licencia marcada")
r, st = corre(c, "s\n")
vale(NADA in r.stdout and len(nuevos(st, habia)) == 1, "al repetirlo no duplica nada")

r, st, prs, _, _ = caso("n\n", fusionados=[LEER])
vale(r.returncode == 0 and not prs and "No se ha publicado nada." in r.stdout, "con n no publica nada")
r, st, prs, _, _ = caso("", fusionados=[LEER])
vale(r.returncode == 0 and not prs, "sin respuesta no publica nada")

r, st, prs, _, _ = caso(fusionados=[LEER], detras={LOCAL: 3})
vale(not prs and NADA in r.stdout and "ponga al día la entrega 2" in r.stdout and "#10274" in r.stdout,
     "si la rama va atrasada, no la publica y dice qué pedir")

r, st, prs, _, _ = caso(fusionados=[OPCIONES])
aviso = st["issues"][0]
vale(ramas(prs) == ["mcp-pipeline-settings"] and len(st["issues"]) == 1
     and prs[0]["title"].endswith("fixes #%d" % aviso["number"])
     and prs[0]["body"].startswith("Fixes #%d" % aviso["number"]) and "#ISSUE" not in prs[0]["body"]
     and aviso["title"].startswith("[Feature Request]: ") and "Priority: 3" in aviso["body"],
     "con la 7 fusionada, publica la 8 con su aviso")

r, st, prs, c, habia = caso(publicados=())
vale(ramas(prs) == list(SUELTAS) and len(st["issues"]) == 3
     and re.findall(r"\n  (\d+)\. ", r.stdout) == ["10", "11", "12"],
     "lo que no se apoya en nada, lo publica ya, cada una con su aviso")
vale(all(p["title"].endswith("fixes #%d" % a["number"]) and p["body"].startswith("Fixes #%d," % a["number"])
         for p, a in zip(prs, st["issues"])), "cada pull request cierra su propio aviso")
r, st = corre(c, "s\n")
vale(NADA in r.stdout and len(nuevos(st, habia)) == 3 == len(st["issues"]), "y tampoco las duplica")
r, st, prs, _, _ = caso(publicados=(SUELTAS[0],))
vale(ramas(prs) == list(SUELTAS[1:]), "si una ya está publicada, solo publica las otras")

def respuestas(st):
    return [c["en"] for c in st["comentarios"] if "Generated by" in c["body"]]


r, st, prs, c, habia = caso(respondidos=())
vale(r.returncode == 0 and respuestas(st) == RESPUESTAS and not prs and not st["issues"],
     "responde en cada pull request")
vale("licensed under" not in r.stdout + r.stderr
     and r.stdout.count("Respuesta a la revisión") == len(RESPUESTAS),
     "si solo hay respuestas, no pide la declaración de la licencia")
vale(all(TEXTO(c["en"] + ".comment") in c["body"] for c in st["comentarios"] if "Generated by" in c["body"])
     and len(re.findall(r"^https://\S+#issuecomment-\d+$", r.stdout, re.M)) == len(RESPUESTAS),
     "con su texto entero, y da sus direcciones")
r, st = corre(c, "s\n")
vale(NADA in r.stdout and respuestas(st) == RESPUESTAS, "al repetirlo no responde otra vez")
r, st, prs, _, _ = caso("n\n", respondidos=())
vale(not respuestas(st) and "No se ha publicado nada." in r.stdout, "con n no responde")
r, st, prs, _, _ = caso(respondidos=RESPUESTAS[:1])
vale(respuestas(st) == RESPUESTAS[1:], "si una la pegaste a mano, solo pone las otras")
r, st, prs, _, _ = caso(respondidos=(), fusionados=["rama-" + RESPUESTAS[0]])
vale(respuestas(st) == RESPUESTAS[1:], "en uno ya fusionado no responde")
r, st, prs, _, _ = caso(respondidos=(), publicados=())
vale(respuestas(st) == RESPUESTAS and ramas(prs) == list(SUELTAS)
     and (r.stdout + r.stderr).count("(s/n)") <= 1, "respuestas y entregas, con una sola pregunta")

MANDAR = "mcp-manage-scope"
r, st, prs, _, _ = caso(publicados=SUELTAS + (MANDAR,))
vale(not prs and NADA in r.stdout, "la 13 espera a la 9")
r, st, prs, _, _ = caso(publicados=SUELTAS + (MANDAR,), fusionados=[MANDAR])
vale(ramas(prs) == ["mcp-compare-environments"], "con la 9 fusionada, publica la 13")

TODO = dict(fusionados=[LEER, OPCIONES, LOCAL], publicados=SUELTAS + (LOCAL,))
r, st, prs, _, _ = caso(**TODO)
vale(ramas(prs) == ["mcp-run-remote", "mcp-run-checks", "mcp-pipeline-settings", "mcp-execution-rows"]
     and (r.stdout + r.stderr).count("(s/n)") <= 1, "varias a la vez, con una sola respuesta")
direcciones = re.findall(r"^https://github\.com/apache/hop/(?:issues|pull)/\d+$", r.stdout, re.M)
vale(len(direcciones) == 6 == len(set(direcciones)), "al final da las seis direcciones")
for nombre, pr in zip(("3", "4"), prs):
    vale((RAIZ / "textos" / (nombre + ".pr.md")).read_text(encoding="utf-8").strip() in pr["body"],
         "la %s lleva su texto entero" % nombre)


def corta(corte):
    r, st, prs, c, habia = caso(entorno={"GH_CORTE": str(corte)}, **TODO)
    antes = len(prs) + len(st["issues"])
    r2, st = corre(c, "s\n")
    titulos = [x["title"] for x in nuevos(st, habia) + st["issues"]]
    return r.returncode != 0 and antes < 6 and r2.returncode == 0 and len(titulos) == 6 == len(set(titulos))


with ThreadPoolExecutor(4) as grupo:
    vale(all(grupo.map(corta, range(1, 7))), "cortado en cualquier paso, al repetirlo se completa sin duplicar")

r, st, prs, _, _ = caso(entorno={"GH_QUIEN": "otra"}, fusionados=[LEER])
vale(r.returncode == 1 and not prs and "hace falta 'michaaels'" in r.stdout, "con otra cuenta no publica")
r, st, prs, _, _ = caso(entorno={"GH_CAIDO": "1"}, fusionados=[LEER])
vale(r.returncode != 0 and not prs and NADA not in r.stdout and "prueba otra vez" in r.stderr,
     "si GitHub no contesta, lo dice en vez de darlo por vacío")
print(bien, "comprobaciones")
