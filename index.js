const express = require("express");
const { GoogleGenAI } = require("@google/genai");

const app = express();
app.use(express.json({ limit: "2mb" }));

const DEFAULT_SYSTEM_PROMPT =
  "You are an assistant inside a PDF Master Android app. Read the provided PDF text or document and return a clear, mobile-friendly summary.\n" +
  "Include:\n" +
  "1. A 2-3 sentence overview of the document.\n" +
  "2. Key points as short bullet points (maximum 6 bullets).\n" +
  "3. Important dates, numbers, or action items if present.";

function getApiKey() {
  return (process.env.GEMINI_API_KEY || process.env.GOOGLE_API_KEY || "").trim();
}

app.get("/", (_req, res) => {
  res.json({
    status: "ok",
    service: "pdf-master-server",
    apiKeyConfigured: getApiKey().length > 0,
  });
});

app.post("/api/ai-pdf", async (req, res) => {
  try {
    const apiKey = getApiKey();
    if (!apiKey) {
      return res
        .status(500)
        .send(
          "Server configuration error: GEMINI_API_KEY is not set in Render Environment Variables."
        );
    }

    const pdfText = (req.body?.text || req.body?.pdfText || "").toString().trim();
    if (!pdfText) {
      return res.status(400).send("No PDF text received.");
    }

    const customPrompt = (req.body?.prompt || req.body?.question || "").toString().trim();
    const systemPrompt = (req.body?.systemPrompt || DEFAULT_SYSTEM_PROMPT).toString().trim();

    const ai = new GoogleGenAI({ apiKey, vertexai: false });
    const model = (process.env.GEMINI_MODEL || "gemini-2.5-flash").trim();

    const contents = customPrompt && !pdfText.startsWith(customPrompt)
      ? `${customPrompt}\n\n${pdfText}`
      : pdfText;

    const response = await ai.models.generateContent({
      model,
      config: {
        systemInstruction: systemPrompt,
      },
      contents,
    });

    const reply = (response.text || "").trim();
    if (!reply) {
      return res.status(502).send("AI returned an empty response. Please try again.");
    }

    res.send(reply);
  } catch (error) {
    console.error("AI PDF error:", error);
    res.status(500).send("AI Error: " + (error?.message || "Unknown server error"));
  }
});

const PORT = process.env.PORT || 3000;
app.listen(PORT, () => console.log(`Server running on port ${PORT}`));
