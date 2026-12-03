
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

# تنظیمات
BOT_TOKEN = os.getenv("TELEGRAM_BOT_TOKEN", "").strip()
ADMIN_TELEGRAM_ID = os.getenv("ADMIN_TELEGRAM_ID", "").strip()
API_URL = os.getenv("API_URL", "http://127.0.0.1:8000").rstrip("/")

logging.basicConfig(
    format="%(asctime)s - %(name)s - %(levelname)s - %(message)s",
    level=logging.INFO,
)
logger = logging.getLogger(__name__)


async def start(update: Update, context: ContextTypes.DEFAULT_TYPE):
    message = (
        "🌍 به ربات SAFA TV خوش آمدید!\n\n"
        "برای دریافت راهنمایی اشتراک با مدیر تماس بگیرید.\n"
        "مدیر برای ساخت کد اشتراک از دستور /issue استفاده می‌کند."
    )
    await update.message.reply_text(message)


async def issue(update: Update, context: ContextTypes.DEFAULT_TYPE):
    user = update.effective_user

    # فقط مدیر اجازه ساخت کد دارد
    if not ADMIN_TELEGRAM_ID or str(user.id) != ADMIN_TELEGRAM_ID:
        await update.message.reply_text("⛔ شما اجازه انجام این کار را ندارید.")
        return

    await update.message.reply_text("⏳ در حال ساخت کد اشتراک...")

    try:
        async with httpx.AsyncClient(timeout=20) as client:
            response = await client.post(
                f"{API_URL}/admin/issue",
                headers={"x-admin-key": ADMIN_TELEGRAM_ID},
                json={"telegram_id": str(user.id)},
            )

        if response.status_code == 200:
            data = response.json()
            code = data.get("code", "کد دریافت نشد")
            days = data.get("days", 30)

            await update.message.reply_text(
                f"✅ کد اشتراک ساخته شد!\n\n"
                f"🔐 کد: `{code}`\n"
                f"📅 مدت اعتبار: {days} روز",
                parse_mode="Markdown",
            )
        else:
            logger.error("API error: %s %s", response.status_code, response.text)
            await update.message.reply_text(
                f"❌ ساخت کد ناموفق بود. خطای API: {response.status_code}"
            )

    except httpx.RequestError:
        logger.exception("Could not connect to API")
        await update.message.reply_text(
            "❌ ارتباط با سرور برقرار نشد. آدرس و وضعیت API را بررسی کن."
        )


async def help_command(update: Update, context: ContextTypes.DEFAULT_TYPE):
    await update.message.reply_text(
        "دستورهای ربات:\n"
        "/start - شروع\n"
        "/help - راهنما\n"
        "/issue - ساخت کد اشتراک (فقط مدیر)"
    )


def main():
    if not BOT_TOKEN:
        raise RuntimeError("متغیر TELEGRAM_BOT_TOKEN در تنظیمات وارد نشده است.")

    if not ADMIN_TELEGRAM_ID:
        raise RuntimeError("متغیر ADMIN_TELEGRAM_ID در تنظیمات وارد نشده است.")

    app = Application.builder().token(BOT_TOKEN).build()

    app.add_handler(CommandHandler("start", start))
    app.add_handler(CommandHandler("help", help_command))
    app.add_handler(CommandHandler("issue", issue))

    logger.info("SAFA TV Telegram bot is starting...")
    app.run_polling()


if __name__ == "__main__":
    main()
