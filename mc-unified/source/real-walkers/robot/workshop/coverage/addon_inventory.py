#!/usr/bin/env python3
"""Inventory installed Create integration resources (no game launch), including JarJar."""
import argparse
from collections import Counter
import csv
from io import BytesIO
import json
from pathlib import Path
import re
import sys
from zipfile import ZipFile

# Only the connected mechanical ecosystem used by this instance, not every mod.
ARCHIVES = ('create-aeronautics-bundled-', 'create_connected-', 'createdieselgenerators-', 'powergrid-', 'sable-neoforge-')
NAMESPACES = {'aeronautics', 'offroad', 'simulated', 'create_connected', 'createdieselgenerators', 'powergrid', 'sable', 'sable_companion'}
STATES = re.compile(r'assets/([^/]+)/blockstates/([^/]+)\.json')
LANGUAGE = re.compile(r'assets/([^/]+)/lang/en_us\.json')
NESTED = re.compile(r'META-INF/jarjar/[^/]+\.jar')

def visit(z, label, rows, depth=0):
    for filename in sorted(set(z.namelist())):
        state=STATES.fullmatch(filename)
        if state and state[1] in NAMESPACES:
            row=rows.setdefault((state[1],state[2]), [set(),set(),set()])
            row[0].add(label)
        lang=LANGUAGE.fullmatch(filename)
        if lang and lang[1] in NAMESPACES:
            prefix=f'block.{lang[1]}.'
            for key, value in json.loads(z.read(filename)).items():
                if key.startswith(prefix) and '.' not in key[len(prefix):]:
                    row=rows.setdefault((lang[1],key[len(prefix):]), [set(),set(),set()])
                    row[1].add(label)
                    row[2].add(value)
        if depth < 2 and NESTED.fullmatch(filename):
            with ZipFile(BytesIO(z.read(filename))) as embedded:
                visit(embedded,label+'!'+filename.rsplit('/',1)[1],rows,depth+1)

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mods',type=Path)
    a=parser.parse_args()
    rows={}
    for path in sorted(a.mods.glob('*.jar')):
        if path.name.startswith(ARCHIVES):
            with ZipFile(path) as z:
                visit(z,path.name,rows)
    writer=csv.writer(sys.stdout)
    writer.writerow(('block_id','english_names','blockstate_archives','language_archives','robot_evidence'))
    for (ns,block),(states,lang,names) in sorted(rows.items()):
        writer.writerow((f'{ns}:{block}','|'.join(sorted(names)),'|'.join(sorted(states)),'|'.join(sorted(lang)),'pending'))
    print(dict(Counter(ns for ns,block in rows)),file=sys.stderr)
    print('state-backed:',dict(Counter(ns for (ns,block),row in rows.items() if row[0])),file=sys.stderr)
    print('state-and-language:',dict(Counter(ns for (ns,block),row in rows.items() if row[0] and row[1])),file=sys.stderr)

if __name__=='__main__':
    main()
