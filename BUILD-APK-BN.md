# Replify অ্যাপ: GitHub দিয়ে APK বানানো ও ফোনে বসানো

**এই zip-এ অ্যাপের সব ধাপ (১৪ পর্যন্ত) আর 0.15-এর আপডেট আছে।** আগের অ্যাপ zip-গুলো আর লাগবে না।
আগে সার্ভার বসান (সার্ভারের zip-এর SETUP-BN.md), তারপর এই গাইড ধরে এগোন।

> **নিরাপত্তা:** signing key, password বা API key কোনো চ্যাটে দেবেন না।

---

## ক. অ্যাপের জন্য আলাদা GitHub repository

সার্ভারের repository-তে অ্যাপ রাখবেন না, আলাদা একটা বানান।

1. GitHub → **New repository**
2. নাম: `replify-android`, **Private** বাছুন → **Create repository**
3. **uploading an existing file** লিংকে চাপুন (বা **Add file → Upload files**)
4. zip খুলে `replify-android` ফোল্ডারের **ভেতরের সব কিছু** টেনে ছাড়ুন:
   `.github`, `app`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `.gitignore`, `BUILD-APK-BN.md`, `PLAY-STORE-BN.md`
   (৭০টা ফাইল, তাই একবারেই তোলা যায়। GitHub Desktop দিয়েও তোলা যায়।)
5. **Commit changes**

**দেখে নিন:** repository-র প্রথম পাতায় `.github` ফোল্ডার আছে কি না।
না থাকলে (কিছু কম্পিউটার লুকানো ফোল্ডার তোলে না):
**Add file → Create new file** → নামের ঘরে লিখুন `.github/workflows/build-apk.yml` →
zip-এর ওই ফাইলের লেখা কপি করে পেস্ট → **Commit**।
একইভাবে `.github/workflows/create-signing-key.yml`।

> প্রথম Commit-এর পর "2 - Build APK" নিজে চালু হয়ে **লাল (ব্যর্থ)** হবে, কারণ এখনো key বসানো হয়নি। এটা স্বাভাবিক।

---

## খ. Signing key বানানো (জীবনে একবারই)

প্রতিটি APK একই key দিয়ে সই করা থাকতে হয়, তবেই ফোন নতুন version-কে আপডেট হিসেবে নেয়।

1. repository → **Actions** ট্যাব (জিজ্ঞেস করলে **I understand… enable** চাপুন)
2. বাম দিকে **"1 - Create signing key (run only once)"** → ডানে **Run workflow** → **Run workflow**
3. ১ মিনিট পর run-টা সবুজ হলে খুলুন → নিচে **Artifacts** → **replify-signing-key-KEEP-SAFE** ডাউনলোড করুন
4. zip খুলুন। ভেতরে ৪টা `.txt` ফাইল আর `replify-release.jks` আছে।
5. **পুরো ফোল্ডারটা নিরাপদ জায়গায় রাখুন** (Google Drive-এর private ফোল্ডার বা password manager)।
   এটা হারালে পরে অ্যাপ আপডেট করা যাবে না। uninstall করে নতুন করে বসাতে হবে, আর ফোনের ডেটা মুছে যাবে।

## গ. Key-টা GitHub-কে দেওয়া (Secrets)

repository → **Settings → Secrets and variables → Actions → New repository secret**

৪ বার করুন। **Name** = ফাইলের নাম (`.txt` বাদে), **Secret** = ফাইলের ভেতরের পুরো লেখা:

| Name | কোন ফাইল থেকে |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | SIGNING_KEYSTORE_BASE64.txt (অনেক লম্বা লেখা, পুরোটা কপি করুন) |
| `SIGNING_STORE_PASSWORD` | SIGNING_STORE_PASSWORD.txt |
| `SIGNING_KEY_ALIAS` | SIGNING_KEY_ALIAS.txt |
| `SIGNING_KEY_PASSWORD` | SIGNING_KEY_PASSWORD.txt |

---

## ঘ. APK বানানো

1. **Actions → "2 - Build APK" → Run workflow → Run workflow**
2. প্রথমবার ৮-১৫ মিনিট লাগে, পরে আরও কম।
3. সবুজ হলে run খুলুন → **Artifacts** → **Replify-0.15.X** ডাউনলোড করুন → zip খুললে ভেতরে `Replify-0.15.X.apk`

এরপর থেকে GitHub-এ নতুন ফাইল তুললেই APK নিজে বানানো হবে, আর প্রতিবার version নম্বর বাড়বে।

**লাল (ব্যর্থ) হলে:** run খুলুন → লাল চিহ্নের ধাপে চাপুন → শেষের ৩০-৪০ লাইন কপি করে আমাকে দিন। আমি ঠিক করে দেব।
(এই কোড এখানে বানিয়ে পরীক্ষা করা যায়নি, তাই প্রথম build-এ ছোট ভুল আসতে পারে।)

---

## ঙ. ফোনে বসানো (realme 14T Pro 5G)

1. APK ফাইলটা ফোনে আনুন (Google Drive, USB বা নিজেকে Telegram/Email করে)।
2. ফোনের **Files** অ্যাপে APK-তে চাপুন।
3. "Install unknown apps" জিজ্ঞেস করলে → যে অ্যাপ দিয়ে খুলছেন (Files বা Chrome) → **Allow from this source** চালু → ফিরে আসুন।
4. **Install**। Play Protect সতর্ক করলে → **More details → Install anyway**।
5. realme যদি "Security check" দেখায়, তাহলে **Install** বা **Continue** চাপুন।

পরের version-গুলো একইভাবে বসালে আগেরটা আপডেট হবে, ডেটা থাকবে।

---

## চ. প্রথম ব্যবহার

1. অ্যাপ খুলে Admin-এ বানানো ইমেইল আর password দিয়ে **Sign in**।
2. **☰ → Inbox → +** দিয়ে একজন ক্লায়েন্ট যোগ করুন। WhatsApp নম্বর দিন দেশের কোডসহ (যেমন `+8801…`)।
3. **পুরনো চ্যাট আনা (Import):**
   - WhatsApp-এ সেই চ্যাট খুলুন → **⋮ → More → Export chat → Without media**
   - **Files / Save to device** বাছুন (বা Google Drive)
   - Replify → **Today → Import chat** → ক্লায়েন্ট বাছুন → **Choose the exported file**
   - **Split into messages** → "Which name is you?"-তে নিজের নাম বাছুন → **Save messages**
4. **কপি করে আনা:** WhatsApp-এ মেসেজগুলো চেপে ধরে সিলেক্ট করুন → কপি → Replify → **Paste from copy**
   - ClickUp, Email বা অন্য যেকোনো জায়গা থেকেও একইভাবে আনা যায়
   - অন্য অ্যাপ থেকে লেখা **Share → Replify** করলেও Paste পাতা খুলবে
5. **AI রিপ্লাই:** ক্লায়েন্ট খুলুন → **AI reply to the newest message**
   - AI বাংলায় মানে বোঝাবে, দরকার হলে প্রশ্ন করবে
   - নিজের ভাষায় উত্তর লিখুন, Mood বাছুন → **Write 3 replies**
   - **Put in WhatsApp** চাপলে WhatsApp-এ ওই ক্লায়েন্টের চ্যাট খুলবে, লেখা বসানো থাকবে। Send আপনি চাপবেন।
   - ফিরে এসে **I sent this — save it** চাপলে আপনার রিপ্লাইও সেভ হবে, আর Today থেকে সে সরে যাবে।
   - কোনো মেসেজে চাপ দিলে **AI reply to this** বা **Move to Trash**।
6. **☰ → AI providers & keys:** নিজের AI key এখান থেকেও যোগ করা যায় (Admin থেকে যোগ করে থাকলে লাগবে না)।
7. **☰ → Settings:** কখন প্রশ্ন করবে, কোন ভাষায় বোঝাবে আর লিখবে, ডিফল্ট Mood।


---

## ছ. নিজে নিজে সংগ্রহ আর ভাসমান icon (ধাপ ৫)

এটা চালু হলে আর Paste বা Import করতে হবে না। যাদের "Capture" চালু, তাদের WhatsApp মেসেজ নিজে নিজে Replify-তে চলে আসবে।

### কীভাবে কাজ করে
- **Notification থেকে:** ক্লায়েন্টের মেসেজ এলে WhatsApp-এর notification থেকে পড়ে নেয়।
- **চ্যাট খুললে:** চ্যাট খুললে স্ক্রিনে যা দেখা যায় তা পড়ে। এভাবে আপনার নিজের পাঠানো মেসেজ আর notification-এ কাটা পড়া ("…") মেসেজের বাকি অংশ আসে।
  কাটা মেসেজ আলাদা করে দুবার সেভ হয় না, আগেরটাই পূর্ণ হয়ে যায়।
- **শুধু বাছাই করা মানুষ:** শুধু যাদের "Capture this client's messages" চালু (নতুন ক্লায়েন্টে চালু থাকে)। বাকি কারো মেসেজ ফোন থেকে বেরও হয় না।
  মেলানো হয় ফোনে সেভ করা নাম দিয়ে, অথবা ক্লায়েন্টে দেওয়া WhatsApp নম্বর দিয়ে। নম্বর দেওয়া থাকলে নাম একটু আলাদা হলেও মিলবে।
- **গ্রুপ চ্যাট** এখনো ধরা হয় না।
- **ইন্টারনেট না থাকলে** ফোনে জমা থাকে, নেট এলে নিজে পাঠায়।
- **ভাসমান "R" icon:** ক্লায়েন্টের চ্যাট খুললে ডান পাশে দেখা যাবে।
  - চাপলে ওই ক্লায়েন্টের AI reply খুলবে।
  - টেনে সরানো যায়।
  - স্ক্রিনের একদম নিচে টেনে ছেড়ে দিলে ওই চ্যাটে লুকিয়ে যাবে।
- Replify WhatsApp-এ কখনো কিছু লেখে, চাপে বা পাঠায় না। অন্য কোনো অ্যাপও পড়ে না।

### একবারের সেটআপ (realme 14T Pro 5G)
Replify → **☰ → Screen icon & capture**। এই পাতায় প্রতিটি অনুমতির পাশে On/Off দেখাবে, আর চাপলে সরাসরি সেই সেটিং খুলবে।

1. **Restricted settings খোলা (প্রথমে এটা):** ফোনের Settings → Apps → App management → Replify → উপরে ডানে **⋮** → **Allow restricted settings**
   (Play Store ছাড়া বসানো অ্যাপে Android ১৫ এটা চায়। না করলে পরের সুইচগুলো ধূসর থাকবে।)
2. **Read WhatsApp notifications** চাপুন → তালিকায় Replify চালু → Allow
3. **Read the open chat + floating icon** চাপুন → Installed apps (বা Downloaded apps) → Replify → On → Allow
4. **Battery** চাপুন → Replify → কোনো বাধা নেই (Don't optimise / Allow)।
   App info → Battery usage → **Allow background activity** চালু।
5. App info → **Auto launch** চালু
6. Recent apps খুলে Replify-র কার্ডে **Lock** দিন, যাতে realme বন্ধ না করে দেয়।
7. (ঐচ্ছিক) Quick Settings টেনে নামিয়ে ✎ চাপুন → **Replify** টাইল যোগ করুন। এক চাপে সংগ্রহ বন্ধ বা চালু হবে।

### পরীক্ষা
1. একজন ক্লায়েন্টে তার WhatsApp নম্বর দিন, "Capture" চালু রাখুন।
2. তাকে দিয়ে (বা অন্য ফোন থেকে) একটা মেসেজ পাঠান। কয়েক সেকেন্ডের মধ্যে Replify-র Today-তে "Needs reply"-তে আসবে।
3. WhatsApp-এ তার চ্যাট খুলুন → "R" icon দেখা যাবে → চাপুন → AI reply।
4. "Put in WhatsApp" দিয়ে পাঠানোর পর চ্যাটটা আবার খুললে আপনার পাঠানো মেসেজও নিজে নিজে সেভ হবে।

### কিছু কাজ না করলে
- **Screen icon & capture** পাতায় দেখুন কোন অনুমতি Off, আর "Last problem" কী লেখা।
- **"Clients being captured"**-এ ক্লায়েন্টের নাম আছে কি না দেখুন। না থাকলে **Refresh** চাপুন।
- ক্লায়েন্টের নাম ফোনে যেমন সেভ করা, Replify-তেও হুবহু তেমন রাখুন, অথবা WhatsApp নম্বর দিন।
- WhatsApp আপডেটের পর স্ক্রিন পড়া বন্ধ হলে ফোন নিজে Admin-এ রিপোর্ট পাঠায়: Admin → **Capture** → "Problems phones reported"।
  তখন নতুন label Admin থেকেই বদলানো যায়, অ্যাপ নতুন করে বানাতে হয় না। কী বদলাতে হবে, আমাকে জানালে বলে দেব।
- realme কিছুক্ষণ পর বন্ধ করে দিলে ৪-৬ নম্বর ধাপ আবার দেখুন।


---

## জ. বিশ্লেষণ, কাজ আর রিপোর্ট (ধাপ ৬)

নতুন অ্যাপ বসানোর নিয়ম আগের মতোই: zip-এর সব কিছু `replify-android` repository-তে upload → Actions → **Build APK** → নতুন APK বসান।
ফোনের পুরনো অ্যাপের উপরেই বসবে, সব ডেটা থাকবে। Settings → Version-এ `0.6.x` দেখা গেলে ঠিক আছে।

মেনুতে (☰) এখন যা কাজ করে:
- **Tasks:** আপনি কী কথা দিয়েছেন (I promised), ক্লায়েন্ট কী চেয়েছে (They asked), আর নিজের কাজ (To do)।
  টিক দিলে শেষ। **+** দিয়ে নিজে কাজ যোগ করা যায়।
- **Search:** সব ক্লায়েন্টের মেসেজে যেকোনো শব্দ খোঁজা।
- **Client analysis:** একজন ক্লায়েন্ট বাছুন → **Analyze this client**। AI চ্যাট পড়ে সারাংশ, মেজাজ, বিষয় (topics),
  খেয়াল না করা জিনিস আর কাজের তালিকা দেয়। আবার চালালে একই কাজ দুবার যোগ হয় না, আর শেষ হওয়া কাজ নিজে টিক দেয়।
  ক্লায়েন্টের চ্যাটের উপরের **ⓘ** বোতাম দিয়েও এখানে আসা যায়।
- **Insights & reports:** ধরন বাছুন (Daily summary, Who is waiting for me, Promises check, Client mood) আর কতদিনের →
  **Make report**। "Daily report" চালু করলে প্রতিদিন নিজে বানাবে।
- **Assistant:** ক্লায়েন্টদের নিয়ে প্রশ্ন করুন, যেমন "কে আমার উত্তরের অপেক্ষায়?"। উত্তরে চাপ দিলে কপি হয়।
- **Today:** আজকের বা দেরি হয়ে যাওয়া কাজ "Due today"-তে দেখায়।
- **Settings:** "Analyze clients every morning" আর "My time zone"।

এগুলো সব আপনার নিজের AI key দিয়ে চলে। AI কিছুই পাঠায় না।


---

## ঝ. ছবি, ভয়েস আর ফাইল (ধাপ ৭)

নতুন APK বসানোর নিয়ম আগের মতোই। Settings → Version-এ `0.7.x` দেখা গেলে ঠিক আছে।

**WhatsApp থেকে ফাইল আনা (মূল উপায়):**
1. WhatsApp-এ ক্লায়েন্টের ছবি, ভয়েস মেসেজ বা ডকুমেন্টে লম্বা চাপ দিন। তারপর **Share** (↗) চাপুন → **Replify** বাছুন।
2. ক্লায়েন্ট বাছুন → কে পাঠিয়েছে বাছুন ("Rahim sent it" / "I sent it") → **Save**।
3. চ্যাটে আগে থেকে "📷 Photo" বা "🎤 Voice message" লেখা মেসেজ থাকলে ফাইলটা তার সাথেই জুড়ে যায়। নতুন মেসেজ হয় না।
4. একসাথে ১০টা পর্যন্ত ফাইল শেয়ার করা যায়।

**অ্যাপ থেকে:** ক্লায়েন্টের চ্যাট খুলুন → নিচের **Attach** চাপুন → ফোন থেকে ফাইল বাছুন।

**মেনু (☰) → Files:** সব ফাইল এক জায়গায় দেখা যায়। ধরন অনুযায়ী (Photos, Voice, Video, Documents) আর লেখা দিয়ে খোঁজা যায়।
একটা ফাইলে চাপ দিলে দেখা যায়:
- ছবি (বড় করে)
- AI কী পড়েছে
- **Open:** ফোনের অন্য অ্যাপে খোলে
- **Read again:** যেমন OpenAI key যোগ করার পর ভয়েস আবার পড়াতে
- **Delete:** ফাইল Trash-এ যায়

চ্যাটের মেসেজের নিচে ফাইলের নাম দেখা যায়, চাপলে ফাইল খোলে।

> WhatsApp নিজে থেকে Replify-কে ফাইল দেয় না। তাই ফাইলের জন্য একবার **Share** করতেই হয়।
> লেখা মেসেজ আগের মতোই নিজে নিজে সংগ্রহ হয়।


---

## ঞ. API key আর Webhook (ধাপ ৮)

নতুন APK বসান। Settings → Version-এ `0.8.x` দেখা গেলে ঠিক আছে।

- ☰ → **API keys**: অন্য প্রোগ্রামের জন্য key বানান। key একবারই দেখানো হয়, তাই সাথে সাথে Copy করে রাখুন।
- ☰ → **Webhooks**: Replify কোথায় খবর পাঠাবে সেটা দিন। চাপ দিলে দেখা যায় শেষ কয়েকটা পাঠানো ঠিক গেছে কি না। **Test** দিয়ে পরীক্ষা করা যায়।

কীভাবে ব্যবহার করবেন, উদাহরণসহ বিস্তারিত আছে server zip-এর **API-BN.md** ফাইলে।


---

## ট. অ্যাপের ভেতর থেকে আপডেট (ধাপ ১০)

এই version (`0.10.x`) একবার নিজে হাতে বসাতে হবে। এরপর আর APK নামিয়ে হাতে বসাতে হবে না:
- Admin-এ নতুন APK upload করলে ফোনে নীল বাক্স আসবে, **"New version … - Tap to update"**।
- **Update** চাপুন → প্রথমবার "এই উৎস থেকে install করতে দিন" চালু করুন → ফিরে এসে আবার **Update** → Android-এর **Install** চাপুন।
- Settings-এ **App version** আর **Check for updates** আছে।

কীভাবে Admin-এ APK তুলবেন, তা server-এর SETUP-BN.md-এর "অ্যাপ আপডেট পাঠানো" অংশে আছে।


---

## ঠ. কপি করা মেসেজ পাঠানো (ধাপ ১১)

WhatsApp-এর মেসেজ আগের মতোই নিজে নিজে আসে। অন্য জায়গার মেসেজ (Messenger, Gmail, Upwork, Fiverr, LinkedIn, SMS…) হাতে দিতে হয়, আর এখন সেটা অনেক সহজ:

1. ওই অ্যাপে ক্লায়েন্টের মেসেজে লম্বা চাপ দিয়ে **Copy** করুন।
2. স্ক্রিনের ভাসমান **R** icon চাপুন → **Paste a copied message**।
3. মেসেজটা নিজেই বসে যাবে। চ্যানেলটাও অ্যাপ দেখে আন্দাজে বাছাই থাকবে (যেমন Gmail থেকে খুললে Email)। দরকার হলে বদলান।
4. ক্লায়েন্ট বাছুন। শেষবার যাঁকে বেছেছিলেন, তিনিই আগে থেকে বাছাই থাকেন।
5. **Save** চাপলে সেভ হয়ে আপনি আগের অ্যাপে ফিরে যাবেন। **Save & AI reply** চাপলে সাথে সাথে AI-এর ৩টা রিপ্লাই আসবে।

**icon-এর মেনু:**
- ক্লায়েন্টের WhatsApp চ্যাটে: **AI reply** আর **Paste a copied message**
- অন্য অ্যাপে: **Paste a copied message** আর **Open Replify**

**অন্য অ্যাপে icon চাই না?** Replify → Screen icon & capture → **"Icon in other apps too"** বন্ধ করুন।
কোনো একটা অ্যাপে icon লুকাতে চাইলে icon টেনে স্ক্রিনের একদম নিচে ছেড়ে দিন।
Home screen-এ icon দেখায় না।

> অন্য অ্যাপে Replify শুধু দেখে কোন অ্যাপ খোলা আছে, যাতে সেখানে icon দেখাতে পারে। ওই অ্যাপের লেখা কখনো পড়ে না।
> কপি করা লেখা পড়া হয় শুধু যখন আপনি নিজে "Paste a copied message" খোলেন। Android তখন "Replify pasted from your clipboard" লেখা দেখাতে পারে, এটা স্বাভাবিক।

---

## ড. তিনটা version আর Google Play (ধাপ ১২)

- **2 - Build APK** এখন **direct** version বানায়। এটাই ওয়েবসাইট বা Admin থেকে দেওয়ার APK, আগের মতোই নিজে নিজে আপডেট হয়। ফাইলের নাম আগের মতোই থাকে: `Replify-0.12.N.apk`।
- নতুন **3 - Build for Google Play (AAB)** Play Store-এর জন্য `.aab` ফাইল বানায়।
- অ্যাপ এখন Android 16 (API 36) লক্ষ্য করে, আর build tool AGP 8.9.1-এ উঠেছে। এই ধাপের প্রথম build লাল হলে শেষের ৩০-৪০ লাইন পাঠান।
- notification বা Accessibility অনুমতি চাওয়ার আগে এখন একটা ব্যাখ্যার পাতা আসে, **Agree** চাপলে তবেই সেটিং খোলে।
- অ্যাপ আইকনে লম্বা চাপ দিলে **"Paste a copied message"** পাওয়া যায়।

Play Store-এ দেওয়ার পুরো গাইড আছে **PLAY-STORE-BN.md** ফাইলে।

---

## ঢ. WhatsApp group (ধাপ ১৪)

1. অ্যাপে **New client** বানান (বা পুরনো একটা খুলে **Edit** করুন)। নাম দিন group-এর **হুবহু নাম**, WhatsApp-এ যেমন দেখায়।
2. **"This is a WhatsApp group"** চালু করুন। **"Capture this client's messages"**-ও চালু রাখুন।
3. এখন ওই group-এর মেসেজ notification থেকে, আর group চ্যাট খুললে স্ক্রিন থেকেও, নিজে নিজে সেভ হবে। প্রতিটা মেসেজের উপরে বেগুনি রঙে লেখা থাকবে কে লিখেছে।
4. **AI reply** চাপলে AI জানে এটা group। কে কী বলেছে বুঝে পুরো group-এর জন্য উত্তর লেখে।

**কিছু জিনিস জেনে রাখুন:**
- **নাম মিলতে হবে:** group-এর নাম বদলালে Replify-তেও নামটা বদলে দিন, না হলে মেসেজ আসবে না।
- **ব্যক্তি আর group আলাদা থাকে:** একই নামের কোনো ব্যক্তি আর group থাকলেও তাদের মেসেজ মিশে যায় না।
- **স্ক্রিন থেকে লেখকের নাম:** WhatsApp একজনের পরপর কয়েকটা মেসেজের শুধু প্রথমটার উপরে নাম দেখায়। তাই স্ক্রিন থেকে পড়ার সময় পরের মেসেজগুলোতেও আগের নামটাই ধরে নেওয়া হয়। notification থেকে নাম সবসময় ঠিক আসে।
- **নাম না এলে:** WhatsApp আপডেটের পর লেখকের নাম আসা বন্ধ হলে Admin → Capture-এ `sender_name_ids` বদলাতে হতে পারে। আমাকে জানালে বলে দেব।
- **হাতে মেসেজ দিলে:** "Paste a copied message"-এ group বাছলে "Who wrote it in the group?" ঘর আসে।
