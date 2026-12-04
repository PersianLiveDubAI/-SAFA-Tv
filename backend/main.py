import os
import base64
from enum import Enum

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel
from openai import AsyncOpenAI
from google import genai

app = FastAPI(title="SAFA TV Global AI API")


class Provider(str, Enum):
    openai = "openai"
    gemini = "gemini"


class TranslateRequest(BaseModel):
    text: str
    provider: Provider
    api_key: str


class SpeechRequest(BaseModel):
    text: str
    api_key: str


@app.get("/")
async def home():
    return {
        "service": "SAFA TV Global AI",
        "status": "online",
        "version": "0.5.0"
    }


@app.get("/health")
async def health():
    return {"status": "ok"}


@app.post("/translate")
async def translate(request: TranslateRequest):
    if not request.text.strip():
        raise HTTPException(400, "متن خالی است")

    try:
        if request.provider == Provider.openai:
            client = AsyncOpenAI(api_key=request.api_key)

            result = await client.chat.completions.create(
                model="gpt-4o-mini",
                messages=[
                    {
                        "role": "system",
                        "content": "متن ورودی را دقیق و روان به فارسی ترجمه کن."
                    },
                    {
                        "role": "user",
                        "content": request.text
                    }
                ]
            )

            translated = result.choices[0].message.content

        else:
            client = genai.Client(api_key=request.api_key)

            result = await client.aio.models.generate_content(
                model="gemini-2.0-flash",
                contents="متن زیر را به فارسی ترجمه کن:\n" + request.text
            )

            translated = result.text

        return {
            "success": True,
            "translation": translated
        }

    except Exception:
        raise HTTPException(
            502,
            "خطا در اتصال به سرویس ترجمه AI"
        )


@app.post("/speech")
async def speech(request: SpeechRequest):
    if not request.text.strip():
        raise HTTPException(400, "متن خالی است")

    try:
        client = AsyncOpenAI(api_key=request.api_key)

        result = await client.audio.speech.create(
            model="tts-1",
            voice="nova",
            input=request.text,
            response_format="mp3"
        )

        audio_data = result.content

        return {
            "success": True,
            "audio_base64": base64.b64encode(
                audio_data
            ).decode("utf-8"),
            "format": "mp3"
        }

    except Exception:
        raise HTTPException(
            502,
            "خطا در تولید صدای فارسی"
        )
