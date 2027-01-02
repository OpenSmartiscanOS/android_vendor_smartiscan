#!/usr/bin/env python3
"""W1-3 只读核验：迁仓、权限、产品登记和冻结原生库；不操作设备。"""
import argparse
import collections
import hashlib
import json
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET
import zipfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--top', type=Path, default=Path('/SSD/smartiscan'))
parser.add_argument('--apk', type=Path)
args = parser.parse_args()
top = args.top
apps = ['Smartiscan'+s for s in 'Speech TextBoom KeyMapping Backup Write WhiteBoard NoDisturb FakeCall PowerSaving ScreenRecorder IdeaPills HearingAid Security Sidebar'.split()]
android = '{http://schemas.android.com/apk/res/android}'
forbidden = {'build','.gradle','target','artifacts','.runtime','compileStubs','.host-deps','.private-runtime-wiring'}
binary_suffixes = {'.smmodel','.onnx','.ort','.smtheme','.so','.apk','.jar','.aar','.class','.png','.jpg','.jpeg','.webp','.ttf','.otf','.wav','.ogg','.mp3','.mp4'}
def git(root, *commands):
    return subprocess.check_output(['git','-C',str(root),*commands],text=True).strip()

permission_owners = collections.defaultdict(list)
manifests = [top/'frameworks/smartiscan/platform/AndroidManifest.xml']
for app in apps:
    root = top/'packages/apps'/app
    tracked = [p for p in git(root,'ls-files','-z').split('\0') if p]
    assert tracked, ('empty index',app)
    for relative in tracked:
        if not relative: continue
        file = root/relative
        assert not forbidden.intersection(Path(relative).parts), file
        assert file.suffix.lower() not in binary_suffixes, file
        data = file.read_bytes()
        assert not data.startswith((b'\x7fELF',b'PK\x03\x04',b'\x89PNG')), file
        if b'\0' in data:
            assert app=='SmartiscanTextBoom' and relative=='assets/dict/smartiscan_zh.dict', file
            provenance=json.loads((root/'assets/dict/PROVENANCE.json').read_text())
            assert hashlib.sha256(data).hexdigest()==provenance['sha256']
    manifests.extend(root.rglob('AndroidManifest.xml'))
    print('CLEAN_GIT',app,'files='+str(len(tracked)))
for file in manifests:
    for node in ET.parse(file).getroot().findall('permission'):
        name=node.get(android+'name')
        if name.startswith('org.smartiscan.permission.'):
            permission_owners[name].append(file)
            assert node.get(android+'protectionLevel')=='signature|privileged', (file,name)
assert all(len(owners)==1 for owners in permission_owners.values()), permission_owners
speech_owned=[name for name,owners in permission_owners.items() if 'SmartiscanSpeech' in str(owners[0])]
assert set(speech_owned)=={'org.smartiscan.permission.'+s for s in ['USE_OFFLINE_SPEECH','USE_OFFLINE_OCR','MANAGE_OFFLINE_MODELS']}
boom=ET.parse(top/'packages/apps/SmartiscanTextBoom/AndroidManifest.xml').getroot().find('application')
for node in boom:
    if node.get(android+'name')=='.BoomActivity':
        assert node.get(android+'exported')=='true' and not node.get(android+'permission')
    elif node.get(android+'exported')=='true':
        assert node.get(android+'permission')=='org.smartiscan.permission.TEXT_BOOM', node.attrib
print('PERMISSION_UNIQUENESS_PASS',len(permission_owners),'speech_unique=3 textboom_boundary=preserved')

for app,dirs in {'SmartiscanKeyMapping':['daemon','sdk','contracts/aidl'], 'SmartiscanPowerSaving':['runtime','contract'], 'SmartiscanSecurity':['runtime','sdk'], 'SmartiscanIdeaPills':['sdk']}.items():
    for directory in dirs: assert not (top/'packages/apps'/app/directory).exists()
names=collections.defaultdict(list)
for root in [top/'frameworks/smartiscan']+[top/'packages/apps'/app for app in apps]:
    for bp in root.rglob('Android.bp'):
        if '.git' in bp.parts: continue
        for name in re.findall(r'\bname:\s*"([^"]+)"',bp.read_text()): names[name].append(bp)
assert all(len(paths)==1 for paths in names.values()), {k:v for k,v in names.items() if len(v)>1}
for module in ['smartiscan_keymappingd','smartiscan_powersaving_statusbar_aidl','smartiscan-security-core','smartiscan-fakecall-client']:
    assert len(names[module])==1,module
print('MODULE_UNIQUENESS_PASS')

manifest=ET.parse(top/'.repo/local_manifests/smartiscan.xml').getroot()
assert manifest.find('remote[@name="smartiscan"]').get('fetch')=='file:///VM/smartiscan-git'
mk=(top/'vendor/smartiscan/config/smartiscan.mk').read_text()
for app in apps:
    nodes=[node for node in manifest.findall('project') if node.get('path')=='packages/apps/'+app]
    assert len(nodes)==1 and nodes[0].get('name')=='android_packages_apps_'+app and nodes[0].get('remote')=='smartiscan' and nodes[0].get('revision')=='main',app
    assert 'SMARTISCAN_'+app.removeprefix('Smartiscan').upper()+' ?= 1' in mk,app
base=top/'vendor/smartiscan/overlay/frameworks/base/core/res/res/values/config.xml'
services=ET.parse(base).getroot().find('string-array[@name="config_deviceSpecificSystemServices"]')
assert [item.text for item in services]==['org.smartiscan.server.SmartiscanService']
for directory in ['overlay-speech','overlay-nodisturb','overlay-security']:
    assert 'PRODUCT_ENFORCE_RRO_EXCLUDED_OVERLAYS += vendor/smartiscan/'+directory in mk
print('PRODUCT_MANIFEST_PASS projects=14 switches=14 security_registration=unique static_overlays=excluded_from_RRO')

speech=top/'packages/apps/SmartiscanSpeech'
artifacts=json.loads((speech/'native/prebuilt-manifest.json').read_text())['artifacts']
assert len(artifacts)==8
for entry in artifacts:
    file=speech/entry['path'];data=file.read_bytes()
    assert len(data)==entry['bytes'] and hashlib.sha256(data).hexdigest()==entry['sha256'],file
    assert git(speech,'check-ignore',entry['path'])==entry['path']
print('FROZEN_PREBUILT_SHA256_PASS libraries=8 bytes='+str(sum(e['bytes'] for e in artifacts)))
if args.apk:
    with zipfile.ZipFile(args.apk) as apk:
        expected={e['path'].replace('prebuilt/','lib/',1):e for e in artifacts if '/x86_64/' in e['path']}
        assert {name for name in apk.namelist() if name.endswith('.so')}==set(expected)
        for name,entry in expected.items():
            data=apk.read(name)
            assert len(data)==entry['bytes'] and hashlib.sha256(data).hexdigest()==entry['sha256'],name
            print('APK_FROZEN_SHA256_PASS',name,entry['sha256'])
print('W1_3_AUDIT=PASS')
