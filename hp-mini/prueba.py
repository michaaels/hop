#!/usr/bin/env python3
"""Prueba Hop 2.21 con su servidor en otro equipo, solo con las herramientas de hop mcp serve.

Hace lo que haría un agente: configura el servidor y su auditoría, ejecuta allí flujos que van bien
y otro que falla, encuentra la causa, lo corrige, lo deshace y lo repite. Después para flujos en
marcha y termina sesiones a la mitad, y comprueba que no queda nada en marcha en el servidor.

Solo usa la biblioteca estándar de Python. Lo que imprime no lleva la dirección ni la contraseña
del servidor, así que se puede copiar en CONTINUAR.md.

    python3 prueba.py --hop ~/hop-221/hop --prepara              una vez: proyecto, entorno y contraseña
    python3 prueba.py --hop ~/hop-221/hop --servidor 192.168.1.50            la prueba automática
    python3 prueba.py --hop ~/hop-221/hop --servidor 192.168.1.50 --corte    con un corte de red a mano
"""

import argparse
import base64
import getpass
import json
import os
import re
import signal
import subprocess
import sys
import threading
import time
import urllib.request

SERVIDOR = "HP Mini"
VARIABLE = "HP_MINI_PASSWORD"
EN_SERVIDOR = "en servidor"
# La del servidor es la que crea servidor.sh, en la misma carpeta
AUDITORIA = "auditoria"
CARPETA_AUDITORIA = "/var/tmp/hop-221-auditoria"
AUDITORIA_REMOTA = "auditoria HP Mini"
MUESTRAS = "primeras filas"
BASE_DE_DATOS = "memoria"
VIVOS = ("Running", "Waiting", "Halting", "Initializing", "Preparing executing")

args = None
clave = ""
fallos = []
reloj = time.time()


def limpio(texto):
    """Sin la dirección ni la contraseña, para poder publicarlo."""
    texto = str(texto)
    for secreto, nombre in ((clave, "[contraseña]"), (args.servidor, "[HP Mini]")):
        if secreto:
            texto = texto.replace(secreto, nombre)
    return texto


def comprueba(bien, que, detalle=""):
    global reloj
    ahora = time.time()
    print("%s %5.1f s  %s" % ("OK   " if bien else "FALLO", ahora - reloj, limpio(que)), flush=True)
    reloj = ahora
    if not bien:
        fallos.append(limpio(que))
        if detalle:
            detalle = detalle if isinstance(detalle, str) else json.dumps(detalle, ensure_ascii=False)
            print("               " + limpio(detalle)[:1500], flush=True)
    return bien


def espera(condicion, segundos, pausa=0.2):
    limite = time.time() + segundos
    while time.time() < limite:
        if condicion():
            return True
        time.sleep(pausa)
    return condicion()


class Error(Exception):
    """Lo que responde una herramienta cuando no puede hacer lo que se le pide."""


class Sesion:
    """Una sesión MCP como la que abre un agente: hop mcp serve por su entrada y su salida."""

    def __init__(self):
        self.registro = open(os.path.join(args.proyecto, "prueba-mcp.log"), "a", encoding="utf-8")
        self.proceso = subprocess.Popen(
            ["./hop", "mcp", "serve", "-n", "prueba", "-e", args.entorno], cwd=args.hop,
            env=entorno_de_hop(), stdin=subprocess.PIPE, stdout=subprocess.PIPE,
            stderr=self.registro, text=True, encoding="utf-8", start_new_session=True)
        self.numero = 0
        self.respuestas = {}
        self.aviso = threading.Condition()
        self.terminada = False
        threading.Thread(target=self._lee, daemon=True).start()
        inicio = self.pide("initialize", {
            "protocolVersion": "2025-11-25", "capabilities": {},
            "clientInfo": {"name": "prueba-hp-mini", "version": "1"}}, 180)
        self.version = inicio["result"]["serverInfo"].get("version", "?")
        self._escribe({"jsonrpc": "2.0", "method": "notifications/initialized"})

    def _lee(self):
        for linea in self.proceso.stdout:
            try:
                mensaje = json.loads(linea)
            except ValueError:
                # Por ahí solo debe salir el protocolo: algo va mal, y lo que sigue ya no vale
                self.proceso.kill()
                break
            with self.aviso:
                self.respuestas[mensaje.get("id")] = mensaje
                self.aviso.notify_all()
        with self.aviso:
            self.terminada = True
            self.aviso.notify_all()

    def _escribe(self, mensaje):
        self.proceso.stdin.write(json.dumps(mensaje) + "\n")
        self.proceso.stdin.flush()

    def pide(self, metodo, parametros, segundos=420):
        self.numero += 1
        numero = self.numero
        self._escribe({"jsonrpc": "2.0", "id": numero, "method": metodo, "params": parametros})
        with self.aviso:
            self.aviso.wait_for(lambda: numero in self.respuestas or self.terminada, segundos)
            if numero not in self.respuestas:
                raise Error("hop mcp serve no respondió a " + metodo
                            + ("; terminó antes" if self.terminada else " a tiempo")
                            + ". Mira prueba-mcp.log en la carpeta del proyecto.")
            return self.respuestas.pop(numero)

    def usa(self, herramienta, **argumentos):
        respuesta = self.pide("tools/call", {"name": herramienta, "arguments": argumentos})
        if "error" in respuesta:
            raise Error(herramienta + ": " + json.dumps(respuesta["error"], ensure_ascii=False))
        resultado = respuesta["result"]
        datos = resultado.get("structuredContent")
        if datos is None:
            # Lo que viene del proyecto llega entre etiquetas, después de un aviso para el agente
            texto = resultado["content"][0]["text"].split(">\n", 1)[-1].split("\n</project-data")[0]
            try:
                datos = json.loads(texto)
            except ValueError:
                datos = texto
        if resultado.get("isError"):
            raise Error("%s: %s" % (herramienta, datos))
        return datos

    def cambia(self, herramienta, **argumentos):
        """Propone un cambio y lo aplica, si no tiene errores nuevos."""
        propuesta = self.usa(herramienta, **argumentos)
        errores = [h for h in propuesta.get("findings", [])
                   if h.get("severity") == "error" and h.get("isNew", True)]
        if errores:
            raise Error("%s: %s" % (herramienta, errores))
        self.usa("apply_proposal", id=propuesta["id"])
        return propuesta["id"]

    def cierra(self, senal=None):
        """Termina la sesión, y dice cuántos segundos tarda el proceso, o None si no acaba.

        Sin señal cierra la entrada, como un agente que se despide. SIGHUP es la que reciben los
        programas al cerrar la ventana de su terminal.
        """
        inicio = time.time()
        if senal:
            os.killpg(self.proceso.pid, senal)
        else:
            self.proceso.stdin.close()
        try:
            self.proceso.wait(60)
        except subprocess.TimeoutExpired:
            self.proceso.kill()
            return None
        finally:
            self.registro.close()
        return time.time() - inicio


def entorno_de_hop():
    return dict(os.environ, HOP_CONFIG_FOLDER=args.configuracion)


def en_marcha():
    """Los flujos de esta prueba que el servidor tiene en marcha, según su propia página."""
    credencial = base64.b64encode(("cluster:" + clave).encode()).decode()
    peticion = urllib.request.Request(
        "http://%s:%d/hop/status/?xml=Y" % (args.servidor, args.puerto),
        headers={"Authorization": "Basic " + credencial})
    abre = urllib.request.build_opener(urllib.request.ProxyHandler({})).open
    texto = abre(peticion, timeout=20).read().decode("utf-8", "replace")
    pares = re.findall(
        r"<(?:pipeline_name|workflowname)>([^<]*)</(?:pipeline_name|workflowname)>.*?"
        r"<status_desc>([^<]*)</status_desc>", texto, re.S)
    return [nombre for nombre, estado in pares if nombre.startswith("prueba-") and estado in VIVOS]


def configura(mcp):
    """El servidor, su auditoría y las configuraciones de ejecución, todo por MCP."""
    def crea(tipo, nombre, **objeto):
        mcp.cambia("propose_metadata_object", type=tipo, object=dict(objeto, name=nombre))

    def ubicacion(plugin, **ajustes):
        return {"dataLoggingDelay": "500", "dataLoggingInterval": "1000",
                "executionInfoLocation": {plugin: ajustes}}

    crea("server", SERVIDOR, hostname=args.servidor, port=str(args.puerto), username="cluster",
         password="${%s}" % VARIABLE)
    prueba = mcp.usa("test_connection", type="server", name=SERVIDOR)
    if not comprueba(prueba.get("ok") is True, "El servidor responde y acepta la contraseña"
                     + ("" if clave.isascii() else ", que lleva letras como la ñ"), prueba):
        raise Error("Sin el servidor no se puede seguir.")

    crea("execution-info-location", AUDITORIA, **ubicacion(
        "caching-file-location", rootFolder=CARPETA_AUDITORIA, createParentFolder=True))
    crea("execution-info-location", AUDITORIA_REMOTA, **ubicacion(
        "remote-location", server=SERVIDOR, location=AUDITORIA))
    crea("execution-data-profile", MUESTRAS,
         sampler=[{"FirstRowsExecutionDataSampler": {"sampleSize": "5"}}])
    for tipo in ("pipeline", "workflow"):
        muestras = {"dataProfile": MUESTRAS} if tipo == "pipeline" else {}
        crea(tipo + "-run-configuration", EN_SERVIDOR, engineRunConfiguration={"Local": {}},
             executionInfoLocationName=AUDITORIA, **muestras)
        crea(tipo + "-run-configuration", SERVIDOR, engineRunConfiguration={"Remote": {
            "hop_server": SERVIDOR, "run_config": EN_SERVIDOR, "export_resources": True}},
            executionInfoLocationName=AUDITORIA_REMOTA)
    crea("rdbms", BASE_DE_DATOS, rdbms={"H2": {"databaseName": "mem:prueba", "username": "sa"}})
    prueba = mcp.usa("test_connection", type="execution-info-location", name=AUDITORIA_REMOTA)
    comprueba(prueba.get("ok") is True, "La auditoría del servidor se lee desde aquí", prueba)


def crea_flujos(mcp):
    def paso(operacion, plugin, nombre, x, **propiedades):
        return {"op": operacion, "pluginId": plugin, "name": nombre, "x": x, "y": 100,
                "properties": propiedades}

    def salto(origen, destino, **ajustes):
        return dict({"op": "add_hop", "from": origen, "to": destino}, **ajustes)

    def pipeline(ruta, *cambios):
        mcp.cambia("propose_pipeline_change", path=ruta, create=True, edits=list(cambios))

    def workflow(ruta, hija):
        mcp.cambia("propose_workflow_change", path=ruta, create=True, edits=[
            paso("add_action", "SPECIAL", "Start", 100),
            paso("add_action", "PIPELINE", "Cargar", 300, filename="${PROJECT_HOME}/" + hija,
                 run_configuration=EN_SERVIDOR),
            salto("Start", "Cargar", unconditional=True)])

    pipeline("prueba-bien.hpl", paso("add_transform", "RowGenerator", "Filas", 100, limit="10"),
             paso("add_transform", "Sequence", "Numero", 300, valuename="numero"),
             paso("add_transform", "Dummy", "Fin", 500), salto("Filas", "Numero"),
             salto("Numero", "Fin"))
    pipeline("prueba-hija.hpl",
             paso("add_transform", "TableInput", "Leer", 100, connection=BASE_DE_DATOS,
                  sql="SELEC 7 AS TOTAL"),
             paso("add_transform", "Dummy", "Fin", 300), salto("Leer", "Fin"))
    workflow("prueba-carga.hwf", "prueba-hija.hpl")
    pipeline("prueba-sinfin.hpl", paso("add_transform", "RowGenerator", "Filas", 100,
                                       never_ending="Y", interval_in_ms="500"))
    workflow("prueba-sinfin-w.hwf", "prueba-sinfin.hpl")


def arranca(mcp, ruta):
    return mcp.usa("start_execution", path=ruta, runConfiguration=SERVIDOR)


def ejecuta(mcp, ruta, segundos=300):
    """Ejecuta un flujo en el servidor y devuelve su auditoría cuando acaba."""
    ejecucion = {}

    def acaba():
        ejecucion.update(mcp.usa("get_execution", id=lanzada["id"], location=lanzada["location"]))
        return "endedAt" in ejecucion

    lanzada = arranca(mcp, ruta)
    if not espera(acaba, segundos, 0.5):
        raise Error("%s no acaba en %d s: %s" % (ruta, segundos, ejecucion))
    return ejecucion


def falla_y_corrige(mcp):
    bien = ejecuta(mcp, "prueba-bien.hpl")
    comprueba(not bien["failed"], "Un pipeline termina bien en el servidor", bien)
    filas = mcp.usa("get_execution_rows", id=bien["id"], location=AUDITORIA_REMOTA,
                    transform="Numero")
    numeros = [fila[-1] for muestra in filas.get("samples", []) for fila in muestra["rows"]]
    comprueba(numeros == [1, 2, 3, 4, 5], "Desde aquí se ven filas de muestra de lo que hizo allí",
              filas)

    mal = ejecuta(mcp, "prueba-carga.hwf")
    fallo = mal.get("failure", {})
    comprueba(mal["failed"] and (fallo.get("component") or {}).get("name") == "Leer",
              "Un workflow con un error falla allí, y dice en qué paso: «Leer»", mal)
    log = mcp.usa("get_execution_log", id=fallo.get("executionId", mal["id"]),
                  location=AUDITORIA_REMOTA)
    comprueba("SELEC" in json.dumps(log, ensure_ascii=False),
              "El log del servidor dice por qué: la consulta está mal escrita", log)
    lista = mcp.usa("list_executions", location=AUDITORIA_REMOTA)
    nombres = [e["name"] for e in lista["executions"]]
    comprueba("prueba-bien" in nombres and "prueba-carga" in nombres,
              "El historial muestra las dos ejecuciones", lista)

    ruta = os.path.join(args.proyecto, "prueba-hija.hpl")
    antes = lee(ruta)
    arreglo = [{"op": "configure_transform", "name": "Leer",
                "properties": {"sql": "SELECT 7 AS TOTAL"}}]
    propuesta = mcp.cambia("propose_pipeline_change", path="prueba-hija.hpl", edits=arreglo)
    otra = ejecuta(mcp, "prueba-carga.hwf")
    comprueba(not otra["failed"], "Corregido con el MCP, el mismo workflow termina bien", otra)
    mcp.usa("undo_proposal", id=propuesta)
    comprueba(lee(ruta) == antes, "undo_proposal deja el archivo como estaba")


def para_flujos(mcp):
    for ruta in ("prueba-sinfin.hpl", "prueba-sinfin-w.hwf"):
        lanzada = arranca(mcp, ruta)
        comprueba(espera(en_marcha, 120), "%s se pone en marcha en el servidor" % ruta)
        mcp.usa("stop_execution", id=lanzada["id"])
        comprueba(espera(lambda: not en_marcha(), 60), "stop_execution lo para allí", en_marcha())
        # Antes, Hop olvidaba la orden de parar si llegaba mientras el flujo arrancaba
        mcp.usa("stop_execution", id=arranca(mcp, ruta)["id"])
        parado = espera(lambda: not en_marcha(), 60)
        time.sleep(3)
        comprueba(parado and not en_marcha(), "También cuando la orden llega nada más arrancar",
                  en_marcha())


def corta_sesiones():
    for como, senal in (("cerrada", None), ("terminada al cerrar la terminal", signal.SIGHUP),
                        ("terminada por el sistema", signal.SIGTERM)):
        for ruta in ("prueba-sinfin.hpl", "prueba-sinfin-w.hwf"):
            mcp = Sesion()
            arranca(mcp, ruta)
            vivo = espera(en_marcha, 120)
            tardo = mcp.cierra(senal)
            parado = espera(lambda: not en_marcha(), 30)
            comprueba(vivo and parado and tardo is not None,
                      "Sesión %s con %s en marcha: no queda nada en el servidor" % (como, ruta),
                      "arrancó: %s; el proceso tardó %s s; en marcha: %s" % (vivo, tardo, en_marcha()))


def corte_de_red(mcp):
    """Un flujo sin fin, mientras alguien quita la red de la HP Mini y la vuelve a poner."""
    lanzada = arranca(mcp, "prueba-sinfin.hpl")
    comprueba(espera(en_marcha, 120), "Un flujo sin fin se pone en marcha en el servidor")
    print("\nQuita ahora la red de la HP Mini, cable y WiFi. Vuelve a ponerla pasados unos 90 segundos.\n")
    estado = {"mudo": None, "volvio": None}

    def pregunta():
        inicio = time.time()
        try:
            datos = mcp.usa("get_execution", id=lanzada["id"], location=lanzada["location"])
            que = "en marcha" if "endedAt" not in datos else "terminado"
            if estado["mudo"]:
                estado["volvio"] = time.time()
        except Error as problema:
            que = "sin respuesta: " + str(problema).strip().split("\n")[0][:160]
            estado["mudo"] = estado["mudo"] or inicio
        print("%s  %s  (%.1f s)" % (time.strftime("%H:%M:%S"), limpio(que), time.time() - inicio),
              flush=True)
        return estado["volvio"]

    global reloj
    volvio = espera(pregunta, 900, 5)
    reloj = time.time()
    comprueba(estado["mudo"], "Durante el corte, get_execution dice que el servidor no responde")
    if not comprueba(volvio, "Al volver la red, contesta otra vez"):
        return
    print("               Sin respuesta unos %d s" % (estado["volvio"] - estado["mudo"]))
    comprueba(en_marcha(), "El flujo no se ha parado por el corte")
    mcp.usa("stop_execution", id=lanzada["id"])
    comprueba(espera(lambda: not en_marcha(), 60), "Y stop_execution lo para", en_marcha())


def lee(ruta):
    with open(ruta, encoding="utf-8") as archivo:
        return archivo.read()


def guarda(ruta, datos):
    """Un archivo que solo puede leer su dueño, porque uno de ellos lleva la contraseña."""
    os.makedirs(os.path.dirname(ruta), mode=0o700, exist_ok=True)
    nuevo = ruta + ".nuevo"
    with open(os.open(nuevo, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w",
              encoding="utf-8") as archivo:
        json.dump(datos, archivo, indent=2, ensure_ascii=False)
    os.replace(nuevo, ruta)


def hop(*orden):
    salida = subprocess.run(["./hop"] + list(orden), cwd=args.hop, env=entorno_de_hop(),
                            capture_output=True, text=True)
    if salida.returncode:
        sys.exit("No funcionó «hop %s»:\n%s" % (" ".join(orden[:3]),
                                                (salida.stdout + salida.stderr)[-1500:]))


def prepara():
    """El proyecto, su entorno con la contraseña del servidor y la configuración del MCP."""
    una = getpass.getpass("Contraseña del Hop Server de la HP Mini: ")
    if not una:
        sys.exit("Está vacía. No se ha guardado nada.")
    guarda(args.variables, {"variables": [
        {"name": VARIABLE, "value": una, "description": "Hop Server de la HP Mini"}]})
    metadatos = os.path.join(args.proyecto, "metadata")
    if not os.path.exists(os.path.join(args.proyecto, "project-config.json")):
        os.makedirs(args.proyecto, exist_ok=True)
        hop("conf", "--project-create", "--project=prueba-hp-mini",
            "--project-home=" + args.proyecto)
        hop("conf", "--environment-create", "--environment=" + args.entorno,
            "--environment-project=prueba-hp-mini", "--environment-purpose=Development",
            "--environment-config-files=" + args.variables)
    guarda(os.path.join(metadatos, "mcp-knowledge-store", "indice.json"), {
        "name": "indice",
        "store": {"sqlite": {"filename": "${HOP_CONFIG_FOLDER}/prueba-hp-mini.db"}}})
    guarda(os.path.join(metadatos, "mcp-configuration", "prueba.json"), {
        "name": "prueba", "knowledgeStore": "indice", "harvestingRuntime": True,
        "harvestingProject": True, "readScope": True, "proposeScope": True, "applyScope": True,
        "runScope": True, "manageScope": True, "redactPatterns": "*PASSWORD*,*TOKEN*,*SECRET*"})
    print("Creando el índice del proyecto y de Hop. Tarda un poco.")
    hop("mcp", "harvest", "-n", "prueba", "-e", args.entorno)
    print("Listo. Proyecto en %s y configuración de Hop en %s" % (args.proyecto, args.configuracion))


def borra_lo_de_antes():
    """Solo lo que crea esta prueba, para poder repetirla."""
    for nombre in os.listdir(args.proyecto):
        if re.fullmatch(r"prueba-[a-z-]+\.(hpl|hwf|log)", nombre):
            os.remove(os.path.join(args.proyecto, nombre))
    for tipo, nombres in {
            "server": [SERVIDOR], "rdbms": [BASE_DE_DATOS], "execution-data-profile": [MUESTRAS],
            "execution-info-location": [AUDITORIA, AUDITORIA_REMOTA],
            "pipeline-run-configuration": [EN_SERVIDOR, SERVIDOR],
            "workflow-run-configuration": [EN_SERVIDOR, SERVIDOR]}.items():
        for nombre in nombres:
            ruta = os.path.join(args.proyecto, "metadata", tipo, nombre + ".json")
            if os.path.exists(ruta):
                os.remove(ruta)


def main():
    global args, clave, reloj
    casa = os.path.expanduser("~")
    opciones = argparse.ArgumentParser(description="Prueba Hop 2.21 con su servidor en otro equipo.")
    opciones.add_argument("--hop", required=True, help="carpeta de Hop 2.21")
    opciones.add_argument("--prepara", action="store_true",
                          help="crea el proyecto y el entorno, y pide la contraseña del servidor")
    opciones.add_argument("--servidor", help="dirección de la HP Mini en tu red")
    opciones.add_argument("--puerto", type=int, default=8182)
    opciones.add_argument("--corte", action="store_true",
                          help="en vez de la prueba automática, un corte de red hecho a mano")
    opciones.add_argument("--entorno", default="casa", help="entorno de Hop con la contraseña")
    opciones.add_argument("--proyecto", default=os.path.join(casa, "prueba-hp-mini-221"))
    opciones.add_argument("--configuracion", default=os.path.join(casa, ".config/hop-221/config"))
    opciones.add_argument("--variables", default=os.path.join(casa, ".config/hop-221/casa.json"),
                          help="archivo del entorno, de donde se lee la contraseña sin mostrarla")
    args = opciones.parse_args()
    for ruta in ("hop", "proyecto", "configuracion", "variables"):
        setattr(args, ruta, os.path.abspath(os.path.expanduser(getattr(args, ruta))))
    if args.prepara:
        return prepara()
    if not args.servidor:
        opciones.error("falta --servidor")
    clave = next(v["value"] for v in json.loads(lee(args.variables))["variables"]
                 if v["name"] == VARIABLE)
    borra_lo_de_antes()

    inicio = reloj = time.time()
    try:
        mcp = Sesion()
        herramientas = mcp.pide("tools/list", {})["result"]["tools"]
        print("Hop %s, %d herramientas" % (mcp.version, len(herramientas)))
        configura(mcp)
        crea_flujos(mcp)
        if args.corte:
            corte_de_red(mcp)
            mcp.cierra()
        else:
            falla_y_corrige(mcp)
            para_flujos(mcp)
            mcp.cierra()
            corta_sesiones()
    except Error as problema:
        comprueba(False, "La prueba no pudo seguir", problema.args[0])
    except OSError as problema:
        comprueba(False, "No se pudo hablar con el servidor o con hop mcp serve", str(problema))
    print("\n%s en %d s" % ("Todo correcto" if not fallos else "%d fallos" % len(fallos),
                            time.time() - inicio))
    sys.exit(1 if fallos else 0)


if __name__ == "__main__":
    main()
