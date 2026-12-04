import base64
import binascii
import io
from enum import Enum

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from openai import AsyncOpenAI
from google import genai

app = FastAPI(
    title="SAFA TV Global AI API",
    version="0.8.0"
)

MAX_AUDIO_SIZE = 20 * 1024 * 1024


class Provider(str, Enum):
    openai = "openai"
    gemini = "gemini"


class TranslateRequest(BaseModel):
    text: str = Field(min_length=1, max_length=15000)
    provider: Provider
    api_key: str = Field(min_length=1)


class SpeechRequest(BaseModel):
    text: str = Field(min_length=1, max_length=4000)
    api_key: str = Field(min_length=1)


class TranscribeRequest(BaseModel):
    audio_base64: str = Field(min_length=1)
    api_key: str = Field(min_length=1)
    language: str = Field(default="en", min_length=2, max_length=10)


@app.get("/")
async def home():
    return {
        "service": "SAFA TV Global AI",
        "status": "online",
        "version": "0.8.0"
    }


@app.get("/health")
async def health():
    return {"status": "ok"}


@app.post("/translate")
async def translate(request: TranslateRequest):
    text = request.text.strip()
    api_key = request.api_key.strip()

    if not text or not api_key:
        raise HTTPException(400, "متن یا کلید API خالی است")

    try:
        if request.provider == Provider.openai:
            client = AsyncOpenAI(api_key=api_key)

            result = await client.chat.completions.create(
                model="gpt-4o-mini",
                messages=[
                    {
                        "role": "system",
                        "content": (
                            "متن ورودی را دقیق، روان و طبیعی "
                            "به فارسی ترجمه کن. توضیح اضافی نده."
                        )
                    },
                    {
                        "role": "user",
                        "content": text
                    }
                ]
            )

            translated = result.choices[0].message.content

        else:
            client = genai.Client(api_key=api_key)

            result = await client.aio.models.generate_content(
                model="gemini-2.0-flash",
                contents=(
                    "متن زیر را دقیق و روان به فارسی ترجمه کن. "
                    "توضیح اضافی نده:\n" + text
                )
            )

            translated = result.text

        if not translated:
            raise HTTPException(502, "ترجمه‌ای دریافت نشد")

        return {
            "success": True,
            "translation": translated
        }

    except HTTPException:
        raise

    except Exception:
        raise HTTPException(
            502,
            "خطا در سرویس ترجمه AI؛ کلید API و دسترسی را بررسی کن"
        )


@app.post("/speech")
async def speech(request: SpeechRequest):
    text = request.text.strip()
    api_key = request.api_key.strip()

    if not text or not api_key:
        raise HTTPException(400, "متن یا کلید API خالی است")

    try:
        client = AsyncOpenAI(api_key=api_key)

        result = await client.audio.speech.create(
            model="tts-1",
            voice="nova",
            input=text,
            response_format="mp3"
        )

        audio_base64 = base64.b64encode(
            result.content
        ).decode("utf-8")

        return {
            "success": True,
            "audio_base64": audio_base64,
            "format": "mp3"
        }

    except Exception:
        raise HTTPException(
            502,
            "خطا در تولید فایل صوتی"
        )


@app.post("/transcribe")
async def transcribe(request: TranscribeRequest):
    api_key = request.api_key.strip()

    if not api_key:
        raise HTTPException(400, "کلید API وارد نشده است")

    try:
        # جلوگیری از دریافت داده بسیار بزرگ
        max_base64_size = ((MAX_AUDIO_SIZE + 2) // 3) * 4

        if len(request.audio_base64) > max_base64_size:
            raise HTTPException(
                413,
                "حجم فایل صوتی بیش از حد مجاز است"
            )

        audio_data = base64.b64decode(
            request.audio_base64,
            validate=True
        )

        if not audio_data:
            raise HTTPException(400, "فایل صوتی خالی است")

        if len(audio_data) > MAX_AUDIO_SIZE:
            raise HTTPException(
                413,
                "حجم فایل صوتی بیش از 20 مگابایت است"
            )

        client = AsyncOpenAI(api_key=api_key)

        audio_file = io.BytesIO(audio_data)
        audio_file.name = "audio.mp3"

        result = await client.audio.transcriptions.create(
            model="whisper-1",
            file=audio_file,
            language=request.language
        )

        return {
            "success": True,
            "text": result.text
        }

    except HTTPException:
        raise

    except (binascii.Error, ValueError):
        raise HTTPException(
            400,
            "اطلاعات فایل صوتی معتبر نیست"
        )

    except Exception:
        raise HTTPException(
            502,
            "خطا در تبدیل گفتار به متن"
        )
