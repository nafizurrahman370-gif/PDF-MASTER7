const express = require("express");
const { GoogleGenAI } = require("@google/genai");

const app = express();
app.use(express.json());

const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY });

app.post("/api/ai-pdf", async (req, res) => {
  try {
    const pdfText = req.body.text;
    if (!pdfText) {
      return res.status(400).send("No PDF text received.");
    }

    const response = await ai.models.generateContent({
      model: "gemini-2.5-flash",
      contents: `Summarize this PDF content clearly:\n\n${pdfText}`,
    });

    res.send(response.text);
  } catch (error) {
    console.error(error);
    res.status(500).send("AI Error: " + error.message);
  }
});

const PORT = process.env.PORT || 3000;
app.listen(PORT, () => console.log(`Server running on port ${PORT}`));
