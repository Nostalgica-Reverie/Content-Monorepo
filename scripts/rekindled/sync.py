# Copies the core pack into every title update. `packwand batch sync` does the same for the whole repo.
import os, shutil

os.chdir(os.path.dirname(os.path.abspath(__file__)) + '/../..')
CORE = 'modpacks/.bases/rekindled-common/1.21.1-neoforge'
SHARED = ('required_data/Rekindled Legacy Datapack', 'required_resources/Rekindled Legacy Assets')

for tu in (1, 3, 5, 7, 9):
    pack, count = f'modpacks/rekindled/1.21.1-neoforge-tu{tu}', 0
    for name in SHARED:
        shutil.rmtree(f'{pack}/global_packs/{name}', ignore_errors=True)
    for top in ('mods', 'config', 'global_packs', 'resourcepacks'):
        for folder, _, files in os.walk(f'{CORE}/{top}'):
            for name in files:
                if name.endswith(('.jar', '.zip')):
                    continue
                source = os.path.join(folder, name)
                target = os.path.join(pack, os.path.relpath(source, CORE))
                os.makedirs(os.path.dirname(target), exist_ok=True)
                shutil.copyfile(source, target)
                count += 1
    print(f'TU{tu}: {count} files from the core pack')
