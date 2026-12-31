import json
import runpy
from pathlib import Path

deploy = runpy.run_path(str(Path(__file__).with_name("deploy-rtdb.py")))["deploy"]
old, new = b'{"rules":{}}', b'{"rules":{".read":false}}'


def check(start, writes, failure=False, drift=False, discard=False):
    live, calls = json.loads(start), []

    def api(data=None, validate=False):
        nonlocal live
        if data is None:
            return live
        assert data == new
        calls.append(validate)
        if validate and drift:
            live = {"rules":{"extra":{}}}
        if not validate and not discard:
            live = json.loads(data)

    try:
        deploy(old, new, api)
    except SystemExit:
        assert failure
    else:
        assert not failure
    assert calls == writes


check(old, [True, False])
check(new, [])
check(b'{}', [], True)
check(old, [True], True, drift=True)
check(old, [True, False], True, discard=True)
print("5 deployment checks passed")
