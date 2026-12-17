"""
Servidor Xtream FALSO para testar o Cine TV sem conta real.

    python ferramentas/servidor_teste.py [porta] [pasta-de-midia]

- No app: servidor http://10.0.2.2:8099 (emulador) ou http://IP-DO-PC:8099,
  usuario "teste", senha "teste123".
- Gera capas, logos e um video de teste (precisa de Pillow; o video usa ffmpeg se existir).
- Escuta so em 127.0.0.1 por padrao (o emulador enxerga o PC por 10.0.2.2).
  Para testar de um celular na rede, use HOST=0.0.0.0.
"""
import base64
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

USER, PASS = "teste", "teste123"
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8099
MEDIA = sys.argv[2] if len(sys.argv) > 2 else os.path.join(tempfile.gettempdir(), "cinetv-teste")
HOST = os.environ.get("HOST", "127.0.0.1")

# ------------------------------------------------------------------ dados (titulos inventados)
VOD_CATS = [("1", "✨Filmes | Lançamentos"), ("2", "Filmes | Ação"), ("3", "Filmes | Comédia"), ("9", "Filmes | Adultos +18")]
SERIES_CATS = [("11", "✨SERIES | DORAMA"), ("12", "SERIES | NETFLIX")]
LIVE_CATS = [("21", "Canais Abertos"), ("22", "Canais Esportes"), ("29", "Canais XXX Adultos")]

MOVIES = [
    ("101", "Horizonte Perdido (2025)", "1"), ("102", "A Última Estação (2025)", "1"),
    ("103", "Noite de Neon (2024)", "1"), ("104", "Horizonte Perdido (2025) [Dublado]", "1"),
    ("105", "Correnteza (2024)", "2"), ("106", "Ponto de Fuga (2023)", "2"),
    ("107", "Operação Aurora (2025)", "2"), ("108", "Família no Volante (2024)", "3"),
    ("109", "O Bolo da Vovó (2022)", "3"), ("110", "Vizinhos em Guerra (2025)", "3"),
    ("111", "Filme Protegido", "9"),
]
SERIES = [("201", "Coração de Seul", "11"), ("202", "Primavera em Busan", "11"),
          ("203", "Cidade Submersa", "12"), ("204", "Os Guardiões", "12")]
CHANNELS = [("301", "TV Exemplo HD", "21"), ("302", "Canal Notícias 24h", "21"), ("303", "Rede Cultura Teste", "21"),
            ("304", "Esporte Total", "22"), ("305", "Arena Futebol", "22"), ("309", "Canal Protegido", "29")]

# mais titulos para testar rolagem e fileiras (Filme de teste 1, 2, ...)
for _i in range(36):
    MOVIES.append((str(400 + _i), "Filme de teste %d (%d)" % (_i + 1, 2020 + _i % 6), "123"[_i % 3]))
for _i in range(16):
    SERIES.append((str(500 + _i), "Série de teste %d" % (_i + 1), "11" if _i % 2 else "12"))

COLORS = [(124, 58, 237), (217, 70, 239), (14, 165, 233), (234, 88, 12), (22, 163, 74), (220, 38, 38), (202, 138, 4)]


def make_media():
    os.makedirs(MEDIA, exist_ok=True)
    try:
        from PIL import Image, ImageDraw, ImageFont
    except ImportError:
        print("Pillow nao instalado: sem capas.")
        return

    def font(sz):
        for f in ("C:/Windows/Fonts/segoeuib.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"):
            try:
                return ImageFont.truetype(f, sz)
            except OSError:
                pass
        return ImageFont.load_default()

    def poster(name, title, i, size=(300, 450)):
        p = os.path.join(MEDIA, name)
        if os.path.exists(p):
            return
        a, b = COLORS[i % len(COLORS)], COLORS[(i + 3) % len(COLORS)]
        w, h = size
        im = Image.new("RGB", size)
        px = im.load()
        for y in range(h):
            for x in range(w):
                t = y / h
                px[x, y] = tuple(int(a[k] * (1 - t) + b[k] * t * 0.6) for k in range(3))
        d = ImageDraw.Draw(im)
        words, lines, cur = title.split(), [], ""
        for wd in words:
            if len(cur + " " + wd) > 12 and cur:
                lines.append(cur)
                cur = wd
            else:
                cur = (cur + " " + wd).strip()
        lines.append(cur)
        y0 = h * 0.62 if h > w else h / 2 - 20 * len(lines)
        for ln in lines:
            d.text((w / 2, y0), ln, font=font(int(w / 9)), fill="white", anchor="mm")
            y0 += w / 8
        im.save(p)

    for i, (sid, n, _) in enumerate(MOVIES):
        poster("m%s.png" % sid, n.split("(")[0], i)
        poster("b%s.png" % sid, n.split("(")[0], i + 2, (800, 450))
    for i, (sid, n, _) in enumerate(SERIES):
        poster("s%s.png" % sid, n, i + 1)
    for i, (sid, n, _) in enumerate(CHANNELS):
        poster("c%s.png" % sid, n, i + 4, (240, 160))

    ff = shutil.which("ffmpeg")
    mp4 = os.path.join(MEDIA, "video.mp4")
    if ff and not os.path.exists(mp4):
        subprocess.run([ff, "-y", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=25",
                        "-f", "lavfi", "-i", "sine=frequency=440", "-t", "90", "-c:v", "libx264", "-profile:v", "main",
                        "-pix_fmt", "yuv420p", "-c:a", "aac", "-movflags", "+faststart", mp4], check=False)
    hls = os.path.join(MEDIA, "hls")
    if ff and not os.path.exists(os.path.join(hls, "index.m3u8")):
        os.makedirs(hls, exist_ok=True)
        subprocess.run([ff, "-y", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=25",
                        "-f", "lavfi", "-i", "sine=frequency=660", "-t", "60", "-c:v", "libx264", "-pix_fmt", "yuv420p",
                        "-c:a", "aac", "-f", "hls", "-hls_time", "4", "-hls_list_size", "0",
                        "-hls_segment_filename", os.path.join(hls, "seg%03d.ts"), os.path.join(hls, "index.m3u8")], check=False)


# ------------------------------------------------------------------ respostas
def base():
    return "http://%s" % HANDLER_HOST[0]


HANDLER_HOST = ["10.0.2.2:%d" % PORT]


def img(name):
    return base() + "/img/" + name


def api(q):
    if q.get("username") != USER or q.get("password") != PASS:
        return {"user_info": {"auth": 0}}
    a = q.get("action")
    now = int(time.time())
    if a is None:
        return {"user_info": {"auth": 1, "status": "Active", "username": USER, "exp_date": str(now + 86400 * 90),
                              "max_connections": "1"}, "server_info": {"url": "teste"}}
    if a == "get_vod_categories":
        return [{"category_id": c, "category_name": n} for c, n in VOD_CATS]
    if a == "get_series_categories":
        return [{"category_id": c, "category_name": n} for c, n in SERIES_CATS]
    if a == "get_live_categories":
        return [{"category_id": c, "category_name": n} for c, n in LIVE_CATS]
    cat = q.get("category_id")
    if a == "get_vod_streams":
        return [{"stream_id": s, "name": n, "stream_icon": img("m%s.png" % s), "category_id": c, "added": str(now - i * 3600),
                 "container_extension": "mp4", "rating": "7.5"} for i, (s, n, c) in enumerate(MOVIES) if not cat or c == cat]
    if a == "get_series":
        return [{"series_id": s, "name": n, "cover": img("s%s.png" % s), "category_id": c, "last_modified": str(now - i * 7200),
                 "rating": "8"} for i, (s, n, c) in enumerate(SERIES) if not cat or c == cat]
    if a == "get_live_streams":
        return [{"stream_id": s, "name": n, "stream_icon": img("c%s.png" % s), "category_id": c}
                for s, n, c in CHANNELS if not cat or c == cat]
    if a == "get_vod_info":
        vid = q.get("vod_id", "101")
        return {"info": {"plot": "Sinopse de teste: uma história inventada só para testar a tela de detalhes no celular e na TV.",
                         "genre": "Aventura, Drama", "releasedate": "2025-03-01", "rating": "7.5", "duration": "01:32:10",
                         "backdrop_path": [img("b%s.png" % vid)], "movie_image": img("m%s.png" % vid)}}
    if a == "get_series_info":
        sid = q.get("series_id", "201")
        name = dict((s, n) for s, n, _ in SERIES).get(sid, "Série")
        eps = {}
        for season in (1, 2):
            eps[str(season)] = [{"id": "%s%d%02d" % (sid, season, e), "episode_num": e, "season": season,
                                 "title": "%s - S%02dE%02d - Capítulo %d" % (name, season, e, e), "container_extension": "mp4",
                                 "info": {"duration_secs": 90, "plot": "Episódio de teste."}} for e in range(1, 7)]
        return {"info": {"name": name, "cover": img("s%s.png" % sid), "plot": "Série de teste com duas temporadas.",
                         "genre": "Drama", "releaseDate": "2024-05-01", "rating": "8", "backdrop_path": [img("s%s.png" % sid)]},
                "episodes": eps}
    if a == "get_short_epg":
        t = time.localtime()
        h = t.tm_hour

        def b(s):
            return base64.b64encode(s.encode()).decode()
        return {"epg_listings": [
            {"title": b("Jornal da Manhã"), "start": "2026-01-01 %02d:00:00" % h, "end": "2026-01-01 %02d:00:00" % ((h + 1) % 24)},
            {"title": b("Filme da Tarde"), "start": "2026-01-01 %02d:00:00" % ((h + 1) % 24), "end": "2026-01-01 %02d:00:00" % ((h + 2) % 24)}]}
    return []


class H(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        sys.stdout.write("%s %s\n" % (self.command, self.path.split("?")[0]))

    def send_file(self, path, ctype):
        if not os.path.exists(path):
            self.send_error(404)
            return
        size = os.path.getsize(path)
        rng = self.headers.get("Range")
        start, end = 0, size - 1
        if rng and rng.startswith("bytes="):
            a, _, b = rng[6:].partition("-")
            start = int(a) if a else 0
            end = int(b) if b else size - 1
            self.send_response(206)
            self.send_header("Content-Range", "bytes %d-%d/%d" % (start, end, size))
        else:
            self.send_response(200)
        self.send_header("Content-Type", ctype)
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        self.end_headers()
        with open(path, "rb") as f:
            f.seek(start)
            left = end - start + 1
            while left > 0:
                chunk = f.read(min(65536, left))
                if not chunk:
                    break
                try:
                    self.wfile.write(chunk)
                except (BrokenPipeError, ConnectionResetError):
                    return
                left -= len(chunk)

    def do_GET(self):
        if self.headers.get("Host"):
            HANDLER_HOST[0] = self.headers["Host"]
        u = urlparse(self.path)
        p = u.path
        if p == "/player_api.php":
            q = {k: v[0] for k, v in parse_qs(u.query).items()}
            body = json.dumps(api(q), ensure_ascii=False).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
        elif p.startswith("/img/"):
            self.send_file(os.path.join(MEDIA, os.path.basename(p)), "image/png")
        elif p.endswith(".m3u8"):
            self.send_file(os.path.join(MEDIA, "hls", "index.m3u8"), "application/vnd.apple.mpegurl")
        elif p.endswith(".ts"):
            name = os.path.basename(p)
            if not name.startswith("seg"):
                self.send_error(404)  # TS direto nao suportado aqui; o app usa HLS
                return
            self.send_file(os.path.join(MEDIA, "hls", name), "video/mp2t")
        elif p.startswith("/movie/") or p.startswith("/series/"):
            self.send_file(os.path.join(MEDIA, "video.mp4"), "video/mp4")
        else:
            self.send_error(404)


if __name__ == "__main__":
    make_media()
    print("Servidor de teste em http://%s:%d  (midia em %s)" % (HOST, PORT, MEDIA))
    ThreadingHTTPServer((HOST, PORT), H).serve_forever()
