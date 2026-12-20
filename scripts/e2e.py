"""Exercise the running Compose stack with disposable data. Requires Python 3.9+."""

import json
import subprocess
import uuid
from urllib.parse import urlencode
from urllib.request import urlopen


def compose(*args, stdin=None):
    return subprocess.run(
        ["docker", "compose", *args], input=stdin, text=True,
        stdout=subprocess.PIPE, check=True, timeout=30,
    ).stdout.strip()


def request(url, fields=None):
    data = urlencode(fields).encode() if fields is not None else None
    with urlopen(url, data, timeout=20) as response:
        return response.geturl(), response.read().decode()


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def run():
    web = "http://" + compose("port", "company-hoteis", "8080")
    api = "http://" + compose("port", "service-hoteis", "9090")

    def read(path):
        return json.loads(request(api + "/hotel" + path)[1])

    for base in (web, api):
        health = json.loads(request(base + "/actuator/health/readiness")[1])
        check(health["status"] == "UP", "Readiness failed")
        check("jvm_memory_used" in request(base + "/actuator/prometheus")[1], "No JVM metrics")

    token = uuid.uuid4().hex[:12]
    names = [f"Sol-{token}", f"Lua-{token}"]
    for name in names:
        _, page = request(web + "/hotel/cadastrar", {
            "nome": name, "email": f"{name}@example.org", "telefone": "00123",
        })
        check("sucesso" in page, "Hotel form failed")

    hotels = {h["nome"]: h["id"] for h in read("/listar")["hoteis"]}
    first, owner = (int(hotels[name]) for name in names)
    for path in ("/", "/hotel/listar", "/favoritos"):
        _, listing = request(web + path)
        check(all(name in listing for name in names), f"Missing hotel in {path} catalog data")
        check('id="query"' in listing and 'class="icon favorite"' in listing, "Missing directory tools")
    for path in ("/site.js", "/site.css", "/icons.svg"):
        check(request(web + path)[1], f"Missing asset {path}")
    details = f"{web}/hotel/{owner}/detalhes"
    form = dict(idHotel=owner, logradouro="Rua A", numero=12, complemento="B",
                estado="Bahia", uf="BA", cep="01234567")
    _, page = request(web + "/hotel/cadastrar/endereco", form)
    check("sucesso" in page, "Address form failed")
    address, = read(f"/{owner}/enderecos")["enderecos"]
    address_id = int(address["id"])
    edit = f"/hotel/{owner}/get-endereco/{address_id}"
    check(edit in request(details)[1], "Missing edit link")
    check('value="01234567"' in request(web + edit)[1], "CEP lost its leading zero")

    form.update(id=address_id, logradouro="Rua Nova")
    url, page = request(web + "/hotel/get-endereco", form)
    check(url == details and "Rua Nova" in page, "Incorrect redirect or stale HTML")
    check(read(f"/{address_id}/get-endereco") == form, "Edited address differs from API")
    check(read(f"/{first}/listar-enderecos") == [], "Address exposed under another hotel")

    row = compose(
        "exec", "-T", "mysql", "sh", "-ec",
        'MYSQL_PWD="$(cat "$MYSQL_PASSWORD_FILE")" mysql -N -B -u hoteis hoteis',
        stdin=f"SELECT id_hotel, logradouro, cep FROM endereco WHERE id = {address_id};",
    )
    check(row == f"{owner}\tRua Nova\t01234567", "Stored row differs from HTML and API")
    print(f"PASS: hotel {owner}, address {address_id}, redirect, isolation and MySQL persistence")


if __name__ == "__main__":
    run()
