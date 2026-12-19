ULTRON AI v1.03 (Android) - Made by ABID

APK बनाने के 2 तरीके:
A) GitHub (सबसे आसान, फोन से भी):
   1. github.com पर नया PRIVATE repo बनाओ, इस ZIP की सारी files upload करो (.github folder समेत)
   2. Actions tab > "Build APK" > Run workflow
   3. Run खत्म होने पर नीचे Artifacts से UltronAI-apk डाउनलोड करो, unzip करो, app-debug.apk install करो
B) Android Studio: Folder खोलो > Build > Build APK(s)

UPDATE: हर बार इसी folder से नई APK बनाओ (app/ultron.jks वही रहे) और app/build.gradle में versionCode बढ़ाओ।
फोन में सीधे ऊपर से install होगी, uninstall नहीं करना पड़ेगा।
(अगर v1.01 install है तो एक बार uninstall करो, उसकी key अलग थी।)

Hey Ultron: Home पर "Hey Ultron" बटन ON करो। Permissions allow करो (Mic, Contacts, Phone, SMS, Notifications)।
Settings में नाम और भाषा (हिन्दी / English / मराठी) चुनो।
Screen-off में ऐप खोलने के लिए Settings की "Display over other apps" permission दो और Battery को Unrestricted रखो।

Helmet बदलना: अपनी इमेज app/src/main/assets/helmet.png नाम से रख दो (transparent PNG, square बेहतर)।
PC: pc/ultron_pc.py चलाओ (python ultron_pc.py) और address ऐप में डालो।
