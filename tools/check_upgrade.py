"""Run only on a new, disposable CI emulator. Never uninstall an existing app."""
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = 'air.podium.studio'


def adb(*args):
    return subprocess.check_output(['adb','-e',*args],text=True,timeout=70).strip()


def wait_for(label, tap=False):
    for _ in range(12):
        try:
            adb('shell','uiautomator','dump','/sdcard/studio-check.xml')
            root=ET.fromstring(adb('exec-out','cat','/sdcard/studio-check.xml'))
        except (ET.ParseError, subprocess.CalledProcessError):
            time.sleep(1)
            continue
        for node in root.iter('node'):
            if node.get('text','').casefold()==label.casefold():
                if tap:
                    x,y,r,b=map(int,re.findall(r'\d+',node.get('bounds')))
                    adb('shell','input','tap',str((x+r)//2),str((y+b)//2))
                return
        time.sleep(1)
    print(adb('shell','dumpsys','activity','top')[:1500])
    print(adb('logcat','-b','crash','-d')[-2000:])
    raise RuntimeError('Missing UI element '+label)


def install(directory,flavor):
    apk,=Path(directory).glob('*-'+flavor+'-*.apk')
    print(adb('install','-r',str(apk)))
    adb('shell','am','start','-W','-n',PACKAGE+'/.StudioActivity')
    wait_for('Projects')


if __name__=='__main__':
    is_emulator = any(adb('shell','getprop',key)=='1' for key in ('ro.kernel.qemu','ro.boot.qemu'))
    if not is_emulator or adb('shell','pm','list','packages',PACKAGE):
        raise RuntimeError('Expected an empty emulator')
    install('first','standalone')
    wait_for('New project',True)
    wait_for('Save',True)
    wait_for('Export WAV')
    adb('shell','am','force-stop',PACKAGE)
    install('second','podiumAir')
    wait_for('Untitled',True)
    wait_for('Export WAV')
    adb('shell','am','force-stop',PACKAGE)
    install('third','standalone')
    wait_for('Untitled',True)
    wait_for('Export WAV')
    print('Existing project reopened after both signed cross-flavor upgrades')
