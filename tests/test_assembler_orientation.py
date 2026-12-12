"""Check model poses, wall lever-tip height, and unchanged floor/ceiling states."""
import json
import math
from pathlib import Path

root = Path('src/main/resources/assets/spacecraft')
variants = json.loads((root / 'blockstates/physics_assembler.json').read_text())['variants']
models = {}
for name in ('physics_assembler', 'physics_assembler_up'):
    models[name] = json.loads((root / 'models/block' / f'{name}.json').read_text())

def variant(facing, up):
    return variants[f'facing={facing},lever_up={str(up).lower()}']

def knob_z_after_model_rotation(name):
    knob = models[name]['elements'][17]
    pivot = knob['rotation']['origin']
    assert knob['rotation']['axis'] == 'x' and pivot == [8, 7, 8]
    angle = math.radians(knob['rotation']['angle'])
    y = (knob['from'][1] + knob['to'][1]) / 2
    z = (knob['from'][2] + knob['to'][2]) / 2
    return pivot[2] + (y - pivot[1]) * math.sin(angle) + (z - pivot[2]) * math.cos(angle)

for direction in ('north', 'south', 'east', 'west'):
    down, up = variant(direction, False), variant(direction, True)
    assert down['x'] == up['x'] == 90
    assert down.get('y', 0) == up.get('y', 0)
    down_model, up_model = (v['model'].split('/')[-1] for v in (down, up))
    # Blockstate X=90 maps local Z to world Y; later Y rotations keep Y unchanged.
    assert knob_z_after_model_rotation(up_model) > knob_z_after_model_rotation(down_model), direction

for direction in ('up', 'down'):
    assert variant(direction, False)['model'].endswith('/physics_assembler')
    assert variant(direction, True)['model'].endswith('/physics_assembler_up')
print('All wall lever orientations and unchanged floor/ceiling model mappings passed')
