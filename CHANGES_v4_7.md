# VM Doc Scanner v4.7 — auto capture / auto crop का नया detector

## क्या बदला
1. नई फाइल `processing/DocumentDetector.kt`:
   - कई अलग तरीकों से candidate outlines बनते हैं (Canny edges को loops में बंद करके, bright/low-saturation region,
     उसका उल्टा, local adaptive threshold) और पुराने Otsu+Hough detector का नतीजा भी candidate बन सकता है।
   - हर candidate को एक ही judge `score()` परखता है: चारों sides पर असली edge, अंदर का हिस्सा आसपास से ज़्यादा
     चमकीला और कम रंगीन (कागज़ जैसा; गहरा keyboard/laptop/screen कागज़ नहीं), सही angles/अनुपात, सही size।
   - सबसे ऊँचे score वाला जीतता है। Polish सिर्फ कोनों को ज़्यादा से ज़्यादा 5 px खिसकाता है और लौटाया गया
     score polish से पहले का होता है, यानी polish कमज़ोर candidate को पास नहीं करा सकता।
2. `CameraPreview.kt`: live analyzer अब `DocumentDetector.detect` चलाता है।
   - outline तब दिखता है जब score >= 0.55; auto-capture के लिए score >= 0.70 लगातार चाहिए।
   - tolerant counter: एक कमज़ोर frame streak को 2 घटाता है, शून्य नहीं करता।
   - steadiness अब smoothed quad से मापी जाती है (threshold 0.03), raw jitter से नहीं।
   - capture के लिए streak 6 frames (~0.85 सेकंड)।
3. `ScannerViewModel.pickBestCorners`: फोटो पर सारे candidates (OpenCV, पुराना detector, live hint) एक ही score से
   परखे जाते हैं; सबसे अच्छा >= 0.5 हो तभी auto crop, वरना "किनारे नहीं मिले" का निशान (पूरी फोटो रखी जाती है)।

## जाँच (सिर्फ नकली/synthetic scenes पर, असली फोटो पर नहीं)
72 कागज़ वाले + 60 बिना-कागज़ वाले scenes (गहरी लकड़ी, हल्की/सफ़ेद table, tile, बिखरी चीज़ें, keyboard वाली desk, दीवार)।
- v4.6 वाला OpenCV+confidence हिस्सा: 11/72 सही पकड़े, 6 गलत स्वीकार, बिना-कागज़ में 15/60 पर गलत "document" कहा।
- v4.7: 54/72 सही पकड़े (score >= 0.65), 2 गलत स्वीकार, बिना-कागज़ में 0/60 गलत।
  (score >= 0.70 पर: 53 सही, 1 गलत, 0 गलत-स्वीकार)। सही पकड़ में कोनों की गलती median ~1.3% (frame diagonal का)।
नोट: v4.6 का Otsu+Hough हिस्सा इस टेस्ट में port नहीं किया गया था। असली फोन पर नतीजे अलग हो सकते हैं।

## ज़रूर करें
- app चलाकर Settings/debug से debug overlay खोलें और `conf` देखें; threshold (0.55/0.70/6 frames) असली कागज़ों पर tune करें।
- इस कोड को compile नहीं किया गया है (यहाँ Kotlin compiler नहीं था); build में कोई error आए तो भेज दें।

## v4.8 — live camera का रंग / "ghabraya hua" preview / photo की quality
कारण और सुधार:
1. Glare-balance loop बहुत जल्दी-जल्दी exposure बदलता था (2% सफ़ेद पर, -2 EV तक, हर 0.45 सेकंड)। सफ़ेद कागज़ पर यह
   हमेशा लग जाता था, इसलिए तस्वीर कभी गहरी कभी हल्की होती थी और फोटो भी कम exposure में खिंचती थी।
   अब: सिर्फ बहुत चमकीले पेज पर (10%), अधिकतम -1 EV, ~1 सेकंड के सबूत के बाद, और धीमे कदम।
2. Auto-focus के साथ exposure (AE) और white balance (AWB) भी कागज़ के बीचोंबीच नापे जाते थे; सफ़ेद कागज़ पर नापने से
   कैमरा तस्वीर गहरी कर देता है। अब तीनों जगह सिर्फ focus (FLAG_AF) नापा जाता है।
3. Camera bind होते समय exposure compensation 0 पर reset।
4. Outline की रंगीन परत (alpha 0.18) कागज़ का रंग बदलकर दिखाती थी, और लाल/हरा रंग हर frame बदलता था।
   अब परत बहुत हल्की (0.05) और रंग tolerant streak से तय होता है।
सुझाव: Batch में नए पेज का default filter MAGIC_COLOR है, जो रंग बदलता है। असली रंग देखने के लिए filter "Original" चुनकर तुलना करें।
