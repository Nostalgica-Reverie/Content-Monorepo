# Unpacks files from the Minecraft and mod jars into .cache, so none of them live in the repo
import glob, hashlib, json, os, urllib.request, zipfile

HERE = os.path.dirname(os.path.abspath(__file__)) + '/'
CACHE = HERE + '.cache/'
CORE = HERE + '../../modpacks/.bases/rekindled-common/1.21.1-neoforge/'
MINECRAFT = '1.21.1'
VERSIONS = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'
TUTORIALS = 'https://github.com/Nostalgica-Reverie/tutorial-addon-worlds/raw/903c3e673b02d75b8c60ecb5cb9527e15beee9ac'
TUTORIAL_HASHES = {
    1: '251a1bfd39e6129d4e8a79feb220d67fc95186104858be960a9d54e0b109153a',
    3: '448427ae5ffa92bbbe3ce63ad78e7ffe087e9535e8a973299f02911937b5b8bc',
    5: '2baa119ae7dbf04bbab6130da1647f6993836e99a21d44c799def2548952c80f',
    7: '1fd3caa77a4809cb334ff25315ce1e84777a4de173ee62d19748ca798a417be5',
    9: 'ed5f5e92aab38148270b2eb7d8b40cb90edf2adec9763abb4f84e68bcc4231c0',
}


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


def minecraft(release=MINECRAFT):
    path = f'{CACHE}minecraft-{release}.jar'
    if os.path.exists(path):
        return path
    version = next(v for v in json.loads(get(VERSIONS))['versions'] if v['id'] == release)
    client = json.loads(get(version['url']))['downloads']['client']
    return download(client['url'], path, 'sha1', client['sha1'])


def old_file(release, name):
    with zipfile.ZipFile(minecraft(release)) as z:
        return z.read(name)


def tutorial(update):
    name = f'tutorial{update}.zip'
    return download(f'{TUTORIALS}/{name}', CACHE + name, 'sha256', TUTORIAL_HASHES[update])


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
