import glob, os, re, shutil

man = 'android/app/src/main/AndroidManifest.xml'
s = open(man, encoding='utf-8').read()

perms = ['ACCESS_FINE_LOCATION', 'ACCESS_COARSE_LOCATION', 'POST_NOTIFICATIONS',
         'SCHEDULE_EXACT_ALARM', 'USE_EXACT_ALARM', 'VIBRATE', 'WAKE_LOCK', 'RECEIVE_BOOT_COMPLETED']
add = ''.join('    <uses-permission android:name="android.permission.%s" />\n' % p
              for p in perms if 'android.permission.' + p + '"' not in s)
s = s.replace('<application', add + '    <application', 1)

receiver = '''        <receiver android:name=".LionWidget" android:exported="true">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/lion_widget_info" />
        </receiver>
'''
s = s.replace('</application>', receiver + '    </application>', 1)
open(man, 'w', encoding='utf-8').write(s)

main = glob.glob('android/app/src/main/java/**/MainActivity.java', recursive=True)[0]
pkg = re.search(r'^package\s+([\w.]+);', open(main, encoding='utf-8').read(), re.M).group(1)
w = open('LionWidget.java', encoding='ascii').read().replace('package com.lion.clock;', 'package %s;' % pkg, 1)
open(os.path.join(os.path.dirname(main), 'LionWidget.java'), 'w', encoding='ascii').write(w)

res = 'android/app/src/main/res/'
for f, d in [('widget_lion.xml', 'layout'), ('widget_bg.xml', 'drawable'), ('lion_widget_info.xml', 'xml')]:
    os.makedirs(res + d, exist_ok=True)
    shutil.copy(f, res + d + '/' + f)
print('native files added, package =', pkg)
