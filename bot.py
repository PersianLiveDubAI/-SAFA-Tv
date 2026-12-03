
import os
import logging
import httpx

from dotenv import load_dotenv
from telegram import Update
from telegram.ext import (
    Application,
    CommandHandler,
    ContextTypes,
)

load_dotenv()

BOT_TOKEN = os.getenv("TELEGRAM_BOT_TOKEN", "").strip()
ADMIN_TELEGRAM_ID = os.getenv("ADMIN_TELEGRAM_ID", "").strip()
ADMIN_API_KEY = os.getenv("ADMIN_API_KEY", "").strip()
API_URL = os.getenv("API_URL", "").strip().rstrip("/")

logging.basicConfig(
    format="%(asctime)s - %(name)s - %(levelname)s - %(message)s",
    level=logging.INFO,
)
logger = logging.getLogger("SAFA_TV")


async def start(update: Update, context: ContextTypes.DEFAULT_TYPE):
    await update.message.reply_text(
        "🌍 به ربات SAFA TV خوش آمدید!\n\n"
        "برای فعال‌سازی اشتراک، کد خود را از مدیر دریافت کنید.\n"
        "دستورات:\n"
        "/start - شروع\n"
        "/help - راهنما"
    )


async def help_command(update: Update, context: ContextTypes.DEFAULT_TYPE):
    await update.message.reply_text(
        "📺 راهنمای SAFA TV\n\n"
        "برای دریافت کد اشتراک با مدیر تماس بگیرید.\n"
        "مدیر می‌تواند با دستور /issue کد جدید بسازد."
    )


async def issue(update: Update, context: ContextTypes.DEFAULT_TYPE):
    user = update.effective_user

    if not user or not ADMIN_TELEGRAM_ID:
        await update.message.reply_text("⛔ دسترسی مجاز نیست.")
        return

    if str(user.id) != ADMIN_TELEGRAM_ID:
        await update.message.reply_text("⛔ فقط مدیر مجاز به ساخت اشتراک است.")
        return

    if not ADMIN_API_KEY or not API_URL:
        await update.message.reply_text(
            "⚠️ تنظیمات سرور کامل نیست. با مدیر فنی تماس بگیرید."
        )
        return

    await update.message.reply_text("⏳ در حال ساخت کد اشتراک...")

    try:
        async with httpx.AsyncClient(timeout=20) as client:
            response = await client.post(
                f"{API_URL}/admin/issue",
                headers={"x-admin-key": ADMIN_API_KEY},
                json={"telegram_id": str(user.id)},
            )

        if response.status_code == 200:
            data = response.json()
            code = data.get("code")

            if not code:
                await update.message.reply_text(
                    "❌ سرور کد اشتراک معتبری برنگرداند."
                )
                return

            days = data.get("days", 30)

            await update.message.reply_text(
                f"✅ کد اشتراک ساخته شد!\n\n"
                f"🔐 کد: {code}\n"
                f"📅 اعتبار: {days} روز"
            )
        elif response.status_code == 403:
            await update.message.reply_text(
                "❌ دسترسی API رد شد. کلید مدیر را بررسی کنید."
            )
        else:
            logger.error(
                "API error: %s %s",
                response.status_code,
                response.text[:500],
            )
            await update.message.reply_text(
                f"❌ ساخت اشتراک ناموفق بود. خطای سرور: {response.status_code}"
            )

    except httpx.RequestError:
        logger.exception("API connection failed")
        await update.message.reply_text(
            "❌ اتصال به سرور برقرار نشد. آدرس API را بررسی کنید."
        )


async def error_handler(
    update: object,
    context: ContextTypes.DEFAULT_TYPE,
):
    logger.error(
        "Telegram bot error",
        exc_info=context.error,
    )


def main():
    if not BOT_TOKEN:
        raise RuntimeError("TELEGRAM_BOT_TOKEN تنظیم نشده است.")

    if not ADMIN_TELEGRAM_ID:
        raise RuntimeError("ADMIN_TELEGRAM_ID تنظیم نشده است.")

    if not ADMIN_API_KEY:
        raise RuntimeError("ADMIN_API_KEY تنظیم نشده است.")

    if not API_URL:
        raise RuntimeError("API_URL تنظیم نشده است.")

    app = Application.builder().token(BOT_TOKEN).build()

    app.add_handler(CommandHandler("start", start))
    app.add_handler(CommandHandler("help", help_command))
    app.add_handler(CommandHandler("issue", issue))
    app.add_error_handler(error_handler)

    logger.info("SAFA TV bot is starting...")
    app.run_polling()


if __name__ == "__main__":
    main()
