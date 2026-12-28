"""Exercise two harvests in a disposable copy created with an actual old Forge installation."""
from pathlib import Path
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--forge', required=True)
    for name in ('server', 'java', 'eula', 'output', 'old', 'jar', 'probe', 'kitchen'):
        parser.add_argument('--' + name, type=Path, required=name != 'kitchen')
    args = parser.parse_args()
    if 'eula=true' not in args.eula.read_text().splitlines():
        raise SystemExit("Supply an existing accepted EULA")
    launcher = Path('libraries/net/minecraftforge/forge') / args.forge / ('win_args.txt' if os.name == 'nt' else 'unix_args.txt')
    if not (args.server / launcher).is_file():
        raise SystemExit('Forge version mismatch')
    args.output.mkdir(parents=True, exist_ok=True)
    root = Path(tempfile.mkdtemp(prefix='upgrade-', dir=args.output))
    print('Breeding evidence', root, flush=True)
    for phase in ('breedingOld', 'breedingFirst', 'breedingSecond'):
        old = phase == 'breedingOld'
        cwd = root / ('baseline' if old else 'copy')
        if phase != 'breedingSecond':
            cwd.mkdir()
            (cwd / 'libraries').symlink_to((args.server / 'libraries').resolve(), target_is_directory=True)
            shutil.copyfile(args.eula, cwd / 'eula.txt')
            if not old:
                shutil.copytree(root / 'baseline/world', cwd / 'world')
            (cwd / 'server.properties').write_text(
                'server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-name=world\n'
                'level-seed=20261120\nallow-nether=false\nspawn-protection=0\n'
                'generate-structures=false\nview-distance=2\nsimulation-distance=2\n'
                'level-type=minecraft\\:flat\n'
                'generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},'
                '{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],'
                '"biome":"minecraft:plains"}\n')
            mods = cwd / 'mods'
            mods.mkdir()
            artifacts = [args.old / args.jar.name if old else args.jar, args.probe]
            if args.kitchen:
                name = args.jar.name.replace('mhera-', 'cvera-')
                artifacts.append(args.old.parent / 'cultivera' / name if old else
                                 args.kitchen / 'src/forge' / args.forge.split('-')[0] / 'build/libs' / name)
            for artifact in artifacts:
                shutil.copyfile(artifact, mods / artifact.name)
            (cwd / 'sha256.json').write_text(json.dumps({
                f.name: hashlib.sha256(f.read_bytes()).hexdigest() for f in artifacts}, indent=2))
        with (cwd / (phase + '.log')).open('wb') as out:
            subprocess.run([str(args.java), '-XX:ActiveProcessorCount=4', '-Xmx1600M',
                            '-Dmhera.breeding.dual=' + str(bool(args.kitchen)).lower(),
                            '-Dmhera.crop.phase=' + phase, '@' + str(launcher), 'nogui'],
                           cwd=cwd, stdout=out, stderr=subprocess.STDOUT, check=True, timeout=240)
        if not (cwd / (phase + '.passed')).is_file() or not (cwd / 'world/level.dat').is_file():
            raise SystemExit(f'Failed {phase} in {cwd}')
        print(args.forge, phase, 'passed', flush=True)


if __name__ == '__main__':
    main()
