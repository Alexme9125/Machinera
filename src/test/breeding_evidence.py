"""Collect matching, completed upgrade runs. Only produce a matrix for all ten installations."""
import argparse
import csv
import hashlib
import json
from pathlib import Path
import re
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
TARGETS = ('1.19.2', '1.20.1', '1.21.1', '26.1.2', '26.2')


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def require(condition, message):
    if not condition:
        raise ValueError(message)


def packaged_species(path, namespace):
    prefix = f'data/{namespace}/mhera_crops/species/'
    with ZipFile(path) as jar:
        return {namespace + ':' + Path(name).stem: json.loads(jar.read(name))
                for name in jar.namelist() if name.startswith(prefix) and name.endswith('.json')}


def find_run(platform, old, current):
    folder = platform / 'build/run'
    pattern = 'breeding/*/copy/breedingSecond.passed' if platform.parent.name == 'forge' else 'breeding-*/copy/breedingSecond.passed'
    for mark in sorted(folder.glob(pattern), key=lambda f: f.stat().st_mtime_ns, reverse=True):
        root = mark.parents[1]
        phases = ((root / 'baseline', 'breedingOld'), (root / 'copy', 'breedingFirst'),
                  (root / 'copy', 'breedingSecond'))
        if not all((d / (phase + '.passed')).is_file() and (d / (phase + '.tsv')).is_file()
                   and (d / 'world/level.dat').is_file() for d, phase in phases):
            continue
        if len({(d / (phase + '.passed')).read_text().strip() for d, phase in phases}) != 3:
            continue
        valid = True
        for label, expected in [('baseline', old), ('copy', current)]:
            jars = (root / label / 'mods').glob('*.jar')
            installed = {p.name: sha(p) for p in jars if not p.name.startswith('mhera_crop_checks-')}
            if installed != expected:
                valid = False
                break
        if valid:
            return root
    raise FileNotFoundError(f'No complete, hash-matched {platform} run for {current}')


def collect(cultivera, field_report, baseline, out):
    with field_report.open(encoding='utf-8-sig') as f:
        fields = list(csv.DictReader(f, delimiter='\t'))
    require(len(fields) == 65, 'Expected 13 field records per target')
    lock = dict(line.split('=', 1) for line in (cultivera / 'gradle/dependencies.properties').read_text().splitlines()
                if '=' in line)
    evidence, records = [], []
    for mc in TARGETS:
        loader = 'forge' if mc in TARGETS[:2] else 'neoforge'
        platform = ROOT / 'src' / loader / mc
        main = platform / 'build/libs' / f'mhera-{loader}-{mc}-4.1.0.jar'
        addon = cultivera / 'src' / loader / mc / 'build/libs' / f'cvera-{loader}-{mc}-4.1.0.jar'
        host = sha(main)
        require(host == lock[main.name] == sha(cultivera / '.deps' / main.name), 'Host mismatch ' + mc)
        definitions = packaged_species(main, 'mhera')
        routes = {k: v['cross'] for k, v in definitions.items() if 'cross' in v}
        kitchen = packaged_species(addon, 'cvera')
        require((len(definitions), len(routes), len(kitchen)) == (54, 33, 13), 'Wrong roster ' + mc)
        farm = {row['child']: row for row in fields if row['mc'] == mc}
        require(farm.keys() == kitchen.keys(), 'Missing field record ' + mc)
        for dual in (False, True):
            mode = '双装' if dual else '单装'
            current, old = {main.name: host}, {main.name: sha(baseline / 'machinera' / main.name)}
            if dual:
                current[addon.name] = sha(addon)
                old[addon.name] = sha(baseline / 'cultivera' / addon.name)
            root = find_run(platform, old, current)
            first = (root / 'copy/breedingFirst.tsv').read_text().splitlines()
            second = (root / 'copy/breedingSecond.tsv').read_text().splitlines()
            require(all(any(line.startswith(item) for line in first)
                        for item in ('first harvest 16', 'frame removed 16', 'soil removed 16')), root)
            require(any('old grape harvested once' in line for line in first) == dual, root)
            require(sum('1 diamond in' in line for line in second) == 4, root)
            require(sum(line.startswith('signal ') for line in second) == 3, root)
            perf = [line for line in second if line.startswith('random tick callbacks ')]
            require(len(perf) == 3, root)
            actual = {line.split('\t')[0]: line.split('\t')[1:] for line in second if '\t' in line}
            require(set(actual) == set(routes) | (set(kitchen) if dual else set()), root)
            for species, data in sorted(actual.items()):
                if species in routes:
                    parents, condition, genome, ticks, result = data
                    mother, donor = parents[1:-1].split(', ')
                    require(routes[species] == {'parents': [mother, donor], 'condition': condition}, species)
                    form = re.search(r'mhera:form=([12])', genome).group(1)
                    if species == 'mhera:blazereed':
                        condition += ' + minecraft:blaze_powder'
                    field = ''
                else:
                    label, ticks, result = data
                    row = farm[species]
                    require(label == 'kitchen trellis' and row['host_sha256'] == host
                            and row['generations'] == '3' and row['costFe'] == '124', species)
                    mother, donor, condition, form = (row[k] for k in ('mother', 'pollen', 'condition', 'form'))
                    field = row['count'] + ' ' + row['produce']
                require(int(ticks) > 0 and result not in ('', '[]'), species)
                records.append([mc, loader, mode, species, mother, donor, condition, form,
                                ticks, result, field, str(root.relative_to(ROOT))])
            evidence.append(dict(version=mc, mode=mode, before=old, after=current,
                                 run=str(root.relative_to(ROOT)), records=len(actual), callbacks=perf,
                                 first=first, regrowth=[s for s in second if s.startswith('new ')]))
    require(len(records) == 395, 'Incomplete coverage')
    out.mkdir(parents=True, exist_ok=True)
    with (out / 'breeding-matrix.tsv').open('w', encoding='utf-8-sig', newline='') as f:
        writer = csv.writer(f, delimiter='\t', lineterminator='\n')
        writer.writerow(['游戏版本', '加载器', '安装组合', '品种', '亲本甲或母株', '亲本乙或花粉',
                         '引种条件', '分型', '架上生长随机刻', '专服作物架实收', '三代选育后田间实收', '升级测试目录'])
        writer.writerows(records)
    (out / 'upgrade-evidence.json').write_text(json.dumps(evidence, ensure_ascii=False, indent=2) + '\n')
    print(f'{len(evidence)} matched upgrades, {len(records)} verified plant records')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--cultivera', type=Path, default=ROOT.parent / 'Cultivera')
    parser.add_argument('--fields', type=Path, required=True, help='Tab-separated output of FieldChecks')
    parser.add_argument('--baseline', type=Path, required=True, help='Old machinera and cultivera subdirectories')
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    collect(args.cultivera, args.fields, args.baseline, args.out)
