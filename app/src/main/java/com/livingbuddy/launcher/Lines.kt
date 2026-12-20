package com.livingbuddy.launcher

/** Offline dialogue bank: kind -> language -> lines. The AI backend replaces/extends these when online. */
object Lines {
    private fun l(mr: List<String>, hi: List<String>, en: List<String>) = mapOf(Lang.MR to mr, Lang.HI to hi, Lang.EN to en)

    private val db: Map<String, Map<Lang, List<String>>> = mapOf(
        "idle" to l(
            listOf("काय बोअर होतंय रे!", "इथून बाहेर कसं पडू?", "मला भूक लागली आहे..."),
            listOf("बड़ा बोर हो रहा है!", "इस फ़ोन से बाहर कैसे निकलूँ?", "मुझे भूख लगी है..."),
            listOf("So bored in here!", "How do I get out of this phone?", "I'm hungry..."),
        ),
        "sleepy" to l(
            listOf("आऽऽ... झोप येतेय", "मला थोडी झोप हवी", "डोळे जड झालेत..."),
            listOf("आआ... नींद आ रही है", "थोड़ी देर सोना है", "आँखें भारी हो गई हैं..."),
            listOf("Yaaawn... so sleepy", "I need a nap", "My eyes are heavy..."),
        ),
        "happy" to l(
            listOf("आज मस्त मूड आहे!", "चला नाचूया!", "लई भारी वाटतंय!"),
            listOf("आज तो मूड मस्त है!", "चलो नाचते हैं!", "बहुत बढ़िया लग रहा है!"),
            listOf("I'm in a great mood!", "Let's dance!", "Feeling awesome!"),
        ),
        "angry" to l(
            listOf("मी रागावलोय, बोलू नकोस!", "हं! कोणी माझ्याशी बोलू नका!", "मला डिवचू नकोस!"),
            listOf("मैं गुस्से में हूँ, बात मत करो!", "हुँह! कोई मुझसे बात न करे!", "मुझे मत छेड़ो!"),
            listOf("I'm angry, don't talk to me!", "Hmph! Nobody talk to me!", "Don't poke me!"),
        ),
        "tapped" to l(
            listOf("अरे! काय झालं?", "हाय! गुदगुल्या होतात!", "बोला बोला, ऐकतोय!"),
            listOf("अरे! क्या हुआ?", "हाय! गुदगुदी होती है!", "बोलो बोलो, सुन रहा हूँ!"),
            listOf("Hey! What's up?", "Hehe, that tickles!", "Yes yes, I'm listening!"),
        ),
        "irritated" to l(
            listOf("किती वेळा टोचशील रे!", "बस्स झालं आता!", "अरे बाबा, थांब ना!"),
            listOf("कितनी बार छुओगे!", "बस करो अब!", "अरे बाबा, रुको तो!"),
            listOf("Stop poking me!", "Okay, that's enough!", "Seriously, stop!"),
        ),
        "wake" to l(
            listOf("उठ रे! सूर्य डोक्यावर आला!", "ए झोपाळू, उठ!", "चल उठ, खेळूया!"),
            listOf("उठ जा! सूरज सिर पर आ गया!", "ए सोते रहने वाले, उठ!", "चल उठ, खेलते हैं!"),
            listOf("Wake up, sleepyhead!", "Rise and shine!", "Get up, let's play!"),
        ),
        "woken" to l(
            listOf("अरे! माझी झोप का मोडलीस?", "अजून पाच मिनिटं ना...", "कोण आहे रे?"),
            listOf("अरे! मेरी नींद क्यों तोड़ी?", "बस पाँच मिनट और...", "कौन है?"),
            listOf("Hey! Why'd you wake me?", "Five more minutes...", "Who's there?"),
        ),
        "highfive" to l(
            listOf("हाय फाइव्ह!", "टाळी दे मित्रा!", "जबरदस्त!"),
            listOf("हाई फाइव!", "ताली दे यार!", "ज़बरदस्त!"),
            listOf("High five!", "Nice one, buddy!", "Yeah!"),
        ),
        "argue" to l(
            listOf("तू माझा दोस्त आहेस की दुश्मन?", "हे तर माझंच होतं!", "मी तुला सोडणार नाही!"),
            listOf("तू मेरा दोस्त है या दुश्मन?", "यह तो मेरा था!", "मैं तुझे छोड़ूँगा नहीं!"),
            listOf("Are you my friend or my enemy?", "That was mine!", "I won't forgive you!"),
        ),
        "push" to l(
            listOf("हे घे धक्का!", "हाहा! पडला!", "थोडं बाजूला हो!"),
            listOf("ले धक्का!", "हाहा! गिर गया!", "ज़रा साइड हो!"),
            listOf("Take that!", "Hehe, oops!", "Move over!"),
        ),
        "laughAt" to l(
            listOf("हाहा! पडला पडला!", "हाहाहा! काय फजिती!", "हसून पोट दुखलं!"),
            listOf("हाहा! गिर गया!", "हाहाहा! क्या हाल है!", "हँस हँस के पेट दुख गया!"),
            listOf("Hahaha! You fell!", "That was hilarious!", "My sides hurt!"),
        ),
        "gift" to l(
            listOf("हे घे, तुझ्यासाठी gift!", "मी तुझ्यासाठी काहीतरी आणलंय!", "आपण दोस्त ना!"),
            listOf("ये ले, तेरे लिए gift!", "मैं तेरे लिए कुछ लाया हूँ!", "हम दोस्त हैं ना!"),
            listOf("Here, a gift for you!", "I got you something!", "That's what friends are for!"),
        ),
        "steal" to l(
            listOf("ही गॅजेट आता माझी!", "पकडू शकशील तर पकड!", "हाहा, चोरलं!"),
            listOf("यह गैजेट अब मेरा!", "पकड़ सके तो पकड़!", "हाहा, चुरा लिया!"),
            listOf("This gadget is mine now!", "Catch me if you can!", "Hehe, stolen!"),
        ),
        "backpack" to l(
            listOf("बघू बघू, बॅगमध्ये काय आहे...", "हं... इथेच कुठेतरी होतं!", "थांब, एक भारी गोष्ट काढतो!"),
            listOf("देखूँ बैग में क्या है...", "हम्म... यहीं कहीं था!", "रुक, एक ज़बरदस्त चीज़ निकालता हूँ!"),
            listOf("Let me see what's in the bag...", "It was here somewhere!", "Wait, I've got something cool!"),
        ),
        "gadget" to l(
            listOf("वा! काय भारी गॅजेट!", "बघ आता गंमत!", "हे तर जबरदस्त आहे!"),
            listOf("वाह! क्या कमाल गैजेट!", "देख अब मज़ा!", "यह तो ज़बरदस्त है!"),
            listOf("Wow, what a gadget!", "Watch this!", "This is awesome!"),
        ),
        "fly" to l(
            listOf("उडतोय मी! वूहू!", "आकाश माझं!", "बघा बघा, मी उडतोय!"),
            listOf("मैं उड़ रहा हूँ! वूहू!", "आसमान मेरा!", "देखो देखो, मैं उड़ रहा हूँ!"),
            listOf("I'm flying! Woo-hoo!", "The sky is mine!", "Look, I'm flying!"),
        ),
        "boo" to l(
            listOf("भॉ! घाबरलास ना?", "हाहा! मी इथेच होतो!", "सरप्राइज!"),
            listOf("भूत! डर गया ना?", "हाहा! मैं यहीं था!", "सरप्राइज़!"),
            listOf("Boo! Scared you?", "I was here all along!", "Surprise!"),
        ),
        "frozen" to l(
            listOf("ब्रर्र! किती थंडी!", "मी बर्फ झालो!", "कोणी तरी गरम चहा द्या!"),
            listOf("ब्रर्र! कितनी ठंड!", "मैं बर्फ बन गया!", "कोई गरम चाय दो!"),
            listOf("Brrr! So cold!", "I'm an ice cube!", "Somebody bring hot tea!"),
        ),
        "shrink" to l(
            listOf("मी छोटा झालो!", "आता मी मुंगी!"),
            listOf("मैं छोटा हो गया!", "अब मैं चींटी हूँ!"),
            listOf("I'm tiny now!", "I'm an ant now!"),
        ),
        "hammer" to l(
            listOf("हा घे हातोडा!", "ठोक ठोक ठोक!"),
            listOf("ये ले हथौड़ा!", "ठोक ठोक ठोक!"),
            listOf("Hammer time!", "Smash!"),
        ),
        "bubbles" to l(
            listOf("बुडबुडे बुडबुडे!", "किती सुंदर बुडबुडे!"),
            listOf("बुलबुले ही बुलबुले!", "कितने सुंदर बुलबुले!"),
            listOf("Bubbles everywhere!", "So pretty!"),
        ),
        "arrive" to l(
            listOf("आलो! काय चाललंय?", "पोहोचलो!", "इथे आहे मी!"),
            listOf("आ गया! क्या चल रहा है?", "पहुँच गया!", "मैं यहाँ हूँ!"),
            listOf("I'm here! What's up?", "Arrived!", "Here I am!"),
        ),
        "jealous" to l(
            listOf("मला का नाही? मीपण आहे इथे!", "तू त्याच्याशीच बोलतोस?", "हं! मला आता राग आलाय!"),
            listOf("मुझसे क्यों नहीं? मैं भी यहाँ हूँ!", "तू उसी से बात करता है?", "हुँह! मुझे गुस्सा आ गया!"),
            listOf("What about me? I'm here too!", "You only talk to him?", "Hmph! I'm upset now!"),
        ),
        "invent" to l(
            listOf("मी एक नवीन शोध लावलाय!", "हे गॅजेट आधी कोणी बनवलं नाही!", "विज्ञान भारी असतं!"),
            listOf("मैंने नया आविष्कार किया है!", "यह गैजेट पहले किसी ने नहीं बनाया!", "विज्ञान कमाल है!"),
            listOf("I've invented something new!", "Nobody built this before!", "Science is awesome!"),
        ),
        "dance" to l(
            listOf("बघ माझा डान्स!", "चला नाचूया!", "हो! हो! हो!"),
            listOf("देख मेरा डांस!", "चलो नाचें!", "हो! हो! हो!"),
            listOf("Check out my moves!", "Let's dance!", "Woo-hoo!"),
        ),
        "selfie" to l(
            listOf("एक सेल्फी तर बनतेच!", "हसा! क्लिक!", "मी किती छान दिसतो!"),
            listOf("एक सेल्फी तो बनती है!", "स्माइल! क्लिक!", "मैं कितना अच्छा दिखता हूँ!"),
            listOf("Selfie time!", "Smile! Click!", "I look great!"),
        ),
        "fall" to l(
            listOf("आई ग!", "अरे! तोल गेला!", "मी फक्त जमीन check करत होतो!"),
            listOf("आउच!", "अरे! संतुलन बिगड़ गया!", "मैं बस ज़मीन चेक कर रहा था!"),
            listOf("Ouch!", "Whoa, lost my balance!", "I was just checking the floor!"),
        ),
        "cry" to l(
            listOf("बू हू हू... कोणी माझ्याशी खेळत नाही!", "मला रडू येतंय!"),
            listOf("बू हू हू... कोई मेरे साथ नहीं खेलता!", "मुझे रोना आ रहा है!"),
            listOf("Boo hoo... nobody plays with me!", "I'm gonna cry!"),
        ),
        "rocket_pick" to l(
            listOf("आज मजा येणार!", "रॉकेट तयार!", "आता बघ!"),
            listOf("आज मज़ा आएगा!", "रॉकेट तैयार!", "अब देख!"),
            listOf("This will be fun!", "Rocket ready!", "Watch this!"),
        ),
        "rocket_fire" to l(
            listOf("फायर!", "हे घे रॉकेट!", "उडव उडव!"),
            listOf("फायर!", "ये ले रॉकेट!", "उड़ा दे!"),
            listOf("Fire!", "Rocket incoming!", "Boom time!"),
        ),
        "rocket_dodge" to l(
            listOf("हा हा! चुकलं!", "इतक्या सहज नाही!", "अरे वा, वाचलो!"),
            listOf("हा हा! चूक गया!", "इतना आसान नहीं!", "अरे वाह, बच गया!"),
            listOf("Missed me!", "Not that easy!", "Phew, dodged it!"),
        ),
        "rocket_catch" to l(
            listOf("थांब! मी पकडतो!", "हे काय! मी झेलतो!", "हॅप! झेल्लं!"),
            listOf("रुक! मैं पकड़ता हूँ!", "ये क्या! मैं लपकता हूँ!", "हैप! पकड़ लिया!"),
            listOf("Wait! I'll catch it!", "I got this!", "Gotcha!... uh oh!"),
        ),
        "rocket_hit" to l(
            listOf("अरे बाबा! माझं काय चुकलं?", "माझे सगळे screws निघाले!", "अरे! पुन्हा मारलंस?"),
            listOf("अरे बाबा! मेरी क्या गलती थी?", "मेरे सारे screws निकल गए!", "अरे! फिर से मारा?"),
            listOf("Hey! What did I do?", "All my screws came loose!", "Again?!"),
        ),
        "revenge" to l(
            listOf("थांब! आता माझी पाळी!", "आता बघ तू!", "मी तुला सोडणार नाही!"),
            listOf("रुक! अब मेरी बारी!", "अब देख तू!", "मैं तुझे छोड़ूँगा नहीं!"),
            listOf("Wait! Now it's my turn!", "You're going down!", "Payback time!"),
        ),
        "overheat" to l(
            listOf("थांब, लाँचर गरम झाला!", "जरा थंड होऊ दे!"),
            listOf("रुक, लॉन्चर गरम हो गया!", "ज़रा ठंडा होने दे!"),
            listOf("Hold on, the launcher is hot!", "Let it cool down!"),
        ),
        "hide" to l(
            listOf("लपाछपी! मला शोधा!", "श्श्श... मी इथे नाहीये!", "मी आयकॉनच्या मागे आहे!"),
            listOf("छुपम छुपाई! मुझे ढूँढो!", "श्श्श... मैं यहाँ नहीं हूँ!", "मैं आइकन के पीछे हूँ!"),
            listOf("Hide and seek! Find me!", "Shhh... I'm not here!", "I'm behind the icon!"),
        ),
        "peek" to l(
            listOf("कुक्कू! सापडलो ना तुला!", "भॉ! इथे आहे मी!"),
            listOf("कुक्कू! मिल गया ना!", "भूत! यहाँ हूँ मैं!"),
            listOf("Peekaboo! You found me!", "Boo! I'm here!"),
        ),
        "push_icon" to l(
            listOf("हा आयकॉन हलतोय का बघूया!", "ढकल ढकल ढकल!", "सरक रे आयकॉन!"),
            listOf("देखूँ ये आइकन हिलता है क्या!", "धक्का धक्का धक्का!", "सरक रे आइकन!"),
            listOf("Let's see if this icon moves!", "Push push push!", "Scoot over, icon!"),
        ),
        "carry" to l(
            listOf("हा आयकॉन आता माझा!", "मी हे उचललं, पकडू शकतोस?", "जड आहे हे!"),
            listOf("यह आइकन अब मेरा!", "मैंने इसे उठा लिया, पकड़ सकता है?", "भारी है यह!"),
            listOf("This icon is mine now!", "I picked it up, catch me!", "It's heavy!"),
        ),
        "sit" to l(
            listOf("जरा बसतो इथे...", "आयकॉन म्हणजे मस्त खुर्ची!", "आहा, आराम!"),
            listOf("ज़रा यहाँ बैठता हूँ...", "आइकन तो बढ़िया कुर्सी है!", "आहा, आराम!"),
            listOf("Let me sit here a bit...", "An icon makes a great chair!", "Ahh, comfy!"),
        ),
        "finger" to l(
            listOf("ए, ते बोट कुठे चाललंय?", "थांब, मी तुझं बोट पकडतो!", "बोट इकडे आण ना!"),
            listOf("ए, वो उंगली कहाँ जा रही है?", "रुक, मैं तेरी उंगली पकड़ता हूँ!", "उंगली इधर ला ना!"),
            listOf("Hey, where is that finger going?", "Wait, I'll catch your finger!", "Bring that finger here!"),
        ),
        "finger_caught" to l(
            listOf("पकडलं! पकडलं!", "हाहा, तुझं बोट माझ्या हातात!", "सापडलं बोट!"),
            listOf("पकड़ लिया! पकड़ लिया!", "हाहा, तेरी उंगली मेरे हाथ में!", "मिल गई उंगली!"),
            listOf("Got it! Got it!", "Haha, your finger is mine!", "Caught your finger!"),
        ),
        "timetravel" to l(
            listOf("मी भविष्यातून आलोय!", "२०५० मध्ये सगळं उडतं!", "वेळेचा प्रवास भारी असतो!"),
            listOf("मैं भविष्य से आया हूँ!", "2050 में सब कुछ उड़ता है!", "टाइम ट्रैवल कमाल है!"),
            listOf("I came from the future!", "In 2050 everything flies!", "Time travel is awesome!"),
        ),
        "clone" to l(
            listOf("आता आम्ही तिघे!", "क्लोन तयार!", "एक से भले तीन!"),
            listOf("अब हम तीन!", "क्लोन तैयार!", "एक से भले तीन!"),
            listOf("Now there are three of me!", "Clones ready!", "The more the merrier!"),
        ),
        "holo" to l(
            listOf("हा माझा होलोग्राम!", "बघ माझी सावली-कॉपी!"),
            listOf("यह मेरा होलोग्राम!", "देख मेरी परछाईं-कॉपी!"),
            listOf("Meet my hologram!", "Look, a light copy of me!"),
        ),
        "magnet" to l(
            listOf("लोखंड माझ्याकडे ये!", "चुंबकाची ताकद!"),
            listOf("लोहा मेरे पास आ!", "चुंबक की ताकत!"),
            listOf("Metal, come to me!", "Magnet power!"),
        ),
        "draw" to l(
            listOf("बघ मी काय काढतोय!", "जादूची पेन्सिल!"),
            listOf("देख मैं क्या बना रहा हूँ!", "जादुई पेंसिल!"),
            listOf("Watch what I'm drawing!", "Magic pencil!"),
        ),
        "car" to l(
            listOf("माझी उडती गाडी! बसा!", "सीट बेल्ट लावा!"),
            listOf("मेरी उड़ने वाली गाड़ी! बैठो!", "सीट बेल्ट लगाओ!"),
            listOf("My flying car! Hop in!", "Fasten your seat belt!"),
        ),
    )

    fun get(kind: String, lang: Lang): String =
        (db[kind] ?: db.getValue("idle"))[lang]?.randomOrNull() ?: ""
}
