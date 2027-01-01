"""Publish only the tested Realtime Database rules. No Firebase data operations."""
import json
import os
from pathlib import Path
import urllib.request

URL = "https://meicraft-be298-default-rtdb.europe-west1.firebasedatabase.app/.settings/rules.json"


def request(data=None, *, validate=False):
    url = URL + ("?dryRun=true" if validate else "")
    headers = {"Authorization": "Bearer " + os.environ["RTDB_TOKEN"],
               "Content-Type": "application/json"}
    req = urllib.request.Request(url, data=data, headers=headers,
                                 method="GET" if data is None else "PUT")
    with urllib.request.urlopen(req, timeout=30) as response:
        return json.load(response)


def deploy(previous, candidate, api=request):
    target = json.loads(candidate)
    current = api()
    if current == target:
        print("Regeln sind bereits aktuell.")
        return
    if current != json.loads(previous):
        raise SystemExit("Firebase weicht vom bisherigen Git-Stand ab. Bitte vor dem Deployment abgleichen.")
    api(candidate, validate=True)
    if api() != current:
        raise SystemExit("Regeln wurden während der Prüfung geändert.")
    api(candidate)
    if api() != target:
        raise SystemExit("Veröffentlichte Regeln stimmen nicht mit dem geprüften Stand überein.")
    print("Regeln veröffentlicht und geprüft.")


if __name__ == "__main__":
    deploy((Path(os.environ["RUNNER_TEMP"]) / "before.json").read_bytes(),
           Path("database.rules.json").read_bytes())
