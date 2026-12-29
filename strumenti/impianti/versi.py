"""Mette i punti di ogni impianto dalla stazione bassa a quella alta. Uso: versi.py impianti.txt cartella-delle-quote

Le quote vengono dai riquadri Terrain Tiles e, dove il dislivello è poco, dal modello Copernicus a 30 m, più preciso.
Servono le librerie rasterio e pillow. Dove il verso resta dubbio in fondo alla riga c'è «?»."""
import collections, concurrent.futures, math, os, sys, urllib.request
import rasterio
from PIL import Image
from rasterio.windows import Window

elenco, cartella = sys.argv[1:]
ZOOM = 12
# Tra le due fonti il dislivello di un impianto cambia al massimo di 72 m: da qui in su il verso è certo.
TANTO = 100
# Meno di così è in piano, o quasi.
POCO = 10


def riquadro(punto):
    n = 256 * 2 ** ZOOM
    return ((punto[1] + 180) / 360 * n - .5, (1 - math.asinh(math.tan(math.radians(punto[0]))) / math.pi) / 2 * n - .5)


def in_mezzo(x, y, quota):
    """La quota in un punto da quelle dei quattro vicini."""
    c, r = math.floor(x), math.floor(y)
    u, v = x - c, y - r
    return ((quota(c, r) * (1 - u) + quota(c + 1, r) * u) * (1 - v)
            + (quota(c, r + 1) * (1 - u) + quota(c + 1, r + 1) * u) * v)


def dai_riquadri(punti):
    dove = [riquadro(p) for p in punti]
    servono = {((c + i) // 256, (r + j) // 256) for x, y in dove for c, r in [(math.floor(x), math.floor(y))] for i in (0, 1) for j in (0, 1)}
    file = {t: f'{cartella}/{t[0]}-{t[1]}.png' for t in servono}

    def scarica(t):
        if not os.path.exists(file[t]):
            urllib.request.urlretrieve(f'https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{ZOOM}/{t[0]}/{t[1]}.png', file[t])
    with concurrent.futures.ThreadPoolExecutor(8) as insieme:
        list(insieme.map(scarica, servono))
    aperti = {t: Image.open(f).convert('RGB').load() for t, f in file.items()}

    def quota(c, r):
        rosso, verde, blu = aperti[c // 256, r // 256][c % 256, r % 256]
        return rosso * 256 + verde + blu / 256 - 32768
    return [in_mezzo(x, y, quota) for x, y in dove]


def da_copernicus(punti):
    zone = collections.defaultdict(list)
    for p in set(punti):
        zone[math.floor(p[0]), math.floor(p[1])].append(p)

    def leggi(zona):
        nome = f'Copernicus_DSM_COG_10_N{zona[0]:02d}_00_E{zona[1]:03d}_00_DEM'
        with rasterio.open(f'/vsicurl/https://copernicus-dem-30m.s3.amazonaws.com/{nome}/{nome}.tif') as modello:
            quote = {}
            for lat, lon in zone[zona]:
                x, y = ~modello.transform * (lon, lat)
                c, r = (min(max(math.floor(q - .5), 0), lato - 2) for q, lato in ((x, modello.width), (y, modello.height)))
                quattro = modello.read(1, window=Window(c, r, 2, 2))
                quote[lat, lon] = in_mezzo(x - .5, y - .5, lambda i, j: float(quattro[min(max(j - r, 0), 1), min(max(i - c, 0), 1)]))
            return quote
    with concurrent.futures.ThreadPoolExecutor(8) as insieme:
        return {p: q for quote in insieme.map(leggi, zone) for p, q in quote.items()}


os.makedirs(cartella, exist_ok=True)
impianti = []
for riga in open(elenco, encoding='utf-8'):
    tipo, nome, punti = riga.rstrip('\n').split('\t')[:3]
    impianti.append((tipo, nome, [tuple(map(float, p.split(','))) for p in punti.split(' ')]))

quote = dai_riquadri([p for _, _, linea in impianti for p in (linea[0], linea[-1])])
sale = [alta - bassa for bassa, alta in zip(quote[::2], quote[1::2])]
precise = da_copernicus([p for s, (_, _, linea) in zip(sale, impianti) if abs(s) < TANTO for p in (linea[0], linea[-1])])

girati, dubbi = [], []
with open(elenco, 'w', encoding='utf-8') as uscita:
    for prima, (tipo, nome, linea) in zip(sale, impianti):
        verso, certo = prima, True
        if abs(prima) < TANTO:
            verso = precise[linea[-1]] - precise[linea[0]]
            # Chi disegna un impianto su OpenStreetMap deve farlo dal basso in alto, e quasi sempre è così.
            accordo = prima * verso > 0 and abs(prima) >= POCO / 2 or verso > 0 and prima > -POCO / 2
            certo = abs(verso) >= POCO and accordo
        if certo and verso < 0:
            linea = linea[::-1]
            girati.append(nome)
        if not certo:
            dubbi.append((nome, round(prima), round(verso)))
        uscita.write('\t'.join([tipo, nome, ' '.join(f'{lat:.5f},{lon:.5f}' for lat, lon in linea)] + ['?'] * (not certo)) + '\n')
print(len(impianti), 'impianti, girati', len(girati), 'dubbi', dubbi)
