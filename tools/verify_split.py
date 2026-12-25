"""Audit the three final NeoForge archives, including nested Java libraries."""
import hashlib
import io
import json
import sys
from pathlib import Path
from zipfile import ZipFile

CORE = 'dev/capsulearena/'
ARENA = CORE + 'arena/'
AI = CORE + 'ai/'
def audit(core, arena, ai):
    paths = [core, arena, ai]
    seen = {}
    output = {}
    for path, required, forbidden in [
        (core, [CORE+'CapsuleArena', CORE+'api/CombatModes', CORE+'api/PracticeMatch'], [ARENA,AI]),
        (arena, [ARENA+'ArenaMod',ARENA+'battle/SourceRoomService',ARENA+'client/ArenaRoomSetupScreen'], [AI]),
        (ai, [AI+'AiMod',AI+'TacticalBotBrain',AI+'runtime/TacticalAiPlanner',AI+'ScriptBotDriver'], [ARENA])
    ]:
        classes = set()
        def visit(archive):
            for entry in archive.namelist():
                if entry.endswith('.jar'):
                    with ZipFile(io.BytesIO(archive.read(entry))) as inner:
                        visit(inner)
                if not entry.endswith('.class'):
                    continue
                name = entry[:-6]
                if name in classes:
                    raise ValueError(f'Duplicate class {name}')
                classes.add(name)
                package = entry.rpartition('/')[0]
                if seen.setdefault(package,path) != path:
                    raise ValueError(f'Split Java package {package}')
                data = archive.read(entry)
                for prefix in forbidden:
                    if name.startswith(prefix) or prefix.encode() in data:
                        raise ValueError(f'{path.name}: {entry} depends on sibling implementation {prefix}')
        with ZipFile(path) as z:
            visit(z)
            if set(required)-classes:
                raise ValueError(f'Missing {set(required)-classes}')
            if path == core:
                root='META-INF/capsulearena/'
                index=json.loads(z.read(root+'builtin-packs-index.json'))
                for item in index['files']:
                    sha=hashlib.sha256(z.read(root+'builtin-packs/'+item['path'])).hexdigest()
                    if sha!=item['sha256']:
                        raise ValueError(item['path'])
                ids=sorted(json.loads(z.read(n))['numericId'] for n in z.namelist() if n.endswith('-media/unit.cunit.json'))
                if list(map(int,ids)) != [90001,90002,90003,90004]:
                    raise ValueError(ids)
            if path == ai:
                for key in ('easy','medium','hard'):
                    if json.loads(z.read('data/capsulearena_ai/pilots/'+key+'.json'))['data']['difficulty']!=key:
                        raise ValueError(key)
            if path == arena:
                ns='assets/capsulearena_matches/'
                theme=json.loads(z.read(ns+'arena/theme.json'))
                for component in theme['components'].values():
                    z.getinfo('assets/'+component['texture'].replace(':','/'))
        output[path.name]={'sha256':hashlib.sha256(path.read_bytes()).hexdigest(),'classes':len(classes)}
    print(json.dumps(output,indent=2))

if __name__=='__main__':
    if len(sys.argv)!=4:
        sys.exit('Usage: verify_split.py CORE.jar MATCHES.jar AI.jar')
    audit(*map(Path,sys.argv[1:]))
