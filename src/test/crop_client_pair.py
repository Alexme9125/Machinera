"""Check one 1.21.1 field from English and Chinese clients on the same dedicated server."""

import argparse
from pathlib import Path
import shutil
import time
import json

from client_acceptance import companion, launch
from crop_client_acceptance import NAMES, PLANT, SPECIES, capture, genome, seed_named, setup_packs
from platform_play_check import Client, leave


def join(client, player, language):
    client.check("ready", lambda s: s["screen"] == "TitleScreen" and not s["overlay"])
    client.enter("connect", "connected")
    client.run.command(f'item replace entity {player} hotbar.1 with mhera:crop_seed_bag'
                       f'[mhera:crop_genome="{genome(4)}"]')
    client.check("login-catalog", lambda s: s["player"] == player and seed_named(s, SPECIES)
                 and not seed_named(s, "Missing") and not seed_named(s, "缺少"))
    client.act("pack-on")
    client.check("translated", lambda s: s["reloadDone"] and not s["overlay"]
                 and seed_named(s, NAMES[language][0]))


def observe(clients, label, available):
    for client, player, language, _ in clients:
        missing = "缺少" if language == "zh_cn" else "Missing"
        expected = NAMES[language][0] if available else missing
        client.check(label, lambda s: s["world"] and s["player"] == player
                     and s["uiTarget"] == PLANT and seed_named(s, expected))
        capture(client, label)


def breeding(run, clients):
    """Pair on a real lattice, test a private journal after rejoin and race two seed harvests."""
    en, zh = (row[0] for row in clients)
    send = run.command
    send('gamerule randomTickSpeed 0')
    send('fill 2 100 -1 2 100 1 minecraft:air')
    send('setblock 2 98 0 minecraft:dirt')
    send('setblock 3 99 2 minecraft:water')
    send('fill 2 99 -1 2 99 1 minecraft:farmland[moisture=7]')
    for client, player, _, position in clients:
        send(f'gamemode survival {player}')
        send(f'clear {player}')
        send(f'tp {player} {position}')
    for z, name, age, role in ((-1, 'wheat', 7, 1), (1, 'reed', 2, 2)):
        send(f'setblock 2 100 {z} mhera:{name}_crop[age={age},role={role}]'
             + '{cropVersion:1d,breedingRole:' + str(role) + 'd,statGrowth:20d,statGain:4d,statResistance:12d}')
    send('setblock 2 100 0 mhera:crop_stick')
    send('item replace entity P2Tester weapon.mainhand with mhera:crop_stick')
    en.check('ready-to-cross', lambda s: s['uiHeld'] == 'mhera:crop_stick' and s['uiTarget'] == 'mhera:crop_stick')
    en.act('ui-use-on:crop_stick')
    en.check('second-stick-paid', lambda s: s['uiHeld'] == 'minecraft:air', 15)
    send('gamerule randomTickSpeed 512')
    for client, *_ in clients:
        client.check('new-reed', lambda s: s['uiTarget'] == 'mhera:sticky_reed_crop', 30)
    en.check('journal', lambda s: 'Recorded' in s['chat'], 10)
    if '已记录' in zh.act('state')['chat']:
        raise AssertionError("Spectator learned the breeding route")
    time.sleep(7)
    send('gamerule randomTickSpeed 0')
    send('data get block 2 100 0')
    capture(en, 'selected_parents')
    for client, player, *_ in clients:
        send(f'item replace entity {player} weapon.mainhand with minecraft:shears')
        client.check('shears', lambda s: s['uiHeld'] == 'minecraft:shears')
    for client, *_ in clients:
        client.act('ui:sticky_reed_crop')
    time.sleep(1)
    bags = [it for client, *_ in clients for it in client.act('state')['uiInventory']
            if it['item'] == 'mhera:crop_seed_bag']
    if len(bags) != 1 or bags[0]['count'] != 1 or 'mhera:sticky_reed' not in bags[0]['mhera:crop_genome']:
        raise AssertionError(f"Expected one genetic bag across both players, got {bags}")
    leave(en, 'breeder-left')
    en.enter('connect', 'breeder-returned')
    send('setblock 2 100 0 mhera:crop_stick[crossed=true]')
    for client, player, *_ in clients:
        send(f'item replace entity {player} weapon.mainhand with mhera:cropnalyzer[mhera:fe=4000L]')
        client.check('recheck', lambda s: s['uiTarget'] == 'mhera:crop_stick' and s['uiHeld'] == 'mhera:cropnalyzer')
        client.act('ui-use-on:cropnalyzer')
    en.check('known-after-rejoin', lambda s: 'Known' in s['chat'], 12)
    zh.check('still-private', lambda s: '本次配对' in s['chat'], 12)
    for z, species, role, active in ((-1, 'resin_grass', 0, False), (0, 'field_bell', 3, True),
                                     (1, 'drought_flower', 0, True), (2, 'filter_cotton', 0, False)):
        send(f'setblock 2 99 {z} minecraft:farmland[moisture=7]')
        send(f'setblock 2 100 {z} mhera:crop_carrier[role={role},powered={str(active).lower()},age={3 if role else 0}]'
             + '{cropVersion:1d,cropSeed:"v1|mhera:' + species + '|4|mhera:form=Mg",cropStage:3d,breedingRole:' + str(role) + 'd}')
    send('tp P2Peer 6.5 100 4.5 90 18')
    send('tp P2Tester -0.75 100 0.95 -90 22')
    send('item replace entity P2Tester weapon.mainhand with minecraft:air')
    en.check('new-models', lambda s: s['uiTarget'] == PLANT and s['uiHeld'] == 'minecraft:air')
    capture(en, 'new_cultivars')
    (run.directory / 'breeding.json').write_text(json.dumps({
        'bag': bags, 'discovery': en.checks['journal']['chat'],
        'afterRejoin': en.checks['known-after-rejoin']['chat'], 'spectator': zh.checks['still-private']['chat']
    }, indent=2, ensure_ascii=False), encoding='utf-8')


def exercise(run, peer):
    setup_packs(run)
    resources = Path("client/resourcepacks/qa-status")
    shutil.copytree(run.directory / resources, peer.directory / resources)
    primary, secondary = Client(run), Client(peer)
    clients = [
        (primary, "P2Tester", "en_us", "0.2 100 0.5 -90 26"),
        (secondary, "P2Peer", "zh_cn", "4.8 100 0.5 90 26"),
    ]
    for client, player, language, _ in clients:
        join(client, player, language)
    run.command("list")
    run.command("time set noon")
    run.command("weather clear")
    run.command("gamerule randomTickSpeed 0")
    run.command("fill -4 99 -4 9 99 4 minecraft:stone")
    run.command("fill 2 99 -1 2 99 1 minecraft:farmland[moisture=7]")
    for _, player, _, position in clients:
        run.command(f"tp {player} {position}")
    for z, stage in ((-1, 0), (0, 5), (1, 11)):
        run.command(f'setblock 2 100 {z} {PLANT}[crossed=true]'
                    + '{cropSeed:"' + genome(4) + '",cropFrame:"mhera:crop_stick",cropStage:'
                    + str(stage) + '.0d}')
    observe(clients, "both_connected", True)
    run.command('datapack disable "file/crop-acceptance"')
    observe(clients, "both_paused", False)
    leave(secondary, "peer_left")
    secondary.enter("connect", "peer_rejoined_while_paused")
    observe(clients, "both_still_paused", False)
    run.command('datapack enable "file/crop-acceptance"')
    observe(clients, "both_restored", True)
    breeding(run, clients)
    run.command("list")
    leave(secondary, "exit")
    leave(primary, "exit")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, required=True)
    parser.add_argument("--prepared", action="store_true")
    args = parser.parse_args()
    with launch(args.directory, prepared=args.prepared, language="en_us") as run:
        with companion(run, "zh_cn") as peer:
            exercise(run, peer)


if __name__ == "__main__":
    main()
