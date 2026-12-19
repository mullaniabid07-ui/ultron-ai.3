"""Ultron PC - run this on your PC:  python ultron_pc.py
Shows an address; type it in the Ultron AI mobile app (same Wi-Fi).
Files sent from the phone are saved to  ~/Downloads/UltronAI
"""
import http.server, socket, os, json, platform
from urllib.parse import unquote

PORT = 8765
SAVE = os.path.join(os.path.expanduser("~"), "Downloads", "UltronAI")
os.makedirs(SAVE, exist_ok=True)

def my_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("8.8.8.8", 80)); return s.getsockname()[0]
    except Exception:
        return "127.0.0.1"
    finally:
        s.close()

class H(http.server.BaseHTTPRequestHandler):
    def _send(self, code=200, body=b""):
        self.send_response(code)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "*")
        self.send_header("Access-Control-Allow-Methods", "GET,POST,OPTIONS")
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self):
        self._send()

    def do_GET(self):
        self._send(200, json.dumps({"name": platform.node(), "os": platform.system()}).encode())

    def do_POST(self):
        n = int(self.headers.get("Content-Length", 0))
        data = self.rfile.read(n)
        name = os.path.basename(unquote(self.headers.get("X-Filename", "file.bin"))) or "file.bin"
        with open(os.path.join(SAVE, name), "wb") as f:
            f.write(data)
        print("Received:", name, len(data), "bytes")
        self._send(200, b'{"ok":true}')

    def log_message(self, *a):
        pass

if __name__ == "__main__":
    print("=" * 40)
    print("  ULTRON PC  -  address:  %s:%d" % (my_ip(), PORT))
    print("  Saving files to:", SAVE)
    print("=" * 40)
    http.server.ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()
