#!/usr/bin/env python3
"""
Servidor HTTP local ultra-simples (sem HTTPS) para transferir APKs e configs
para o Meoflix FLIXTER (Android 7.0 / Chrome 76) pela rede Wi-Fi local.
"""

import argparse
import html
import http.server
import os
import socket
import socketserver
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent


def get_lan_ip() -> str:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            return s.getsockname()[0]
    except OSError:
        return "127.0.0.1"


def discover_downloads() -> list[dict]:
    items = []

    release_apk = REPO_ROOT / "launcher" / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk"
    published_apk = REPO_ROOT / "releases" / "retro-emulator-launcher.apk"
    debug_apk = REPO_ROOT / "launcher" / "app" / "build" / "outputs" / "apk" / "debug" / "app-debug.apk"
    if release_apk.is_file():
        items.append({
            "slug": "retro-emulator-launcher.apk",
            "title": "Retro Emulator Launcher (Release)",
            "desc": "Interface ultra-leve propria para o Meoflix FLIXTER",
            "path": release_apk,
            "css": "primary",
        })
    elif published_apk.is_file():
        items.append({
            "slug": "retro-emulator-launcher.apk",
            "title": "Retro Emulator Launcher (Release)",
            "desc": "Interface ultra-leve propria para o Meoflix FLIXTER",
            "path": published_apk,
            "css": "primary",
        })
    elif debug_apk.is_file():
        items.append({
            "slug": "retro-emulator-launcher-debug.apk",
            "title": "Retro Emulator Launcher (Debug)",
            "desc": "Interface ultra-leve propria para o Meoflix FLIXTER",
            "path": debug_apk,
            "css": "primary",
        })

    dist_dir = REPO_ROOT / "dist"
    if dist_dir.is_dir():
        for apk in sorted(dist_dir.glob("*.apk")):
            items.append({
                "slug": apk.name,
                "title": apk.name,
                "desc": "APK da pasta dist/",
                "path": apk,
                "css": "green" if "retroarch" in apk.name.lower() else "secondary",
            })

    cfg = REPO_ROOT / "configs" / "retroarch" / "retroarch-meoflix-s905w.cfg"
    if cfg.is_file():
        items.append({
            "slug": cfg.name,
            "title": "Config RetroArch (Meoflix Mali-450)",
            "desc": "Perfil otimizado GL ES 2.0 + baixa RAM",
            "path": cfg,
            "css": "secondary",
        })

    return items


def format_size(size_bytes: int) -> str:
    mb = size_bytes / (1024 * 1024)
    if mb >= 1.0:
        return f"{mb:.1f} MB"
    return f"{max(1, size_bytes // 1024)} KB"


class RetroTransferHandler(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        downloads = {item["slug"]: item for item in discover_downloads()}
        req_path = self.path.split("?", 1)[0].lstrip("/")

        if req_path == "" or req_path == "index.html":
            self._serve_index(list(downloads.values()))
            return

        if req_path in downloads:
            self._serve_file(downloads[req_path]["path"])
            return

        self.send_error(404, "Arquivo nao encontrado")

    def _serve_index(self, items: list[dict]):
        rows = []
        for idx, item in enumerate(items, start=1):
            size_str = format_size(item["path"].stat().st_size)
            slug = html.escape(item["slug"])
            title = html.escape(item["title"])
            desc = html.escape(item["desc"])
            css = html.escape(item["css"])
            rows.append(
                f'<a class="btn {css}" href="/{slug}">'
                f'<div>{idx}. {title} <span class="sz">({size_str})</span></div>'
                f'<div class="sub">{desc}</div></a>'
            )

        if not rows:
            rows.append(
                '<p class="warn">Nenhum APK encontrado ainda. Compile o launcher ou baixe o RetroArch 32-bit primeiro.</p>'
            )

        body = f"""<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<title>Retro Emulator - Transferencia LAN</title>
<style>
  body {{ font-family: sans-serif; background: #0b0f17; color: #f1f5f9; padding: 24px; max-width: 820px; margin: 0 auto; }}
  h1 {{ color: #00e5ff; font-size: 28px; margin-bottom: 6px; }}
  p {{ color: #94a3b8; font-size: 16px; }}
  a.btn {{ display: block; text-decoration: none; color: #fff; padding: 16px 20px; margin: 14px 0; border-radius: 8px; font-size: 20px; font-weight: bold; }}
  a.primary {{ background: #0284c7; }}
  a.green {{ background: #16a34a; }}
  a.secondary {{ background: #1e293b; border: 1px solid #334155; }}
  .sub {{ font-size: 14px; font-weight: normal; color: #e2e8f0; margin-top: 4px; }}
  .sz {{ font-size: 15px; font-weight: normal; opacity: 0.9; }}
  .warn {{ color: #f59e0b; font-size: 18px; }}
</style>
</head>
<body>
  <h1>Retro Emulator — Meoflix FLIXTER</h1>
  <p>Clique nos arquivos abaixo para baixar e instalar diretamente na TV Box:</p>
  {"".join(rows)}
</body>
</html>
""".encode("utf-8")

        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _serve_file(self, file_path: Path):
        if not file_path.is_file():
            self.send_error(404, "Arquivo ausente")
            return

        mime = (
            "application/vnd.android.package-archive"
            if file_path.suffix.lower() == ".apk"
            else "application/octet-stream"
        )
        size = file_path.stat().st_size
        self.send_response(200)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Disposition", f'attachment; filename="{file_path.name}"')
        self.send_header("Content-Length", str(size))
        self.end_headers()
        with open(file_path, "rb") as f:
            while True:
                chunk = f.read(64 * 1024)
                if not chunk:
                    break
                self.wfile.write(chunk)

    def log_message(self, format, *args):
        ua = self.headers.get("User-Agent", "-")
        print(f"[{self.address_string()}] {format % args} | UA: {ua}", flush=True)


class ReusableTCPServer(socketserver.TCPServer):
    allow_reuse_address = True


def main():
    parser = argparse.ArgumentParser(description="Servidor HTTP local para enviar APKs ao Meoflix.")
    parser.add_argument("--port", type=int, default=8080, help="Porta HTTP (padrao: 8080)")
    args = parser.parse_args()

    lan_ip = get_lan_ip()
    print(f"Servidor pronto! Acesse no navegador do Meoflix: http://{lan_ip}:{args.port}", flush=True)
    with ReusableTCPServer(("0.0.0.0", args.port), RetroTransferHandler) as httpd:
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            print("\nServidor encerrado.")


if __name__ == "__main__":
    main()
