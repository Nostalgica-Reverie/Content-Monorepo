# Unpacks files from the Minecraft and mod jars into .cache, so none of them live in the repo
import glob, hashlib, json, os, urllib.request, zipfile

HERE = os.path.dirname(os.path.abspath(__file__)) + '/'
CACHE = HERE + '.cache/'
CORE = HERE + '../../modpacks/.bases/rekindled-common/1.21.1-neoforge/'
MINECRAFT = '1.21.1'
VERSIONS = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'


def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'modpack-tools'}), timeout=120).read()


def download(url, path, algorithm, expected):
    if not os.path.exists(path):
        data = get(url)
        if hashlib.new(algorithm, data).hexdigest() != expected:
            raise SystemExit(f'{url} does not match its {algorithm} hash')
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'wb') as f:
            f.write(data)
    return path


def minecraft():
    path = f'{CACHE}minecraft-{MINECRAFT}.jar'
    if os.path.exists(path):
        return path
    version = next(v for v in json.loads(get(VERSIONS))['versions'] if v['id'] == MINECRAFT)
    client = json.loads(get(version['url']))['downloads']['client']
    return download(client['url'], path, 'sha1', client['sha1'])


def mod(name):
    with open(f'{CORE}mods/{name}.bun.json') as f:
        meta = json.load(f)
    path, source = CORE + 'mods/' + meta['filename'], meta['download']
    return download(source['url'], path, source['hash-format'], source['hash'])


def unpack(name, *folders):
    jar = minecraft() if name == 'minecraft' else mod(name)
    target = f'{CACHE}{os.path.basename(jar)[:-4]}/'
    with zipfile.ZipFile(jar) as z:
        for entry in z.namelist():
            if entry.startswith(folders) and not entry.endswith('/') and not os.path.exists(target + entry):
                z.extract(entry, target)
    return target
