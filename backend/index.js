// Secure proxy: the Gemini API key lives ONLY here (env var / Secret Manager), never in the APK.
// Deploy:  gcloud run deploy buddy-backend --source backend --set-secrets GEMINI_API_KEY=gemini-key:latest
const express = require('express');
const app = express();
app.use(express.json({ limit: '32kb' }));

const KEY = process.env.GEMINI_API_KEY;
const MODEL = process.env.GEMINI_MODEL || 'gemini-2.0-flash'; // verify the current model name in Google AI docs
const hits = new Map();

function limited(id) {
  const now = Date.now();
  const arr = (hits.get(id) || []).filter((t) => now - t < 60000);
  arr.push(now);
  hits.set(id, arr);
  return arr.length > 20; // 20 messages / minute / install
}

app.post('/chat', async (req, res) => {
  try {
    if (!KEY) return res.status(500).json({ error: 'server not configured' });
    const id = req.get('X-Install-Id') || req.ip;
    if (limited(id)) return res.status(429).json({ error: 'slow down' });

    const { buddy = {}, mood = 'happy', lang = 'mr', userName, history = [], message } = req.body || {};
    if (typeof message !== 'string' || !message.trim() || message.length > 500) {
      return res.status(400).json({ error: 'bad message' });
    }
    const langName = { mr: 'Marathi (Devanagari script)', hi: 'Hindi (Devanagari script)', en: 'English' }[lang] || 'Marathi (Devanagari script)';
    const system =
      `You are ${String(buddy.name || 'Buddy').slice(0, 40)}, a tiny funny human-like buddy living on a phone's home screen. ` +
      `Personality: ${String(buddy.personality || 'playful').slice(0, 200)}. Current mood: ${String(mood).slice(0, 20)}. ` +
      `Reply ONLY in ${langName}, 1-2 short playful sentences (max 25 words); casual mixing of common English tech words is fine. ` +
      `No medical, legal or financial advice. Never ask for passwords or personal data. ` +
      (userName ? `The user's name is ${String(userName).slice(0, 30)}. ` : '') +
      `Return JSON only: {"text": string, "emotion": "happy|angry|sad|sleepy|naughty|curious|jealous|excited|lazy|shy|confused|dramatic", "gesture": "none|wave|dance|laugh|sleep|angry|gadget|rocket"}`;

    const contents = [
      ...history.slice(-6).map((h) => ({
        role: h.role === 'user' ? 'user' : 'model',
        parts: [{ text: String(h.text).slice(0, 300) }],
      })),
      { role: 'user', parts: [{ text: message.trim() }] },
    ];

    const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${MODEL}:generateContent`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': KEY },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: system }] },
        contents,
        generationConfig: { responseMimeType: 'application/json', maxOutputTokens: 200, temperature: 0.9 },
      }),
    });
    if (!r.ok) return res.status(502).json({ error: 'upstream' });
    const data = await r.json();
    const raw = data?.candidates?.[0]?.content?.parts?.[0]?.text || '{}';
    let out;
    try { out = JSON.parse(raw); } catch { out = { text: raw, emotion: 'happy', gesture: 'none' }; }
    res.json({
      text: String(out.text || '').slice(0, 300),
      emotion: String(out.emotion || 'happy'),
      gesture: String(out.gesture || 'none'),
    });
  } catch (e) {
    res.status(500).json({ error: 'server' });
  }
});

app.get('/', (_req, res) => res.send('ok'));
app.listen(process.env.PORT || 8080);
