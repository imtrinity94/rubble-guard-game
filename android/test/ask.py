"""Evaluates JavaScript in the debug app's page through Chrome DevTools and prints the result."""
import json, re, subprocess, sys, urllib.request
import websocket

sockets = subprocess.run(["adb", "shell", "cat /proc/net/unix"], capture_output=True, text=True).stdout
name = re.findall(r"@(webview_devtools_remote_\d+)", sockets)[-1]
subprocess.run(["adb", "forward", "tcp:9222", "localabstract:" + name], check=True, stdout=subprocess.DEVNULL)
page = [p for p in json.load(urllib.request.urlopen("http://127.0.0.1:9222/json")) if p["type"] == "page"][0]
ws = websocket.create_connection(page["webSocketDebuggerUrl"], suppress_origin=True, timeout=30)
ws.send(json.dumps({"id": 1, "method": "Runtime.evaluate", "params": {"expression": sys.argv[1], "awaitPromise": True, "returnByValue": True, "userGesture": True}}))
while True:
    r = json.loads(ws.recv())
    if r.get("id") == 1:
        break
r = r["result"]
if "exceptionDetails" in r:
    sys.exit(json.dumps(r["exceptionDetails"]))
v = r["result"].get("value")
print(json.dumps(v) if isinstance(v, bool) else v)
