# Bhumika AI — Cloudflare Worker Proxy Setup (दोस्तों के लिए बिना API Key)

इस गाइड से तुम्हारी असली API keys **Cloudflare के सर्वर पर छिपी** रहती हैं। APK में कोई key नहीं जाती — दोस्त को बस ऐप खोलकर **1 URL** डालना होता है (या तुम उसे पहले से सेट करके दे सकते हो)!

## Step 1: फ्री Cloudflare अकाउंट बनाओ
1. ब्राउज़र में खोलो: `https://dash.cloudflare.com`
2. ईमेल से फ्री साइन-अप करो (कोई कार्ड नहीं चाहिए)।

## Step 2: Worker बनाओ
1. Left menu → **Compute (Workers) → Workers & Pages → Create → Create Worker**।
2. कोई नाम दो जैसे `bhumika-proxy` → **Deploy** दबाओ।
3. **Edit code** पर क्लिक करो, पुराना कोड पूरा हटाओ, और इसी फ़ोल्डर की **`worker.js`** फ़ाइल का पूरा कोड पेस्ट करके **Deploy** कर दो।

## Step 3: अपनी API Keys सुरक्षित Secrets में जोड़ो
Worker पेज पर **Settings → Variables and Secrets → Add** में जाकर (Type: **Secret** चुनो!):
- `GROQ_API_KEY` → अपनी Groq की (`gsk_...`)
- `GEMINI_API_KEY` → अपनी Gemini की (`AIza...` / `AQ....`)
- `OPENROUTER_API_KEY` → अपनी OpenRouter की (`sk-or-...`)
- *(Optional)* `APP_SECRET` → कोई पासकोड (जैसे `bhumika-friends-2026`), ताकि अनजान लोग तुम्हारा URL इस्तेमाल न कर सकें!

*(तीनों में से कोई 1 या 2 भी डालोगे तो भी चलेगा — एक फेल होने पर Worker खुद दूसरे पर स्विच कर देगा!)*

## Step 4: Proxy URL टेस्ट करो
ब्राउज़र में अपना URL खोलो:
`https://bhumika-proxy.<tumhara-name>.workers.dev/health`

अगर `{ "ok": true, "providers": [...] }` दिख जाए → **100% READY!**

## Step 5: Bhumika ऐप में जोड़ो (दोस्त के फ़ोन पर)
1. **Bhumika → Studio → AI → `Custom`** टैब चुनो।
2. **Base URL** में अपना URL पेस्ट करो: `https://bhumika-proxy.<tumhara-name>.workers.dev/v1`
3. **Model ID** में `auto` रहने दो।
4. अगर `APP_SECRET` रखा है तो API Key बॉक्स में वही पासकोड डालो; वरना खाली छोड़ दो।

बस! अब दोस्त बिना कोई Gemini/Groq/OpenRouter अकाउंट बनाए Bhumika आराम से इस्तेमाल कर सकता है!
