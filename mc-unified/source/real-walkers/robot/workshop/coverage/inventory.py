#!/usr/bin/env python3
"""List packaged Create block IDs, without loading Minecraft. Python 3.9+."""
import argparse
import collections
import csv
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import zipfile

GROUPS = {
    'kinetic-source': 'creative_motor hand_crank valve_handle water_wheel large_water_wheel steam_engine windmill_bearing',
    'transmission': 'adjustable_chain_gearshift clutch cogwheel encased_chain_drive flywheel gearbox gearshift large_cogwheel powered_shaft rotation_speed_controller sequenced_gearshift shaft metal_girder_encased_shaft chain_conveyor',
    'processing': 'basin blaze_burner crushing_wheel deployer encased_fan mechanical_crafter mechanical_drill mechanical_harvester mechanical_mixer mechanical_plough mechanical_press mechanical_roller mechanical_saw millstone spout item_drain',
    'logistics': 'belt chute content_observer creative_crate creative_fluid_tank depot encased_fluid_pipe fluid_pipe fluid_tank fluid_valve glass_fluid_pipe hose_pulley item_hatch item_vault mechanical_arm mechanical_pump package_frogport packager portable_fluid_interface portable_storage_interface postbox redstone_requester repackager smart_chute smart_fluid_pipe stock_link stock_ticker stockpile_switch toolbox weighted_ejector andesite_belt_funnel brass_belt_funnel andesite_funnel brass_funnel andesite_tunnel brass_tunnel',
    'movement': 'cart_assembler clockwork_bearing contraption_controls controller_rail controls elevator_contact elevator_pulley gantry_carriage gantry_shaft large_bogey linear_chassis mechanical_bearing mechanical_piston minecart_anchor piston_extension_pole pulley_magnet radial_chassis rope_pulley sail sail_frame secondary_linear_chassis seat small_bogey sticker sticky_mechanical_piston track track_observer track_signal track_station train_door train_trapdoor turntable',
    'control': 'analog_lever desk_bell display_board display_link factory_gauge lectern_controller nixie_tube nozzle powered_latch powered_toggle_latch pulse_extender pulse_repeater pulse_timer redstone_contact redstone_link rose_quartz_lamp speedometer steam_whistle stressometer',
    'utility': 'chocolate clipboard copper_backtank cuckoo_clock experience_block haunted_bell honey mysterious_cuckoo_clock netherite_backtank peculiar_bell placard schematic_table schematicannon',
    'internal-component': 'copycat_base crushing_wheel_controller fake_track lit_blaze_burner mechanical_piston_head rope steam_whistle_extension water_wheel_structure',
}
CLASSIFICATION = {block: group for group, blocks in GROUPS.items() for block in blocks.split()}
COLORS = r'(?:light_blue|light_gray|black|blue|brown|cyan|gray|green|lime|magenta|orange|pink|purple|red|white|yellow)_'
VARIANT = re.compile(COLORS + r'(nixie_tube|postbox|sail|seat|table_cloth|toolbox|valve_handle)$')
DECORATION = re.compile(
    r'(?:(?:polished_cut|layered|cut|small)_[a-z_]+|[a-z_]+_(?:window(?:_pane)?|casing|bars|door|ladder|scaffolding|table_cloth|pillar|block|ore|bracket)|'
    r'(?:waxed_)?(?:(?:weathered|exposed|oxidized)_)?copper_(?:shingles|tiles|(?:shingle|tile)_(?:slab|stairs))|'
    r'(?:horizontal_|vertical_)?framed_glass(?:_pane|_trapdoor)?|tiled_glass(?:_pane)?|'
    r'andesite_alloy_block|copycat_(?:panel|step)|asurine|crimsite|limestone|ochrum|scoria|scorchia|veridium|metal_girder|rose_quartz_tiles|table_cloth)$'
)

def category(block):
    variant = VARIANT.fullmatch(block)
    canonical = variant.group(1) if variant else block
    if canonical in CLASSIFICATION:
        return CLASSIFICATION[canonical]
    if re.fullmatch(r'(?:andesite|brass)_encased_(?:shaft|(?:large_)?cogwheel)', canonical):
        return 'transmission'
    if canonical == 'copper_valve_handle':
        return 'kinetic-source'
    if DECORATION.fullmatch(canonical):
        return 'decoration'
    return 'unclassified'

def model_refs(node):
    if isinstance(node, list):
        for child in node:
            yield from model_refs(child)
    elif isinstance(node, dict):
        for key, value in node.items():
            if key == 'model' and isinstance(value, str):
                yield value
            else:
                yield from model_refs(value)

def inspect(jar, javap=None):
    with zipfile.ZipFile(jar) as z:
        members = set(z.namelist())
        names = json.loads(z.read('assets/create/lang/en_us.json'))
        states = {path.rsplit('/', 1)[1][:-5] for path in members if re.fullmatch(r'assets/create/blockstates/[^/]+\.json', path)}
        translated = {key[len('block.create.'):]: val for key, val in names.items() if re.fullmatch(r'block\.create\.[^.]+', key)}
        bytecode = set()
        if javap:
            listing = subprocess.check_output([javap, '-cp', str(jar), '-c', '-p', 'com.simibubi.create.AllBlocks'], text=True)
            bytecode = set(re.findall(r'// String ([a-z][a-z0-9_]*)\s*$', listing, re.MULTILINE))
        for block in sorted(states | translated.keys()):
            refs = set(model_refs(json.loads(z.read(f'assets/create/blockstates/{block}.json')))) if block in states else set()
            packaged = {ref for ref in refs if ref.startswith('create:') and f'assets/create/models/{ref[7:]}.json' in members}
            yield (f'create:{block}', translated.get(block, ''), category(block),
                   'both' if block in states and block in translated else 'state-only' if block in states else 'language-only',
                   len(packaged), len(refs), ('present' if block in bytecode else 'not-literal') if javap else 'not-inspected',
                   'partial: native power drills down and stationary east; see CHECKPOINT.md' if block == 'mechanical_drill' else 'pending')

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jar', type=pathlib.Path, help='Installed Create base JAR, not an addon')
    parser.add_argument('--javap', help='Optional path to JDK javap for direct string corroboration in AllBlocks.class (not a registry snapshot)')
    args = parser.parse_args()
    rows = list(inspect(args.jar, args.javap))
    writer = csv.writer(sys.stdout)
    writer.writerow(('block_id', 'english_name', 'category', 'resource_evidence', 'packaged_create_models', 'model_refs', 'allblocks_literal', 'robot_evidence'))
    writer.writerows(rows)
    print(f'{args.jar.name} sha256={hashlib.sha256(args.jar.read_bytes()).hexdigest()}', file=sys.stderr)
    for column in (2, 3, 6, 7):
        print(dict(sorted(collections.Counter(r[column] for r in rows).items())), file=sys.stderr)

if __name__ == '__main__':
    main()
