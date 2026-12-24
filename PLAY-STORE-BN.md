# Google Play-তে Replify (ধাপ ১২)

এখন একই কোড থেকে তিনটা version বানানো যায়:

| Version | কোথা থেকে বসে | স্ক্রিন পড়া + ভাসমান icon | নিজে আপডেট | কোন GitHub Action |
|---|---|---|---|---|
| **direct** | ওয়েবসাইট / Admin-এর APK | আছে | আছে (Admin থেকে) | **2 - Build APK** |
| **play** | Google Play | আছে (Google-এর বিশেষ অনুমোদন লাগবে) | না, Play আপডেট দেয় | **3 - Build for Google Play** → `play` |
| **playlite** | Google Play | নেই | না, Play আপডেট দেয় | **3 - Build for Google Play** → `playlite` |

**প্রথমবার `playlite` দিয়ে শুরু করার পরামর্শ দিচ্ছি।**
- Google Accessibility ব্যবহারকারী অ্যাপ কড়াভাবে পরীক্ষা করে। আলাদা declaration ফর্ম আর একটা ভিডিও লাগে, তারপরও বাতিল হওয়ার ঝুঁকি থাকে।
- `playlite`-এও WhatsApp-এর মেসেজ notification থেকে আসে, AI reply চলে, আর কপি করা মেসেজ দেওয়া যায়। অ্যাপ আইকনে লম্বা চাপ দিলে **"Paste a copied message"** পাওয়া যায়।
- Play-তে ঢোকার পরে চাইলে `play` version দিয়ে আপডেট পাঠাতে পারবেন।

> অনুমোদন দেবে কি না, সেই সিদ্ধান্ত Google-এর। আমি অ্যাপটা Google-এর প্রকাশিত নিয়ম মেনে বানিয়েছি, কিন্তু অনুমোদনের নিশ্চয়তা দিতে পারি না।

---

## ১. এই ধাপে অ্যাপে যা বদলেছে (সব version-এ)
- **Android 16 (API 36):** Google এখন নতুন অ্যাপ আর আপডেটের জন্য এটা বাধ্যতামূলক করেছে। এর জন্য build tool-ও (AGP 8.9.1) নতুন করা হয়েছে।
- **স্পষ্ট জানানো:** notification বা Accessibility অনুমতি চাওয়ার আগে একটা পরিষ্কার ব্যাখ্যা আসে। কী পড়া হয়, কেন পড়া হয় আর কোথায় যায়, সব লেখা থাকে। তারপর **Agree** চাপলে তবেই Android-এর সেটিং খোলে। এটা Google-এর নিয়ম।
- **অ্যাপ আইকনে লম্বা চাপ:** "Paste a copied message" সরাসরি খোলে।

---

## ২. Google Play Developer account
- https://play.google.com/console থেকে account খুলুন। এককালীন একটা ফি দিতে হয় (sign up-এর সময় দেখাবে)।
- **Personal account** (১৩ নভেম্বর ২০২৩-এর পরে খোলা হলে): Production-এ যাওয়ার আগে একটা **closed test** চালাতে হবে, অন্তত **১২ জন tester** নিয়ে, টানা **১৪ দিন**। তাই আগে থেকে ১৫-২০ জন Android ব্যবহারকারী জোগাড় রাখুন।
- **Organization account:** এই ১৪ দিনের নিয়ম নেই, কিন্তু D-U-N-S নম্বর লাগে।

---

## ৩. AAB ফাইল বানানো
1. GitHub → `replify-android` → **Actions** → **3 - Build for Google Play (AAB)** → **Run workflow** → `playlite` বাছুন।
2. সবুজ হলে নিচে **Artifacts** থেকে `Replify-playlite-0.12.N.aab` নামান।
3. Play-এর version number সবসময় ১০০০০০০-এর বেশি থাকে। তাই এটা ওয়েবসাইটের APK-এর সাথে মিশে যায় না।

**Signing:**
- প্রথম upload-এর সময় Play জিজ্ঞেস করবে **Play App Signing**-এর কথা। সাধারণ (Google-এর বানানো) key বেছে নিন। তখন GitHub-এর key হবে আপনার "upload key"।
- তার মানে Play থেকে নামানো অ্যাপ আর ওয়েবসাইটের APK দুটো আলাদা key-তে sign হবে। তাই একই ফোনে একটা থেকে আরেকটায় যেতে হলে আগেরটা মুছে নতুনটা বসাতে হবে।
- GitHub-এর signing key-এর backup রাখবেন। এটা হারালে Play-তে আপডেট পাঠাতে Google-এর কাছে upload key বদলের আবেদন করতে হবে।

---

## ৪. Play Console-এ যা পূরণ করতে হবে

**App access** (জরুরি, কারণ অ্যাপে sign in লাগে):
- Admin-এ একটা **demo user** বানান, যেমন `review@adveriumlab.com`।
- তাতে ২-৩টা নমুনা ক্লায়েন্ট আর মেসেজ রাখুন, আর একটা AI key দিন যাতে AI reply দেখা যায়।
- তারপর Play Console-এ "All or some functionality is restricted" বেছে ইমেইল, password আর নির্দেশনা লিখুন:
  > Sign in with the server https://replify.adveriumlab.com (already filled in), email … and password …. Open a client and tap "AI reply".

**Privacy policy URL:** `https://replify.adveriumlab.com/privacy`

**Ads:** No ads. **Target audience:** 18+. **Content rating:** প্রশ্নগুলোর উত্তর দিন (ব্যবসার communication tool, কোনো আপত্তিকর কনটেন্ট নেই)।

**Data safety** (আমার পরামর্শ, শেষবার নিজে মিলিয়ে নিন):
- Data collected:
  - **Personal info → Name, Email address** (account)
  - **Messages → Other in-app messages** (ক্লায়েন্টের মেসেজ)
  - **Photos and videos, Audio (voice), Files and docs** (যা শেয়ার করেন)
- Purpose: **App functionality**। কোনোটাই optional না, শুধু ফাইলগুলো optional।
- **Shared:** যখন ব্যবহারকারী AI reply চান, তখন লেখা তাঁর বাছাই করা AI কোম্পানির কাছে যায়। কেউ কেউ একে "sharing" ধরেন না, কিন্তু নিরাপদ থাকতে **Messages → shared → App functionality** দিন।
- **Encrypted in transit:** Yes (HTTPS)।
- **Users can request deletion:** Yes (Admin বা যোগাযোগের মাধ্যমে)।

**Notification access:** এর জন্য আলাদা Play declaration ফর্ম নেই। তবে অ্যাপের ভেতরে স্পষ্ট জানানো দরকার, যা এখন অ্যাপে আছে।

---

## ৫. শুধু `play` version হলে: Accessibility declaration
Play Console → App content → **Accessibility API** declaration:
- "Is your app an accessibility tool?" → **No**। Replify প্রতিবন্ধীদের সাহায্যের অ্যাপ না, তাই সৎভাবে No দিতে হবে।
- ব্যাখ্যা (ইংরেজিতে পেস্ট করুন):
  > Replify uses the AccessibilityService only to (1) read the WhatsApp chat the user opens, and only for contacts the user marked "Capture", so that messages truncated in notifications are saved in full to the user's own Replify server, and (2) show a floating button with "AI reply" and "Paste a copied message". In other apps it only checks which app is in the foreground to show the button; it never reads their content. It never performs actions, types, taps or sends messages. The user sees a separate in-app disclosure and must tap "Agree" before being taken to the Accessibility settings.
- **ভিডিও** (৩০-৬০ সেকেন্ড, ফোনের স্ক্রিন রেকর্ড):
  1. অ্যাপ খোলা
  2. Screen icon & capture → "Read the open chat + floating icon" চাপা
  3. ব্যাখ্যার পাতাটা পুরোটা দেখানো → **Agree**
  4. Android-এর Accessibility সেটিং → Replify চালু করা
  5. WhatsApp-এ ক্লায়েন্টের চ্যাট খোলা → R icon → AI reply
  
  ভিডিও YouTube-এ "Unlisted" করে link দিন।
- Store listing-এর বর্ণনাতেও Accessibility-এর ব্যবহার লিখতে হবে (নিচের লেখায় আছে)।

---

## ৬. Store listing (ইংরেজি, কপি করে বসান)

**App name:** Replify - AI client replies

**Short description (৮০ অক্ষরের মধ্যে):**
> Understand client messages and get 3 AI replies in your voice. You always send.

**Full description:**
> Replify helps freelancers and agencies answer clients faster and better.
>
> • Saves messages from the WhatsApp clients you choose (from notifications)
> • Explains what each client wants, in your language
> • Suggests 3 replies in the mood you pick — you edit and send them yourself
> • Lists what you promised and what clients asked for, with due dates
> • Daily reports, an assistant for questions about your clients, search
> • Photos, voice notes and documents: the AI reads them too
> • Paste messages copied from email, Messenger, Upwork, Fiverr and more
> • Uses your own AI key (Claude, OpenAI, Gemini, OpenRouter)
>
> Replify never sends a message by itself.
> An account is needed: request access at https://replify.adveriumlab.com

শুধু `play` version হলে বর্ণনার শেষে এটাও যোগ করুন:
> Accessibility: Replify uses Android's Accessibility service, with your permission, to read the WhatsApp chat you open (only for clients you mark "Capture") and to show its floating button. It never reads other apps' content and never performs actions for you.

**Graphics:**
- 512×512 icon
- 1024×500 feature graphic
- অন্তত ২টা ফোনের screenshot (Today, AI reply, Tasks)

---

## ৭. ধাপগুলো ক্রমানুসারে
1. AAB বানান (`playlite`)।
2. Play Console → Create app → উপরের সব তথ্য দিন।
3. **Testing → Closed testing** → নতুন release → AAB upload → ১২+ tester-এর ইমেইল দিন → review-এ পাঠান।
4. টানা ১৪ দিন tester-রা যুক্ত থাকবেন।
5. তারপর **Apply for production** → প্রশ্নের উত্তর দিন → অনুমোদনের পর Production।
6. পরের আপডেট: আবার Action চালান → নতুন AAB → Play Console-এ নতুন release।

বাতিল হলে Google যে ইমেইল পাঠাবে, সেটা আমাকে দেখালে কী ঠিক করতে হবে বলে দেব।
