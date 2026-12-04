import os
import base64
import asyncio
from io import BytesIO
from enum import Enum
from typing import Optional

from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from openai import AsyncOpenAI
from google import genai


app = FastAPI(
    title="SAFA TV AI Backend",
    description="Translation, Speech and Transcription API",
    version="2.0.0"
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=False,
    allow_methods=["GET", "POST"],
    allow_headers=["*"],
)


class Provider(str, Enum):
    openai = "openai"
    gemini = "gemini"


class TranslateRequest(BaseModel):
    text: str = Field(min_length=1, max_length=12000)
    provider: Provider
    api_key: str = Field(min_length=10)


class SpeechRequest(BaseModel):
    text: str = Field(min_length=1, max_length=5000)
    api_key: str = Field(min_length=10)


class TranscribeRequest(BaseModel):
    audio_base64: str
    api_key: str = Field(min_length=10)
    language: str = "fa"


@app.get("/")
async def home():
    return {
        "app": "SAFA TV",
        "status": "online",
        "version": "2.0.0"
    }


@app.get("/health")
async def health():
    return {"status": "ok"}


@app.post("/translate")
async def translate(request: TranslateRequest):
    text = request.text.strip()

    if not text:
        raise HTTPException(
            status_code=400,
            detail="متنی برای ترجمه وارد نشده است"
        )

    prompt = f"""
متن زیر را به فارسی روان و دقیق ترجمه کن.
نام اشخاص، مکان‌ها و اصطلاحات تخصصی را درست منتقل کن.
هیچ توضیح اضافه‌ای ننویس.
فقط ترجمه را برگردان.

متن:
{text}
"""

    try:
        if request.provider == Provider.openai:
            client = AsyncOpenAI(
                api_key=request.api_key
            )

            result = await client.chat.completions.create(
                model="gpt-4o-mini",
                messages=[
                    {
                        "role": "system",
                        "content": "شما مترجم حرفه‌ای فارسی هستید."
                    },
                    {
                        "role": "user",
                        "content": prompt
                    }
                ],
                temperature=0.2
            )

            translated = result.choices[0].message.content

        else:
            def gemini_translate():
                client = genai.Client(
                    api_key=request.api_key
                )

                return client.models.generate_content(
                    model="gemini-2.0-flash",
                    contents=prompt
                )

            result = await asyncio.to_thread(
                gemini_translate
            )

            translated = result.text

        if not translated:
            raise Exception("پاسخ ترجمه خالی است")

        return {
            "success": True,
            "translation": translated.strip(),
            "provider": request.provider.value
        }

    except Exception as e:
        raise HTTPException(
            status_code=502,
            detail=f"خطا در سرویس ترجمه: {str(e)}"
        )


@app.post("/speech")
async def speech(request: SpeechRequest):
    text = request.text.strip()

    if not text:
        raise HTTPException(
            status_code=400,
            detail="متنی برای تولید صدا وارد نشده است"
        )

    try:
        client = AsyncOpenAI(
            api_key=request.api_key
        )

        response = await client.audio.speech.create(
            model="tts-1",
            voice="nova",
            input=text,
            response_format="mp3"
        )

        audio_bytes = response.content

        encoded_audio = base64.b64encode(
            audio_bytes
        ).decode("utf-8")

        return {
            "success": True,
            "audio_base64": encoded_audio,
            "format": "mp3"
        }

    except Exception as e:
        raise HTTPException(
            status_code=502,
            detail=f"خطا در تولید گفتار: {str(e)}"
        )


@app.post("/transcribe")
async def transcribe(request: TranscribeRequest):
    try:
        audio_bytes = base64.b64decode(
            request.audio_base64,
            validate=True
        )

        if not audio_bytes:
            raise HTTPException(
                status_code=400,
                detail="فایل صوتی خالی است"
            )

        if len(audio_bytes) > 20 * 1024 * 1024:
            raise HTTPException(
                status_code=413,
                detail="حجم فایل صوتی بیشتر از ۲۰ مگابایت است"
            )

        client = AsyncOpenAI(
            api_key=request.api_key
        )

        audio_file = BytesIO(audio_bytes)
        audio_file.name = "audio.mp3"

        result = await client.audio.transcriptions.create(
            model="whisper-1",
            file=audio_file,
            language=request.language
        )

        return {
            "success": True,
            "text": result.text,
            "language": request.language
        }

    except HTTPException:
        raise

    except Exception as e:
        raise HTTPException(
            status_code=502,
            detail=f"خطا در تشخیص گفتار: {str(e)}"
        )
