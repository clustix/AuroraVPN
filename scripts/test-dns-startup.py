import copy
import json
import pathlib
import socket
import subprocess
import sys
import tempfile
import time


def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def smoke(binary, config, expect_failure):
    config = copy.deepcopy(config)
    mixed_port, api_port = free_port(), free_port()
    config["inbounds"] = [{"type": "mixed", "tag": "local-smoke", "listen": "127.0.0.1", "listen_port": mixed_port}]
    config["route"]["auto_detect_interface"] = False
    config["experimental"]["clash_api"]["external_controller"] = f"127.0.0.1:{api_port}"
    config["log"]["level"] = "info"
    if expect_failure:
        config["dns"]["servers"][0]["detour"] = "direct"
    with tempfile.TemporaryDirectory() as directory:
        path = pathlib.Path(directory) / "config.json"
        path.write_text(json.dumps(config))
        proc = subprocess.Popen([binary, "run", "-c", str(path)], cwd=directory, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
        try:
            if expect_failure:
                output, _ = proc.communicate(timeout=10)
                assert proc.returncode != 0 and "detour to an empty direct outbound" in output, output
                print("Old config reproduced the reported error")
            else:
                deadline = time.monotonic() + 10
                while time.monotonic() < deadline:
                    if proc.poll() is not None:
                        raise AssertionError(proc.stdout.read())
                    try:
                        with socket.create_connection(("127.0.0.1", api_port), timeout=.2):
                            pass
                        break
                    except OSError:
                        time.sleep(.1)
                else:
                    raise AssertionError("Local controller did not start")
                time.sleep(.3)
                assert proc.poll() is None, proc.stdout.read()
                print("Updated config started successfully without TUN")
        finally:
            if proc.poll() is None:
                proc.terminate()
                proc.communicate(timeout=10)


if __name__ == "__main__":
    binary = str(pathlib.Path(sys.argv[1]).resolve())
    config = json.loads(pathlib.Path(sys.argv[2]).read_text())
    smoke(binary, config, True)
    smoke(binary, config, False)
